// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class HeardHistoryTest {
    @Test fun historyDiscardsLegacyRr73Grids() {
        val legacy = HeardDecode("12:00:00", "W9XYZ K1ABC RR73", "K1ABC", "RR73", "RR73")
        val cq = HeardDecode("11:59:00", "CQ K1ABC FN42", "K1ABC", "FN42", null)
        val stored = encodeHeardHistory(listOf(legacy, legacy.copy(grid = "rr73"), cq))
        val cleaned = legacy.copy(grid = null)
        assertEquals(listOf(cleaned, cleaned, cq), decodeHeardHistory(stored))
    }

    @Test fun historyRoundTripsDateAndSpeedButPreservesLegacyUnknownDate() {
        val current = HeardDecode("12:00:00", "K4ABC: HB EM73", "K4ABC", "EM73", null,
            band = "20m", mode = "JS8", dialMhz = "14.078", js8Speed = "Normal", utcDate = "20261010")
        val old = current.copy(utcDate = null)
        val stored = encodeHeardHistory(listOf(current, old))
        assertEquals(listOf(current, old), decodeHeardHistory(stored))
        val nineFields = stored.lineSequence().last().split('\t').take(9).joinToString("\t")
        assertEquals(listOf(old), decodeHeardHistory(nineFields))
        val tenFields = stored.lineSequence().first().split('\t').take(10).joinToString("\t")
        assertEquals(listOf(current), decodeHeardHistory(tenFields))
    }

    @Test
    fun historyRoundTripsWithoutLosingItsColumns() {
        val entries = listOf(
            HeardDecode("12:34:45", "CQ DX OA4ENG FH17", "OA4ENG", "FH17", null, band = "20m", mode = "FT8", dialMhz = "14.074",
                snrDb = -16, dtSec = 0.2, audioHz = 1377),
            HeardDecode("12:35:00", "SP9UPH F6DQZ +17", "F6DQZ", null, "+17", band = "40m", mode = "FT8", dialMhz = "7.074"),
        )
        assertEquals(entries, decodeHeardHistory(encodeHeardHistory(entries)))
    }

    @Test
    fun historyKeepsOnlyTheMostRecentEntries() {
        val entries = (0 until 505).map { HeardDecode("12:00:00", "CQ K${it}ABC EM10", "K${it}ABC", "EM10", null) }
        val restored = decodeHeardHistory(encodeHeardHistory(entries, limit = 500))
        assertEquals(500, restored.size)
        assertEquals("CQ K0ABC EM10", restored.first().text)
        assertEquals("CQ K499ABC EM10", restored.last().text)
    }
}
