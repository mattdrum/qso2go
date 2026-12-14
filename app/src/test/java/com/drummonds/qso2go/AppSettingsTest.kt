// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test fun defaultsEnableAllJs8Speeds() {
        assertEquals(setOf("Slow", "Normal", "Fast", "Turbo", "Ultra"), AppSettings().js8Speeds)
    }

    @Test fun storedJs8SpeedsKeepSupportedSelectionsAndRecoverEmptySets() {
        assertEquals(setOf("Slow", "Turbo"), normalizeJs8Speeds(setOf("Slow", "Turbo", "unknown")))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(null))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(emptySet()))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(setOf("unknown")))
    }

    @Test fun js8SpeedTogglesKeepAtLeastOneSelection() {
        val normal = setOf("Normal")
        assertEquals(normal, toggleJs8Speed(normal, "Normal"))
        val withFast = toggleJs8Speed(normal, "Fast")
        assertEquals(setOf("Normal", "Fast"), withFast)
        assertEquals(normal, toggleJs8Speed(withFast, "Fast"))
    }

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
