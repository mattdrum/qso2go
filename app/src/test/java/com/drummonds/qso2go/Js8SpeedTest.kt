// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class Js8SpeedTest {
    @Test fun speedsUseThePinnedJs8CallPeriodsAndDoNotInventADial() {
        assertEquals(0, js8SpeedCode("Normal"))
        assertEquals(1, js8SpeedCode("Fast"))
        assertEquals(2, js8SpeedCode("Turbo"))
        assertEquals(4, js8SpeedCode("Slow"))
        assertEquals(8, js8SpeedCode("Ultra"))
        assertEquals(15_000L, js8PeriodMs("Normal"))
        assertEquals(10_000L, js8PeriodMs("Fast"))
        assertEquals(6_000L, js8PeriodMs("Turbo"))
        assertEquals(30_000L, js8PeriodMs("Slow"))
        assertEquals(4_000L, js8PeriodMs("Ultra"))
        assertEquals(30 * 12_000, js8SlotSamples("Slow"))
        assertEquals(0, js8SpeedCode("nope"))
    }
}
