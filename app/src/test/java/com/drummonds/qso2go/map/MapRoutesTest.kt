// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import androidx.compose.ui.geometry.Size
import com.drummonds.qso2go.HeardDecode
import com.drummonds.qso2go.parseHeardDecode
import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class MapRoutesTest {
    private val home = gridCenter("EM86")!!
    private val now = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
    private val cty by lazy { CtyDat.parse(mapAsset("cty.dat").readText()) }

    @Test fun europeBowsNorthEast() {
        val line = routeWorldLines(home, gridCenter("JO01")!!).single()
        assertTrue(line.all { it.x in 0.2..0.6 })
        assertTrue(line[1].x > line.first().x && line[1].y < line.first().y)
        assertTrue(line.minOf { it.y } < minOf(line.first().y, line.last().y))
    }

    private fun westbound(grid: String, lon: Double): List<WorldPoint> {
        val line = routeWorldLines(home, gridCenter(grid)!!).single()
        assertTrue(line.minOf { it.x } < 0)
        assertEquals(-1.0, line.last().x - Mercator.x(lon), 1e-12)
        assertTrue(line.zipWithNext().all { (a, b) -> abs(b.x - a.x) <= 0.05 })
        return line
    }

    @Test fun japanGoesWestOverNorthernCanadaAndAlaska() {
        val line = westbound("PM95", 139.0)
        assertTrue(line[1].x < line.first().x)
        assertTrue(line.minOf { it.y } < Mercator.y(60.0))
    }

    @Test fun australiaStartsSouthWest() {
        val line = westbound("QF56", 151.0)
        assertTrue(line[1].x < line.first().x)
        assertTrue(line[1].y > line.first().y)
    }

    @Test fun newEnglandIsNearlyStraight() {
        val line = routeWorldLines(home, gridCenter("FN31")!!).single()
        val a = line.first()
        val b = line.last()
        line.forEachIndexed { i, point ->
            val t = i.toDouble() / line.lastIndex
            assertEquals(a.x + t * (b.x - a.x), point.x, 0.01)
            assertEquals(a.y + t * (b.y - a.y), point.y, 0.01)
        }
    }

    @Test fun antimeridianUsesTheShortWay() {
        val line = routeWorldLines(LatLon(35.0, 170.0), LatLon(35.0, -170.0)).single()
        assertTrue(abs(line.last().x - line.first().x) < 0.06)
        assertTrue(line.last().x > 1.0)
    }

    @Test fun polarArcsStopAndResumeAtTheMercatorBoundary() {
        for (lat in listOf(60.0, -60.0)) {
            val lines = routeWorldLines(LatLon(lat, -120.0), LatLon(lat, 60.0))
            val edge = if (lat > 0) 0.0 else 1.0
            assertTrue(lines.size >= 2)
            assertEquals(edge, lines.first().last().y, 0.0)
            assertEquals(edge, lines.last().first().y, 0.0)
            for (line in lines) {
                assertTrue(line.size >= 2)
                assertTrue(line.all { it.y in 0.0..1.0 })
                assertFalse(line.zipWithNext().any { (a, b) -> a.y == edge && b.y == edge })
            }
        }
    }

    @Test fun panningKeepsRoutesAlignedWithStationCopies() {
        val size = Size(800f, 600f)
        for (grid in listOf("JO01", "PM95", "QF56", "FN31")) {
            val end = gridCenter(grid)!!
            val line = routeWorldLines(home, end).single()
            assertEquals(WorldPoint(Mercator.x(home.lon), Mercator.y(home.lat)), line.first())
            assertEquals(Mercator.y(end.lat), line.last().y, 0.0)
            val shift = if (grid == "PM95" || grid == "QF56") -1 else 0
            for (center in listOf(0.0, 0.25, 0.5, 0.99, 1.0)) {
                val viewport = Viewport(MapCamera(center, 0.5, 900.0), size)
                for (copy in -1..1) {
                    val startX = viewport.x(copy.toDouble()) + line.first().x.toFloat() * viewport.scale
                    val endX = viewport.x(copy.toDouble()) + line.last().x.toFloat() * viewport.scale
                    assertEquals(viewport.x(Mercator.x(home.lon) + copy), startX, 0.001f)
                    assertEquals(viewport.x(Mercator.x(end.lon) + copy + shift), endX, 0.001f)
                    if (endX in 0f..size.width) {
                        assertTrue((-1..1).any { abs(viewport.x(Mercator.x(end.lon) + it) - endX) < 0.001f })
                    }
                }
            }
        }
    }

    private fun build(vararg rows: HeardDecode) =
        buildGridMap(rows.toList(), "", "EM86", "K4MBD", MapFilter(), now, cty)

    private val sender = HeardDecode("12:00:00", "W9XYZ K1ABC -10", "K1ABC", "FN42", "-10")
    private val recipient = HeardDecode("11:59:00", "K1ABC W9XYZ -12", "W9XYZ", "EM48", "-12")

    @Test fun reciprocalMessagesPlanOnePairFromTheLatestSender() {
        val model = build(sender, recipient)
        val pair = routePlan(model, null).single { it.kind == RouteKind.PAIR }
        assertEquals(gridCenter("FN42"), pair.from)
        assertEquals(gridCenter("EM48"), pair.to)
        assertEquals("K1ABC", pair.station.call)
    }

    @Test fun eitherApproximateEndpointSuppressesThePairAndItsOwnHomeRoute() {
        for (model in listOf(build(sender.copy(grid = null), recipient), build(sender, recipient.copy(grid = null)))) {
            val approximate = model.stations.single { it.fromDxcc }
            val exact = model.stations.single { !it.fromDxcc }
            assertEquals(listOf(RoutePlan(home, exact.position, RouteKind.HOME, exact)), routePlan(model, approximate))
        }
    }

    @Test fun onlyExactUnselectedStationsCountTowardTheHomeLimit() {
        val rows = (1..13).map { sender.copy(callsign = "K1Q$it", text = "CQ K1Q$it FN42") }
        val model = build(recipient.copy(grid = null, utc = "12:01:00"), *rows.toTypedArray())
        val selected = model.stations[1]
        val routes = routePlan(model, selected)
        assertEquals(model.stations.drop(2), routes.filter { it.kind == RouteKind.HOME }.map { it.station })
        assertEquals(RoutePlan(home, selected.position, RouteKind.SELECTED, selected), routes.last())
    }

    @Test fun invalidLogGridsCannotSupplyALivePosition() {
        val adif = "<CALL:5>K1ABC <GRIDSQUARE:4>RR73 <EOR>"
        val model = buildGridMap(
            listOf(sender.copy(grid = null)), adif, "EM86", "K4MBD", MapFilter(view = MapView.LIVE), now, cty,
        )
        assertTrue(model.stations.single().fromDxcc)
        assertNull(model.stations.single().grid)
        assertFalse("RR73" in model.cells)
        assertTrue(routePlan(model, null).isEmpty())
    }

    @Test fun signOffAndLegacyGridsFallBackToDxccWithoutRoutes() {
        val row = parseHeardDecode("W9XYZ K1ABC RR73", "12:00:00", "80m", "FT8", "3.573")!!
        assertNull(row.grid)
        for (grid in listOf(null, "RR73", "rr73", "RR79")) {
            val model = build(row.copy(grid = grid))
            val station = model.stations.single()
            assertTrue(station.fromDxcc)
            assertNull(station.grid)
            assertEquals(setOf("EM86"), model.cells.keys)
            assertTrue(routePlan(model, null).isEmpty())
        }
    }
}
