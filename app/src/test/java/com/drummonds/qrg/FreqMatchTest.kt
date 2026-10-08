// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreqMatchTest {
    @Test
    fun kHzAndMhzBothHit20mFt8Dial() {
        val a = matchFrequency("14074")
        val b = matchFrequency("14.074")
        assertTrue(a.banner.startsWith("Dial 14.074."))
        assertTrue(a.banner.contains("20m FT8"))
        assertEquals(a.banner, b.banner)
    }

    @Test
    fun justAboveDialNamesTheRealDial() {
        val hit = matchFrequency("14.076")
        assertTrue(hit.banner.contains("Dial 14.076"))
        assertTrue(hit.banner.contains("14.074"))
        assertTrue(!hit.banner.contains("not to this frequency"))
    }

    @Test
    fun typingThePskCenterDoesNotCallItTheDial() {
        val hit = matchFrequency("14.070")
        assertTrue(hit.banner.contains("Signal 14.070"))
        assertTrue(hit.banner.contains("PSK31"))
        assertTrue(hit.banner.contains("not the dial"))
        assertTrue(hit.banner.contains("Dial 14.0685"))
    }

    @Test
    fun pickerWritesDialAndKeepsSignalSeparate() {
        val psk = tuneFor("PSK31", "20m")!!
        assertEquals(14_068_500L, psk.dialHz)
        assertEquals(14_070_000L, psk.signalHz)
        assertTrue(psk.label.contains("signal 14.070"))
        assertTrue(psk.label.contains("dial 14.0685"))
        val ft8 = tuneFor("FT8", "20m")!!
        assertEquals(14_074_000L, ft8.dialHz)
        assertNull(ft8.signalHz)
        assertEquals(7_074_000L, tuneFor("FT8", "40m")!!.dialHz)
    }

    @Test
    fun sharedDialReturnsBothModes() {
        val hit = matchFrequency("10.140")
        assertTrue(hit.banner.contains("FT4"))
        assertTrue(hit.banner.contains("JS8"))
        assertTrue(hit.banner.contains("Dial 10.140"))
    }

    @Test
    fun garbageIsNotAWindow() {
        assertTrue(matchFrequency("nope").banner.contains("No frequency"))
        assertTrue(matchFrequency("1.000").banner.contains("No standard window"))
    }

    @Test
    fun overlappingModesStackOnTheStrip() {
        val spans = modeSpans("20m")
        val ft8 = spans.single { it.mode == "FT8" }
        val js8 = spans.single { it.mode == "JS8" }
        val ft4 = spans.single { it.mode == "FT4" }
        val psk = spans.single { it.mode == "PSK31" }
        assertEquals(14_074_000L, ft8.startHz)
        assertEquals(14_077_000L, ft8.endHz)
        assertTrue(!ft8.signal)
        assertEquals(14_070_000L, (psk.startHz + psk.endHz) / 2)
        assertTrue(psk.signal)
        assertTrue(js8.row != ft4.row)
        assertTrue(spans.any { it.mode == "WSPR" })
    }
}
