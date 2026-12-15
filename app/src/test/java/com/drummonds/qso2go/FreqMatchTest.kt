// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreqMatchTest {
    @Test fun sstvDialChoices() {
        assertEquals(14_230_000L, tuneFor("SSTV", "20m")!!.dialHz)
        assertNull(tuneFor("SSTV", "20m")!!.signalHz)
        assertEquals(listOf(14_230_000L, 14_233_000L), dialsFor("20m", "SSTV").map { it.dialHz })
        assertTrue(matchFrequency("145.800").banner.contains("2m SSTV"))
        assertEquals("2m", bandNear(145_800_000))
    }

    @Test fun cwUsesUsbDialFrequencies() {
        assertEquals(listOf("FT8", "FT4", "JS8", "CW", "PSK31", "WSPR", "RTTY", "SSTV"), modes())
        assertEquals(14_030_000L, tuneFor("CW", "20m")!!.dialHz)
        assertEquals("14.030", mhzText(tuneFor("CW", "20m")!!.dialHz))
        bands().forEach { assertNull(tuneFor("CW", it)!!.signalHz) }
    }

    @Test fun waterfallTapMapsAndClampsTheAudioFrequency() {
        assertEquals(0.0, waterfallTapToHz(-10f, 400f), 0.001)
        assertEquals(750.0, waterfallTapToHz(100f, 400f), 0.001)
        assertEquals(3_000.0, waterfallTapToHz(500f, 400f), 0.001)
        assertEquals(0.0, waterfallTapToHz(100f, 0f), 0.001)
    }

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
    fun ft4On40mUsesTheHalfKilohertzDial() {
        val dial = tuneFor("FT4", "40m")!!
        assertEquals(7_047_500L, dial.dialHz)
        assertEquals("7.0475", mhzText(dial.dialHz))
        assertEquals(dial.dialHz, parseFrequency("7.0475"))
        assertEquals(7047.5, dialKhz(dial.dialHz), 0.0)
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
    fun stripMatchesTheWaterfallWindow() {
        val onFt8 = waterfallSpans("20m", 14_074_000)
        val ft8 = onFt8.single { it.mode == "FT8" }
        assertEquals(14_074_000L, ft8.startHz)
        assertEquals(14_077_000L, ft8.endHz)
        assertTrue(onFt8.none { it.mode == "PSK31" })
        val onPsk = waterfallSpans("20m", 14_068_500)
        val psk = onPsk.single { it.mode == "PSK31" }
        assertEquals(0.5f, waterfallFraction(14_070_000, 14_068_500), 0.001f)
        assertEquals("PSK31", psk.label)
    }

    @Test
    fun modeAndDialChoicesStaySeparate() {
        assertTrue(modesOn("20m").contains("FT8"))
        val ft8Dials = dialsFor("20m", "FT8")
        assertEquals(listOf(14_074_000L), ft8Dials.map { it.dialHz })
        assertEquals("FT8", ft8Dials.single().mode)
    }

    @Test
    fun sevenOhSevenFourIsFortyMeters() {
        assertEquals("40m", bandNear(7_074_000))
        assertEquals("20m", bandNear(14_074_000))
    }
}
