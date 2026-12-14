// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Js8HeardDecodeTest {
    @Test fun cqSenderAndSavedTuningContextArePreserved() {
        val row = parseHeardDecode("KN4CRD: CQ CQ CQ EM73", "12:00:00", "20m", "JS8", "14.078")!!
        assertEquals("KN4CRD", row.callsign)
        assertEquals("EM73", row.grid)
        assertEquals("20m", row.band)
        assertEquals("JS8", row.mode)
        assertEquals("14.078", row.dialMhz)
    }

    @Test fun dataFrameDoesNotInventASender() {
        val row = parseHeardDecode("HELLO WORLD", "12:00:00", "20m", "JS8", "14.078")!!
        assertNull(row.callsign)
        assertEquals("HELLO WORLD", row.text)
    }
}
