// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test fun callsignNormalizesAndCapsLength() {
        assertEquals("K4MBD/P", normalizeCallsign("  k4-mbd/p! "))
        assertEquals("0123456789AB", normalizeCallsign("0123456789abcde"))
        assertEquals("", normalizeCallsign(" !ø "))
    }

    @Test fun maidenheadGridChecksFieldAndSubsquareRanges() {
        assertTrue(isValidGrid("EM73"))
        assertTrue(isValidGrid(" rr99xx "))
        assertFalse(isValidGrid(""))
        assertFalse(isValidGrid("SM73"))
        assertFalse(isValidGrid("EM7A"))
        assertFalse(isValidGrid("EM73YB"))
        assertFalse(isValidGrid("EM73A"))
        assertFalse(isValidGrid("EM73AB12"))
    }

    @Test fun highlightingMatchesRecipientsRatherThanSenders() {
        val ft8 = HeardDecode("12:00", "K4MBD W1AW -10", "W1AW", null, "-10", mode = "FT8")
        val js8 = ft8.copy(text = "W1AW: K4MBD>HELLO", mode = "JS8")
        assertTrue(isAddressedToStation(ft8, "K4MBD"))
        assertTrue(isAddressedToStation(js8, "K4MBD"))
        assertFalse(isAddressedToStation(js8, "W1AW"))
        assertFalse(isAddressedToStation(ft8, "K4MB"))
    }
}
