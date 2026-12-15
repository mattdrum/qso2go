// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import org.junit.Assert.*
import org.junit.Test

class ListenGainTest {
    @Test fun ramp() {
        val gain = ListenGain(48000)
        fun block() = FloatArray(240) { 1f }.also { gain.apply(it, it.size) }
        gain.volume = 0.5
        assertEquals(0.625f, block().last(), 1e-6f)
        assertEquals(0.25f, block().last(), 1e-6f)
        gain.mute = true
        assertEquals(0.125f, block().last(), 1e-6f)
        assertEquals(0f, block().last(), 0f)
        assertTrue(block().all { it == 0f })
        gain.mute = false
        assertEquals(0.125f, block().last(), 1e-6f)
    }

    @Test fun saturation() {
        val out = ShortArray(5)
        toPcm16(floatArrayOf(-50f, -1f, 0f, 1f, 50f), 5, out)
        assertEquals(-32767, out.first().toInt())
        assertEquals(32767, out.last().toInt())
        assertTrue(out.toList().zipWithNext().all { (a, b) -> a < b })
    }
}
