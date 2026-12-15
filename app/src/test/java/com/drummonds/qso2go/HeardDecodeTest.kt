// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeardDecodeTest {
    @Test fun rr73IsOnlyAReport() {
        val row = parseHeardDecode("K1ABC W9XYZ RR73", "12:00:00", "80m", "FT8", "3.573")!!
        assertNull(row.grid)
        assertEquals("RR73", row.report)
    }

    @Test fun receiveStartsEmptyAndOnlyHistoryIncludesPersistedRows() {
        val old = HeardDecode("12:00:00", "CQ K1ABC FN42", "K1ABC", "FN42", null, "20m", "FT8", "14.074")
        val fresh = old.copy(utc = "12:00:15", text = "CQ W9XYZ EM48", callsign = "W9XYZ", grid = "EM48")
        val start = HeardLists(history = listOf(old))
        assertEquals(emptyList<HeardDecode>(), start.session)
        val updated = start.receive(listOf(fresh, fresh), limit = 10)
        assertEquals(listOf(fresh), updated.session)
        assertEquals(listOf(fresh, old), updated.history)
        val next = updated.receive(listOf(old.copy(utc = "12:00:30")), limit = 1)
        assertEquals(listOf(old.copy(utc = "12:00:30")), next.session)
        assertEquals(next.session, next.history)
    }

    @Test fun textReceivePreservesCaseAndRepeatedLines() {
        for (mode in listOf("CW", "PSK31")) {
            val row = HeardDecode("12:00:00", "CQ de K4MBD", "K4MBD", null, null, mode = mode)
            assertEquals(row.text, displayHeardText(row.text, mode))
            assertEquals(row.callsign, displayHeardCall(row.callsign, mode))
            assertEquals(listOf(row, row), mergeHeardDecodes(listOf(row), listOf(row)))
        }
    }

    @Test
    fun parsesCqWithCallsignAndGrid() {
        val heard = parseHeardDecode("CQ DX OA4ENG FH17", "12:34:45")!!
        assertEquals("12:34:45", heard.utc)
        assertEquals("OA4ENG", heard.callsign)
        assertEquals("FH17", heard.grid)
        assertNull(heard.report)
    }

    @Test
    fun parsesDirectedCallAndSignalReport() {
        val heard = parseHeardDecode("SP9UPH F6DQZ +17", "12:34:45")!!
        assertEquals("F6DQZ", heard.callsign)
        assertNull(heard.grid)
        assertEquals("+17", heard.report)
    }

    @Test
    fun ignoresBridgeStatusInsteadOfMakingItHistory() {
        assertNull(parseHeardDecode("no decode", "12:34:45"))
        assertNull(parseHeardDecode("wav error -2", "12:34:45"))
    }

    @Test
    fun overlappingJs8WindowKeepsOriginalReceiveTimeAndContext() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Slow", utcDate = "20261010")
        val overlap = first.copy(utc = "12:00:30")
        val merged = mergeHeardDecodes(listOf(first), listOf(overlap), limit = 10)
        assertEquals(listOf(first), merged)
    }

    @Test
    fun sameTextInDifferentReceiveContextsIsNotAnOverlapDuplicate() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val anotherDial = first.copy(utc = "12:15:00", band = "40m", dialMhz = "7.078")
        assertEquals(2, mergeHeardDecodes(listOf(first), listOf(anotherDial), limit = 10).size)
    }

    @Test
    fun repeatedJs8MessageInLaterMinuteKeepsItsOwnReception() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val later = first.copy(utc = "12:02:00")
        val merged = mergeHeardDecodes(listOf(first), listOf(later), limit = 10)
        assertEquals(listOf(later, first), merged)
    }

    @Test
    fun overlappingReceptionDoesNotJumpAheadOfInterveningNewerMessage() {
        val older = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Slow", utcDate = "20261010")
        val newer = parseHeardDecode("K5DEF: HB EM74", "12:00:20", "20m", "JS8", "14.078")!!.copy(js8Speed = "Slow", utcDate = "20261010")
        val overlap = older.copy(utc = "12:00:30")
        assertEquals(listOf(newer, older), mergeHeardDecodes(listOf(newer, older), listOf(overlap), 10))
    }

    @Test
    fun sameClockTimeOnAnotherDateIsNotAnOverlap() {
        val first = parseHeardDecode("K4ABC: HB EM73", "23:59:55", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val nextDay = first.copy(utc = "00:00:05", utcDate = "20261011")
        assertEquals(2, mergeHeardDecodes(listOf(first), listOf(nextDay), 10).size)
    }

    @Test
    fun nextDaySameClockTimeDoesNotCollapse() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val nextDay = first.copy(utcDate = "20261011")
        assertEquals(2, mergeHeardDecodes(listOf(first), listOf(nextDay), 10).size)
    }

    @Test
    fun differentDialWithinSameBandRemainsDistinct() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val alternative = first.copy(dialMhz = "14.080", utc = "12:00:15")
        assertEquals(2, mergeHeardDecodes(listOf(first), listOf(alternative), 10).size)
    }

    @Test
    fun sameDateEveningAndMorningAreSeparateReceptions() {
        val evening = parseHeardDecode("K4ABC: HB EM73", "23:59:50", "20m", "JS8", "14.078")!!.copy(js8Speed = "Normal", utcDate = "20261010")
        val morning = evening.copy(utc = "00:00:10")
        assertEquals(listOf(evening, morning), mergeHeardDecodes(listOf(evening), listOf(morning), 10))
    }

    @Test
    fun nextTurboSlotIsNotAnOverlap() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Turbo", utcDate = "20261010")
        val next = first.copy(utc = "12:00:12")
        assertEquals(listOf(next, first), mergeHeardDecodes(listOf(first), listOf(next), 10))
    }

    @Test
    fun nextUltraSlotIsNotAnOverlap() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Ultra", utcDate = "20261010")
        val next = first.copy(utc = "12:00:08")
        assertEquals(listOf(next, first), mergeHeardDecodes(listOf(first), listOf(next), 10))
    }

    @Test
    fun onePeriodTurboOverlapStillCollapses() {
        val first = parseHeardDecode("K4ABC: HB EM73", "12:00:00", "20m", "JS8", "14.078")!!.copy(js8Speed = "Turbo", utcDate = "20261010")
        val overlap = first.copy(utc = "12:00:06")
        assertEquals(listOf(first), mergeHeardDecodes(listOf(first), listOf(overlap), 10))
    }

    @Test
    fun dedupKeepsTheNewestCopyOfTheSameMessage() {
        val old = parseHeardDecode("CQ HA1BF JN86", "12:34:30")!!
        val duplicate = parseHeardDecode("CQ HA1BF JN86", "12:34:45")!!
        val newer = parseHeardDecode("CQ G8KHF IO92", "12:34:45")!!
        assertEquals(listOf(newer, duplicate), mergeHeardDecodes(listOf(old), listOf(duplicate, newer), limit = 10))
    }
}
