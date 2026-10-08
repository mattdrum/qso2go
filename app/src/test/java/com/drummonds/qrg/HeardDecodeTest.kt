// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeardDecodeTest {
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
    fun dedupKeepsTheNewestCopyOfTheSameMessage() {
        val old = parseHeardDecode("CQ HA1BF JN86", "12:34:30")!!
        val duplicate = parseHeardDecode("CQ HA1BF JN86", "12:34:45")!!
        val newer = parseHeardDecode("CQ G8KHF IO92", "12:34:45")!!
        assertEquals(listOf(newer, duplicate), mergeHeardDecodes(listOf(old), listOf(duplicate, newer), limit = 10))
    }
}
