// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.*
import org.junit.Test

class ModeSuggestionTest {
    @Test fun dialSlots() {
        assertEquals("FT8", suggestMode(14_074_000, "CW")?.mode)
        assertNull(suggestMode(14_074_000, "FT8"))
        assertEquals("SSTV", suggestMode(14_230_000, "FT8")?.mode)
        assertEquals("JS8", suggestMode(7_078_000, "CW")?.mode)
        assertNull(suggestMode(12_345_678, "CW"))
        assertNull(suggestMode(10_140_000, "JS8"))
        assertEquals(14_074_000L, suggestMode(14_073_750, "AM")?.dialHz)
        assertNull(suggestMode(14_074_251, "AM"))
    }

    @Test fun signalCenters() {
        val psk = tuneFor("PSK31", "20m")!!
        for (hz in listOf(14_068_500L, 14_070_000L)) {
            assertEquals(ModeSuggestion("PSK31", psk.label, 14_068_500), suggestMode(hz, "CW"))
        }
        assertEquals(14_081_500L, suggestMode(14_083_000, "USB")?.dialHz)
    }
}
