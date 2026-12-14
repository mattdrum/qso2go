// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicJs8PipelineTest {
    @Test fun micAudioResamplesAndFillsWindowsAtEveryJs8Speed() {
        val root = File(System.getProperty("user.dir"))
        val fixtures = listOf(root.resolve("fixtures"), root.resolve("../fixtures")).first { it.exists() }
        val wav = fixtures.resolve("regression/js8_synth_normal.wav").readBytes()
        val frame = ShortArray((wav.size - 44) / 2)
        ByteBuffer.wrap(wav, 44, wav.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(frame)

        val original = ShortArray(65 * 12_000)
        val repeatStride = frame.size + 12_000
        for (start in original.indices step repeatStride) {
            frame.copyInto(original, start, endIndex = minOf(frame.size, original.size - start))
        }
        val mic = resampleShorts(original, 12_000, 48_000)
        val resampler = StreamingPcmResampler(48_000, 12_000)
        val windows = allJs8Speeds.associateWith { SlotPcmWindow(js8PeriodMs(it)) }
        val strides = allJs8Speeds.associateWith { js8SlotSamples(it) }
        val counts = allJs8Speeds.associateWith { 0 }.toMutableMap()
        var samples = 0
        var energy = 0.0
        for (start in mic.indices step 4096) {
            val twelve = resampler.push(mic.copyOfRange(start, minOf(start + 4096, mic.size)))
            samples += twelve.size
            energy += twelve.sumOf { it.toDouble() * it }
            for ((speed, window) in windows) {
                val stride = strides.getValue(speed)
                val captures = window.push(twelve)
                for (capture in captures) assertEquals(speed, 2 * stride, capture.pcm.size)
                val count = counts.getValue(speed) + captures.size
                counts[speed] = count
                assertEquals(speed, (samples / stride - 1).coerceAtLeast(0), count)
            }
        }
        assertEquals(original.size, samples)
        val originalRms = sqrt(original.sumOf { it.toDouble() * it } / original.size)
        val resampledRms = sqrt(energy / samples)
        val differenceDb = 20 * log10(resampledRms / originalRms)
        assertTrue("RMS difference was $differenceDb dB", abs(differenceDb) <= 1.0)
    }
}
