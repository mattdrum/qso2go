// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class UsbDemodTest {
    @Test fun nativeModesAndLimits() {
        val limits = listOf(
            Triple(2700, 500, 4000), Triple(2700, 500, 4000), Triple(8000, 2000, 12000),
            Triple(12500, 5000, 25000), Triple(180000, 50000, 220000), Triple(500, 50, 2000),
        )
        assertEquals(600, DEFAULT_CW_PITCH_HZ)
        assertEquals(limits.size, UsbDemodMode.values().size)
        UsbDemodMode.values().forEachIndexed { id, mode ->
            val (default, min, max) = limits[id]
            assertEquals(id, mode.nativeId)
            assertEquals(mode.name, mode.label)
            assertEquals(default, clampBandwidth(mode, 0))
            assertEquals(default, clampBandwidth(mode, -1))
            assertEquals(min, clampBandwidth(mode, 1))
            assertEquals(min + 10, clampBandwidth(mode, min + 10))
            assertEquals(max, clampBandwidth(mode, Int.MAX_VALUE))
        }
    }
}
