// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreqMatchTest {
    @Test
    fun kHzAndMhzBothHit20mFt8Dial() {
        val a = matchFrequency("14074")
        val b = matchFrequency("14.074")
        assertTrue(a.banner.contains("20m FT8"))
        assertTrue(a.banner.contains("dial"))
        assertEquals(a.banner, b.banner)
    }

    @Test
    fun justAboveDialIsInsideTheWindow() {
        val hit = matchFrequency("14.076")
        assertTrue(hit.banner.contains("14.074"))
        assertTrue(hit.banner.contains("not to this frequency"))
    }

    @Test
    fun pskIsASignalCenterNotADial() {
        val hit = matchFrequency("14.070")
        assertTrue(hit.banner.contains("PSK31"))
        assertTrue(hit.banner.contains("not the dial"))
        assertTrue(!hit.banner.contains("USB dial 14.070"))
    }

    @Test
    fun sharedDialReturnsBothModes() {
        val hit = matchFrequency("10.140")
        assertTrue(hit.banner.contains("FT4"))
        assertTrue(hit.banner.contains("JS8"))
    }

    @Test
    fun garbageIsNotAWindow() {
        assertTrue(matchFrequency("nope").banner.contains("No frequency"))
        assertTrue(matchFrequency("1.000").banner.contains("No standard window"))
    }
}
