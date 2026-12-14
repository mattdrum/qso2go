// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.*
import org.junit.Test

class UiContextTest {
    @Test fun historyScopesBandAndModeButIncludesAlternateDials() {
        val primary = HeardDecode("01:00:00", "CQ K1ABC FN42", "K1ABC", "FN42", null, "20m", "FT8", "14.074")
        val alternate = primary.copy(dialMhz = "14.075", text = "CQ W9XYZ EN37")
        val wrongBand = primary.copy(band = "40m")
        val wrongMode = primary.copy(mode = "FT4")
        val legacy = primary.copy(band = null, mode = null)
        assertEquals(listOf(primary, alternate), historyForContext(listOf(primary, alternate, wrongBand, wrongMode, legacy), "20m", "FT8"))
        assertEquals(emptyList<HeardDecode>(), historyForContext(listOf(wrongBand, legacy), "20m", "FT8"))
    }

    @Test fun tablePrimaryDoesNotInventOrConsumeManualAlternate() {
        val main = tuneFor("FT8", "20m")!!
        assertEquals(14_074_000L, main.dialHz)
        assertEquals(7_074_000L, tuneFor("FT8", "40m")!!.dialHz)
        assertEquals(14_080_000L, tuneFor("FT4", "20m")!!.dialHz)
        val manualDial = "14.075"
        assertEquals(14_075_000L, parseFrequency(manualDial))
        assertEquals(main, tuneFor("FT8", "20m"))
        assertNull(tuneFor("FT4", "160m"))
    }
}
