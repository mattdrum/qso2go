// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class ResamplerTest {
    @Test fun ratios() {
        for ((rate, out) in listOf(12000.0 to 48000, 240000.0 to 48000,
            192000.0 to 12000, 11999.0 to 12000, 11999.6 to 12000)) {
            val n = rate.toInt()
            fun input(hz: Int) = FloatArray(n) { sin(2 * PI * it * hz / rate).toFloat() }
            val x = input(1000)
            val y = Resampler(rate, out).process(x)
            assertEquals(out, y.size)
            val pass = tone(y, out, 1000)
            assertEquals(1.0, pass, 0.001)
            val r = Resampler(rate, out)
            var pos = 0
            val chunks = FloatArray(out)
            for (k in 0 until n step 137) {
                val segment = r.process(x.copyOfRange(k, min(n, k + 137)))
                segment.copyInto(chunks, pos)
                pos += segment.size
            }
            assertEquals(out, pos)
            assertArrayEquals(y, chunks, 0f)
            val leakage = when {
                rate > out -> tone(Resampler(rate, out).process(input(out - 1000)), out, 1000)
                out > 2 * rate -> tone(y, out, rate.toInt() - 1000)
                // Near-unity conversion places the first image near Nyquist.
                // Bound total residual power there, including fractional spurs.
                else -> {
                    val stop = Resampler(rate, out).process(input(5998))
                    sqrt(stop.copyOfRange(out / 2, out).sumOf { it.toDouble().pow(2) } * 4 / out)
                }
            }
            println("Resampler $rate -> $out amplitude $pass rejection ${db(pass / leakage)} dB")
            assertTrue(db(pass / leakage) >= 50)
        }
    }
}
