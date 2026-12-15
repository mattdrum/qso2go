// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

internal fun tone(x: FloatArray, rate: Int, hz: Int, start: Int = x.size / 2, end: Int = x.size): Double {
    var a = 0.0
    var b = 0.0
    for (k in start until end) {
        val phase = 2 * PI * k * hz / rate
        a += x[k] * cos(phase)
        b += x[k] * sin(phase)
    }
    return 2 * sqrt(a * a + b * b) / (end - start)
}

internal fun db(ratio: Double) = 20 * log10(ratio)

class IqDemodTest {
    private val rate = 48000
    private val audio = 12000

    private fun ssb(mode: ListenMode, hz: Int, offset: Int = 0, second: Int = 0): FloatArray {
        val d = IqDemod(rate.toDouble())
        d.configure(mode, tuneOffsetHz = offset.toDouble())
        val i = FloatArray(rate)
        val q = FloatArray(rate)
        for (k in i.indices) {
            val t = 2 * PI * k / rate
            i[k] = (0.6 * cos(t * hz) + if (second == 0) 0.0 else 0.3 * cos(t * second)).toFloat()
            q[k] = (0.6 * sin(t * hz) + if (second == 0) 0.0 else 0.3 * sin(t * second)).toFloat()
        }
        return d.process(i, q, rate)
    }

    @Test fun sidebands() {
        for ((mode, sign) in listOf(ListenMode.USB to 1, ListenMode.LSB to -1)) {
            val pass = tone(ssb(mode, sign * 1000), audio, 1000)
            val reject = tone(ssb(mode, -sign * 1000), audio, 1000)
            println("$mode amplitude $pass rejection ${db(pass / reject)} dB")
            assertEquals(0.6, pass, 0.01)
            assertTrue(db(pass / reject) >= 40)
            val both = ssb(mode, 7500 + sign * 1000, 7500, 7500 + sign * 2200)
            assertEquals(0.6, tone(both, audio, 1000), 0.01)
            assertEquals(0.3, tone(both, audio, 2200), 0.01)
        }
    }

    @Test fun am() {
        val d = IqDemod(rate.toDouble())
        d.configure(ListenMode.AM)
        val i = FloatArray(rate * 2) { (0.4 * (1 + 0.8 * cos(2 * PI * it * 1000 / rate))).toFloat() }
        val x = d.process(i, FloatArray(i.size), i.size)
        val a = tone(x, audio, 1000)
        val thd = sqrt((2..5).sumOf { tone(x, audio, it * 1000).pow(2) }) / a
        val dc = x.copyOfRange(audio, x.size).average()
        println("AM amplitude $a DC $dc THD ${100 * thd}%")
        assertEquals(0.8, a, 0.02)
        assertEquals(0.0, dc, 0.001)
        assertTrue(thd < 0.05)
    }

    private fun fm(mode: ListenMode, hz: Int, dev: Int, noise: Double = 0.0): FloatArray {
        val fs = if (mode == ListenMode.WFM) 240000 else rate
        val d = IqDemod(fs.toDouble())
        d.configure(mode)
        val rng = Random(7)
        val i = FloatArray(fs)
        val q = FloatArray(fs)
        var phase = 0.0
        for (k in i.indices) {
            phase += 2 * PI * dev / fs * sin(2 * PI * hz * k / fs)
            i[k] = (cos(phase) + noise * (rng.nextDouble() - 0.5)).toFloat()
            q[k] = (sin(phase) + noise * (rng.nextDouble() - 0.5)).toFloat()
        }
        return d.process(i, q, fs)
    }

    @Test fun narrowFm() {
        for (noise in listOf(0.0, 0.2)) {
            val x = fm(ListenMode.NFM, 1000, 3000, noise)
            val a = tone(x, audio, 1000)
            val power = x.copyOfRange(audio / 2, audio).sumOf { it.toDouble().pow(2) } / (audio / 2)
            val snr = db(a / sqrt(2 * power - a * a))
            println("NFM noise $noise amplitude $a SNR $snr dB")
            assertEquals(0.6, a, 0.03)
            assertTrue(snr > if (noise == 0.0) 35 else 25)
        }
    }

    @Test fun wideFm() {
        fun amplitude(hz: Int): Double {
            val x = fm(ListenMode.WFM, hz, 75000)
            assertEquals(48000, x.size)
            return tone(x, 48000, hz)
        }
        fun expected(hz: Int) = 1 / sqrt(1 + (2 * PI * hz * 75e-6).pow(2))
        val low = amplitude(1000)
        val high = amplitude(15000)
        println("WFM 1k $low 15k $high rolloff ${db(high / low)} dB")
        assertEquals(expected(1000), low, 0.04)
        assertEquals(db(expected(15000) / expected(1000)), db(high / low), 1.0)
    }

    @Test fun cw() {
        val d = IqDemod(rate.toDouble())
        d.configure(ListenMode.CW, 250.0, 300.0)
        fun input(angle: Double) = FloatArray(rate) {
            val t = 2 * PI * it / rate
            ((if (it < rate / 2) 0.5 * cos(300 * t - angle) else 0.0) + 0.5 * cos(700 * t - angle)).toFloat()
        }
        val x = d.process(input(0.0), input(PI / 2), rate)
        val pass = tone(x, audio, 600, 3000, 6000)
        val reject = tone(x, audio, 1000, 9000)
        println("CW amplitude $pass rejection ${db(pass / reject)} dB")
        assertEquals(0.5, pass, 0.01)
        assertTrue(db(pass / reject) >= 30)
        assertTrue(tone(x, audio, 600, 9000) < 0.001)
    }

    @Test fun arbitraryChunkBoundaries() {
        val n = 12001
        val i = FloatArray(n) { cos(0.17 * it).toFloat() }
        val q = FloatArray(n) { sin(0.17 * it).toFloat() }
        for (mode in ListenMode.values()) {
            val fs = if (mode == ListenMode.WFM) 250000.0 else 48000.0
            fun receiver() = IqDemod(fs).apply { configure(mode, tuneOffsetHz = 321.0) }
            val whole = receiver().process(i, q, n)
            val d = receiver()
            val chunks = FloatArray(whole.size)
            var pos = 0
            var k = 0
            val rng = Random(17)
            while (k < n) {
                val end = min(n, k + rng.nextInt(1, 128))
                val chunk = d.process(i.copyOfRange(k, end), q.copyOfRange(k, end), end - k)
                chunk.copyInto(chunks, pos)
                pos += chunk.size
                k = end
            }
            assertEquals(whole.size, pos)
            assertArrayEquals(mode.label, whole, chunks, 0f)
        }
    }
}
