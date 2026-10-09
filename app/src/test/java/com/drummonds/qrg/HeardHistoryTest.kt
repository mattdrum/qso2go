// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Test

class HeardHistoryTest {
    @Test
    fun historyRoundTripsWithoutLosingItsColumns() {
        val entries = listOf(
            HeardDecode("12:34:45", "CQ DX OA4ENG FH17", "OA4ENG", "FH17", null, band = "20m", mode = "FT8", dialMhz = "14.074"),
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
