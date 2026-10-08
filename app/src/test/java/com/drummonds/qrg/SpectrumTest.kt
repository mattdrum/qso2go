// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumTest {
    @Test
    fun oneKilohertzPeaksAtBin341() {
        val samples = FloatArray(FFT_N) { i ->
            sin(2.0 * PI * 1000.0 * i / 48_000.0).toFloat()
        }
        // 48000/16384 = 2.9297 Hz/bin, same as WSJT-X. 1000/2.9297 = 341.33
        assertEquals(341, peakBin(samples))
        val row = waterfallRow(samples)
        assertEquals(341, row.indices.maxBy { row[it] })
    }
}
