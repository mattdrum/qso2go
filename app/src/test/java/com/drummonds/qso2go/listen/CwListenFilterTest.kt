// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class CwListenFilterTest {
    private val rate = 12000
    private fun input(interference: Boolean): ShortArray {
        val rng = Random(21)
        return ShortArray(rate) {
            val t = 2 * PI * it / rate
            val wanted = if (it < rate / 2) sin(700 * t) else 0.0
            val other = if (interference) sin(900 * t) + 0.1 * (rng.nextDouble() - 0.5) else 0.0
            (12000 * (wanted + other)).roundToInt().toShort()
        }
    }

    @Test fun widthsAndRingDown() {
        for (width in CW_WIDTHS) {
            fun run(noisy: Boolean): FloatArray {
                val filter = CwListenFilter(rate)
                filter.configure(700.0, width.toDouble())
                return filter.process(input(noisy), rate)
            }
            val x = run(true)
            val pass = tone(x, rate, 600, rate / 4, rate / 2)
            val other = tone(x, rate, 800, rate / 4, rate / 2)
            val clean = run(false)
            val ringMs = (clean.indexOfLast { abs(it) > pass * 0.01 } - rate / 2) * 1000.0 / rate
            println("CW audio width $width amplitude $pass rejection ${db(pass / other)} dB ring to 1% $ringMs ms")
            assertEquals(12000 / 32768.0, pass, 0.005)
            assertTrue(ringMs in 0.0..100.0)
            if (width <= 250) assertTrue(db(pass / other) >= 30)
        }
    }

    @Test fun chunksAndRetune() {
        val x = input(true)
        fun run(chunk: Int): FloatArray {
            val filter = CwListenFilter(rate)
            val y = FloatArray(rate)
            for (base in listOf(0, rate / 4)) {
                if (base > 0) filter.configure(900.0, 100.0)
                val end = if (base == 0) rate / 4 else rate
                for (k in base until end step chunk) {
                    val pcm = x.copyOfRange(k, min(k + chunk, end))
                    filter.process(pcm, pcm.size).copyInto(y, k)
                }
            }
            return y
        }
        val y = run(rate)
        assertArrayEquals(y, run(37), 0f)
        val jump = (1 until rate).maxOf { abs(y[it] - y[it - 1]) }
        println("CW retune peak sample jump $jump")
        assertTrue(jump < 0.28f)
        assertEquals(12000 / 32768.0, tone(y, rate, 600), 0.005)
    }
}

private fun tone(x: FloatArray, rate: Int, hz: Int, start: Int = x.size / 2, end: Int = x.size): Double {
    var a = 0.0
    var b = 0.0
    for (k in start until end) {
        val phase = 2 * PI * k * hz / rate
        a += x[k] * cos(phase)
        b += x[k] * sin(phase)
    }
    return 2 * sqrt(a * a + b * b) / (end - start)
}

private fun db(ratio: Double) = 20 * log10(ratio)
