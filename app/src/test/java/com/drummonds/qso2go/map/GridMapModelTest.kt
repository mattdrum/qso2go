// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import com.drummonds.qso2go.HeardDecode
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class GridMapModelTest {
    private val now = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
    private val cty = CtyDat.parse(mapAsset("cty.dat").readText())
    private val heard = listOf(
        decode("11:56:00", "CQ K1ABC FN42", "K1ABC", "FN42"),
        decode("11:57:00", "K1ABC W9XYZ -12", "W9XYZ", null),
        decode("11:58:00", "K4MBD JA1XYZ PM95", "JA1XYZ", "PM95"),
        decode("11:59:00", "CQ DX G4ABC IO91", "G4ABC", "IO91", band = "40m"),
    )
    private val adif = """
        <CALL:5>K1ABC <QSO_DATE:8>20261214 <TIME_ON:6>113045 <BAND:3>20m <MODE:3>ft8
        <GRIDSQUARE:6>fn42ab <LOTW_QSL_RCVD:1>Y <EOR>
        <CALL:5>W0ABC <BAND:3>20m <MODE:3>FT8 <GRIDSQUARE:4>DN70 <EOR>
    """.trimIndent()

    private fun decode(
        utc: String,
        text: String,
        call: String,
        grid: String?,
        band: String = "20m",
        date: String? = "20261214",
    ) = HeardDecode(utc, text, call, grid, null, band, "FT8", utcDate = date)

    private fun build(filter: MapFilter = MapFilter(), rows: List<HeardDecode> = heard) =
        buildGridMap(rows, adif, "EM86", "k4mbd", filter, now, cty)

    @Test fun sampleHasHeardGridsMissingFromTheFilteredLog() {
        with(GridMapSamples) {
            for (filter in listOf(MapFilter(), MapFilter(band = "20m", mode = "FT8"))) {
                val state = buildGridMap(heard, adif, myGrid, myCall, filter, now, cty)
                val logged = logQsosFromAdif(adif).filter {
                    (filter.band == null || it.band == filter.band) &&
                        (filter.mode == null || it.mode == filter.mode)
                }.mapNotNull { it.grid }.toSet()
                val heardGrids = state.stations.mapNotNull { it.grid?.take(4) }.toSet()
                assertTrue(state.stats.neededGrids >= 6)
                assertEquals((heardGrids - logged).size, state.stats.neededGrids)
            }
        }
    }

    @Test fun mergesLiveLogAndDxcc() {
        val state = build()
        val cells = state.cells
        assertEquals(GridStatus.CQ, cells.getValue("FN42").liveStatus)
        assertEquals(GridStatus.QSL, cells.getValue("FN42").logStatus)
        assertEquals(240L, cells.getValue("FN42").liveAgeSeconds)
        assertEquals(GridStatus.QSO, cells.getValue("DN70").logStatus)
        assertEquals(GridStatus.QRZ, cells.getValue("PM95").liveStatus)
        assertEquals(GridStatus.CQDX, cells.getValue("IO91").liveStatus)
        assertEquals(GridStatus.QTH, cells.getValue("EM86").liveStatus)
        assertEquals("EM86", state.myGrid)
        assertEquals(gridCenter("EM86"), state.myPosition)
        assertEquals(listOf("G4ABC", "JA1XYZ", "W9XYZ", "K1ABC"), state.stations.map { it.call })
        val fallback = state.stations.first { it.call == "W9XYZ" }
        assertTrue(fallback.fromDxcc)
        assertEquals("United States", fallback.dxccName)
        assertEquals("K1ABC", fallback.workingCall)
        assertNull(fallback.grid)
        val callingMe = state.stations.first { it.call == "JA1XYZ" }
        assertTrue(callingMe.callingMe)
        assertEquals("K4MBD", callingMe.workingCall)
        assertEquals(MapStats(3, 2, 1, 2, 4, 3), state.stats)
    }

    @Test fun filtersBandModeAndView() {
        val filtered = build(MapFilter(band = "40m", mode = "ft8"))
        assertEquals(listOf("G4ABC"), filtered.stations.map { it.call })
        assertEquals(MapStats(1, 0, 0, 1, 1, 1), filtered.stats)
        assertFalse(filtered.cells.containsKey("FN42"))
        assertTrue(build(MapFilter(mode = "JS8")).stations.isEmpty())

        val live = build(MapFilter(view = MapView.LIVE))
        assertTrue(live.cells.values.all { it.logStatus == null })
        assertFalse(live.cells.containsKey("DN70"))
        val logbook = build(MapFilter(view = MapView.LOGBOOK))
        assertTrue(logbook.stations.isEmpty())
        assertTrue(logbook.cells.values.all { it.liveStatus == null && it.liveAgeSeconds == null })
        assertEquals(setOf("FN42", "DN70"), logbook.cells.keys)
    }

    @Test fun gridEntriesMergeLiveAndLoggedCallsWithCurrentFilters() {
        val rows = heard + decode("11:59:30", "CQ K2ABC FN42", "K2ABC", "FN42ab")
        val log = adif + """
            <CALL:5>K3ABC <BAND:3>20m <MODE:3>FT8 <GRIDSQUARE:4>FN42 <QSO_DATE:8>20261210 <EOR>
            <CALL:5>K3ABC <BAND:3>20m <MODE:3>FT8 <GRIDSQUARE:4>FN42 <QSO_DATE:8>20261209 <QSL_RCVD:1>Y <EOR>
            <CALL:5>K4ABC <BAND:3>40m <MODE:3>FT8 <GRIDSQUARE:4>FN42 <EOR>
            <CALL:5>K5ABC <BAND:3>20m <MODE:3>JS8 <GRIDSQUARE:4>FN42 <EOR>
        """.trimIndent()
        fun entries(view: MapView) = gridEntries(
            buildGridMap(rows, log, "EM86", "K4MBD", MapFilter("20m", "FT8", view), now, cty),
            "fn42",
        )

        val both = entries(MapView.BOTH)
        assertEquals(listOf("K2ABC", "K1ABC", "K3ABC"), both.map { it.call })
        assertEquals("11:59:30", both[0].lastHeardUtc)
        assertEquals(30L, both[0].ageSeconds)
        assertEquals("K2ABC", both[0].station?.call)
        assertTrue(both[1].live && both[1].worked && both[1].confirmed)
        assertFalse(both[2].live)
        assertTrue(both[2].worked && both[2].confirmed)
        assertEquals("20261210", both[2].utcDate)
        assertNull(both[2].station)
        assertEquals(listOf("K2ABC", "K1ABC"), entries(MapView.LIVE).map { it.call })
        assertTrue(entries(MapView.LIVE).none { it.worked || it.confirmed })
        assertEquals(listOf("K1ABC", "K3ABC"), entries(MapView.LOGBOOK).map { it.call })
        assertTrue(entries(MapView.LOGBOOK).none { it.live })
        assertTrue(gridEntries(build(), "AA00").isEmpty())
    }

    @Test fun statsAreIndependentOfView() {
        val filter = MapFilter(band = "20m", mode = "FT8")
        val both = build(filter.copy(view = MapView.BOTH))
        val live = build(filter.copy(view = MapView.LIVE))
        val logbook = build(filter.copy(view = MapView.LOGBOOK))

        // FN42 is heard and logged, so only PM95 counts as needed.
        assertEquals(MapStats(2, 2, 1, 1, 3, 2), both.stats)
        assertEquals(both.stats, live.stats)
        assertEquals(both.stats, logbook.stats)
    }

    @Test fun newestPerCallHistoricalGridAndRawAges() {
        val rows = heard + listOf(
            decode("11:59:30", "W9XYZ K1ABC -03", "k1abc", null),
            decode("10:59:59", "CQ VE3ABC FN03", "VE3ABC", "FN03"),
            decode("23:59:59", "CQ VK2ABC QF56", "VK2ABC", "QF56", date = null),
            decode("11:54:59", "CQ W0ABC", "W0ABC", null),
            decode("11:59:50", "CQ JA2XYZ PM95", "JA2XYZ", "PM95"),
        )
        val state = build(rows = rows)
        val k1abc = state.stations.single { it.call == "K1ABC" }
        assertEquals("FN42", k1abc.grid)
        assertEquals(30L, k1abc.ageSeconds)
        assertEquals(GridStatus.QSX, state.cells.getValue("FN42").liveStatus)
        assertEquals(GridStatus.QRZ, state.cells.getValue("PM95").liveStatus)
        assertEquals(10L, state.cells.getValue("PM95").liveAgeSeconds)
        assertNull(state.stations.last().ageSeconds)
        assertEquals("VK2ABC", state.stations.last().call)
        assertNull(state.cells.getValue("QF56").liveAgeSeconds)
        assertFalse(state.stations.any { it.call == "VE3ABC" })
        val logPosition = state.stations.single { it.call == "W0ABC" }
        assertEquals("DN70", logPosition.grid)
        assertFalse(logPosition.fromDxcc)
        assertEquals(301L, logPosition.ageSeconds)
        assertEquals(now - 30_000, k1abc.epochMillis)
    }

    @Test fun adifHonorsLengthsTypesAndConfirmations() {
        val fields = parseAdifFields("<comment:9:S> <CALL:3> < call : 5 : S >K1ABC")
        assertEquals(mapOf("COMMENT" to " <CALL:3>", "CALL" to "K1ABC"), fields)
        val entries = logQsosFromAdif(adif + "<CALL:5>K2ABC<GRIDSQUARE:4>ZZ99<QSL_RCVD:1>V<EOR>")
        assertEquals("20261214", entries.first().date)
        assertEquals("113045", entries.first().time)
        assertTrue(entries.first().lotw)
        assertFalse(entries[1].confirmed)
        assertTrue(entries.last().confirmed)
        assertFalse(entries.last().lotw)
        assertNull(entries.last().grid)
    }
}
