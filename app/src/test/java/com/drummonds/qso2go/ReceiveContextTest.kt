// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiveContextTest {
    @Test fun delayedDecodeUsesTheContextSavedAtSlotStart() {
        val captured = ReceiveContext("20m", "JS8", "14.078", "12:00:00")
        val retuned = ReceiveContext("40m", "FT8", "7.074", "12:00:15")
        val row = captured.parse("KN4CRD: CQ CQ CQ EM73").single()
        assertEquals("20m", row.band)
        assertEquals("JS8", row.mode)
        assertEquals("14.078", row.dialMhz)
        assertEquals("12:00:00", row.utc)
        assertNotEquals(retuned.mode, row.mode)
    }

    @Test fun cwAndPskUseTextReceive() {
        assertEquals(listOf("CW", "PSK31"), modes().filter(::supportsTextReceive))
        assertFalse(supportsWidebandReceive("CW"))
        assertFalse(supportsWidebandReceive("PSK31"))
    }

    @Test fun onlyVerifiedReceiveModesAreEnabled() {
        assertTrue(supportsWidebandReceive("JS8"))
        assertTrue(supportsWidebandReceive("FT8"))
        assertFalse(supportsWidebandReceive("FT4"))
        assertFalse(supportsWidebandReceive("WSPR"))
    }
}
