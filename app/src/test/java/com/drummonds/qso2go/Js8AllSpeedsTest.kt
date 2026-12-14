// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Js8AllSpeedsTest {
    @Test fun labeledLinesKeepTheDetectedSpeedWithoutAReceiveSelection() {
        val rows = parseJs8AllSpeeds("Fast\tKN4CRD: CQ CQ CQ EM73\nNormal\tHELLO WORLD", "12:00:00", "20m", "14.078")
        assertEquals(listOf("Fast", "Normal"), rows.map { it.js8Speed })
        assertEquals("KN4CRD", rows[0].callsign)
        assertEquals("JS8", rows[0].mode)
        assertEquals("14.078", rows[0].dialMhz)
        assertTrue(rows[1].callsign == null)
        assertEquals("HELLO WORLD", rows[1].text)
    }
}
