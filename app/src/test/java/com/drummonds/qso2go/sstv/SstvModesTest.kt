// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import org.junit.Assert.*
import org.junit.Test

class SstvModesTest {
    @Test fun registry() {
        val expected = listOf(
            SstvModeInfo("Robot 36", 8, 320, 240),
            SstvModeInfo("Robot 72", 12, 320, 240),
            SstvModeInfo("Martin 1", 44, 320, 256),
            SstvModeInfo("Martin 2", 40, 320, 256),
            SstvModeInfo("Scottie 1", 60, 320, 256),
            SstvModeInfo("Scottie 2", 56, 320, 256),
            SstvModeInfo("Scottie DX", 76, 320, 256),
            SstvModeInfo("PD 50", 93, 320, 256),
            SstvModeInfo("PD 90", 99, 320, 256),
            SstvModeInfo("PD 120", 95, 640, 496),
            SstvModeInfo("PD 160", 98, 512, 400),
            SstvModeInfo("PD 180", 96, 640, 496),
            SstvModeInfo("PD 240", 97, 640, 496),
            SstvModeInfo("PD 290", 94, 800, 616),
            SstvModeInfo("Wraase SC2-180", 55, 320, 256)
        )
        assertEquals(15, SstvModes.all.size)
        assertEquals(15, SstvModes.all.map { it.info.visCode }.toSet().size)
        for (info in expected) {
            val spec = SstvModes.byVis(checkNotNull(info.visCode))
            assertEquals(info, spec?.info)
            assertSame(spec, SstvModes.byName(info.name))
        }
        assertNull(SstvModes.byVis(0))
        assertNull(SstvModes.byName("Unknown"))
    }

    @Test fun visFrames() {
        for (code in 0..127) {
            val tones = SstvVis.bits(code)
            assertEquals(10, tones.size)
            assertEquals(1200.0, tones.first(), 0.0)
            assertEquals(1200.0, tones.last(), 0.0)
            val parity = Integer.bitCount(code) % 2
            assertEquals(parity, SstvVis.parityBit(code))
            for (i in 0..7) {
                val bit = if (i == 7) parity else (code shr i) and 1
                assertEquals(if (bit == 1) 1100.0 else 1300.0, tones[i + 1], 0.0)
            }
            assertEquals(code, SstvVis.decode(tones))
            tones[8] = if (parity == 1) 1300.0 else 1100.0
            assertNull(SstvVis.decode(tones))
        }
    }

    @Test fun levels() {
        assertEquals(1500.0, SstvVis.levelToFrequency(0), 0.0)
        assertEquals(2300.0, SstvVis.levelToFrequency(255), 0.0)
        for (level in 0..255) {
            assertEquals(level, SstvVis.frequencyToLevel(SstvVis.levelToFrequency(level)))
        }
    }
}
