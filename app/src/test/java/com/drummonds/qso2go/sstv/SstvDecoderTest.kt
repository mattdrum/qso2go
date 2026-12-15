// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import java.util.Random
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class SstvDecoderTest {
    private class Receiver : SstvListener {
        val image = SstvImageBuilder()
        val starts = mutableListOf<Pair<SstvModeInfo, Boolean>>()
        val ends = mutableListOf<Pair<Int, Boolean>>()
        override fun onImageStart(mode: SstvModeInfo, viaVis: Boolean) {
            assertEquals(starts.size, ends.size)
            starts.add(mode to viaVis)
            image.onImageStart(mode, viaVis)
        }
        override fun onLine(mode: SstvModeInfo, line: Int, argb: IntArray) {
            assertEquals(image.mode, mode)
            assertEquals(image.linesReceived, line)
            assertEquals(mode.width, argb.size)
            assertTrue(argb.all { it ushr 24 == 255 })
            image.onLine(mode, line, argb)
        }
        override fun onImageEnd(mode: SstvModeInfo, completedLines: Int, complete: Boolean) {
            assertEquals(image.mode, mode)
            assertEquals(image.linesReceived, completedLines)
            assertEquals(mode.height == completedLines, complete)
            ends.add(completedLines to complete)
            image.onImageEnd(mode, completedLines, complete)
        }
    }

    @Test fun visTable() {
        for (format in Format.values()) {
            val r = Receiver()
            val decoder = SstvDecoder(12000, r)
            decoder.feed(SstvEncoder(format).encode(headerOnly = true))
            decoder.flush()
            assertEquals(format.title, listOf(format.info to true), r.starts)
        }
    }

    private fun checkMode(f: Format, condition: String, rate: Int = 12000, skew: Double = 1.0): IntArray {
        val vis = condition != "no VIS"
        val audio = SstvEncoder(f, rate, skew).encode(vis = vis)
        val random = Random(12345)
        if (condition == "noise") {
            // 13 dB full-band SNR before clipping, sinusoid RMS = peak / sqrt(2).
            val sigma = 20000 / sqrt(2.0 * 10.0.pow(1.3))
            for (i in audio.indices) {
                audio[i] = (audio[i] + sigma * random.nextGaussian()).roundToInt()
                    .coerceIn(-32768, 32767).toShort()
            }
        }
        val r = Receiver()
        val decoder = SstvDecoder(rate, r)
        if (condition == "chunks") {
            var i = 0
            val chunk = ShortArray(4096)
            while (i < audio.size) {
                val n = min(audio.size - i, 1 + random.nextInt(chunk.size))
                audio.copyInto(chunk, 0, i, i + n)
                decoder.feed(chunk, n)
                i += n
            }
        } else decoder.feed(audio)
        decoder.flush()
        val label = "${f.title} $condition"
        assertEquals(label, listOf(f.info to vis), r.starts)
        assertEquals(label, listOf(f.h to true), r.ends)
        val actual = r.image.pixels
        val reference = SstvTestImage.resized(f.w, f.h)
        var error = 0L
        for (i in actual.indices) for (shift in 0..16 step 8) {
            error += abs((actual[i] shr shift and 255) - (reference[i] shr shift and 255))
        }
        val mae = error / (3.0 * actual.size)
        println("$label MAE %.3f line %.6f".format(mae, decoder.measuredLineSeconds))
        val expected = f.lineMs * skew / 1000
        assertEquals(label, expected, decoder.measuredLineSeconds, expected * .0005)
        // Clean RGB measured 0.03..0.68, paired chroma up to 2.43 (R36).
        // At 13 dB, RGB measured 9.2..9.4 and YUV 17.5..18.3.
        val limit = when {
            condition == "noise" -> if (f == Format.R36 || f == Format.PD120) 21.0 else 11.0
            f == Format.R36 -> 3.0
            else -> 1.5
        }
        assertTrue("$label MAE $mae >= $limit", mae < limit)
        return actual
    }

    private fun exercise(f: Format) {
        val clean = checkMode(f, "clean")
        assertArrayEquals(clean, checkMode(f, "chunks"))
        checkMode(f, "no VIS")
        checkMode(f, "fast", skew = .999)
        checkMode(f, "slow", skew = 1.001)
        checkMode(f, "48k", rate = 48000)
        checkMode(f, "noise")
    }

    @Test fun robot() = exercise(Format.R36)
    @Test fun martin() = exercise(Format.M1)
    @Test fun scottie() = exercise(Format.S1)
    @Test fun pd() = exercise(Format.PD120)

    @Test fun remainingModes() {
        for (format in Format.values()) {
            if (format !in listOf(Format.R36, Format.M1, Format.S1, Format.PD120)) {
                checkMode(format, "clean")
            }
        }
    }

    @Test fun otherSampleRates() {
        for (rate in listOf(8000, 11025, 44100)) checkMode(Format.R36, "${rate}Hz", rate)
    }

    @Test fun silenceAndWhiteNoise() {
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        decoder.feed(ShortArray(12000 * 12))
        val random = Random(13)
        decoder.feed(ShortArray(12000 * 45) { (random.nextGaussian() * 6000).toInt().toShort() })
        decoder.flush()
        assertTrue(r.starts.isEmpty())
        assertEquals(0.0, decoder.measuredLineSeconds, 0.0)
    }

    @Test fun backToBack() {
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        val formats = listOf(Format.R36, Format.M1, Format.S1, Format.PD120, Format.PD120)
        for (f in formats) decoder.feed(SstvEncoder(f).encode())
        decoder.flush()
        assertEquals(formats.map { it.info to true }, r.starts)
        assertEquals(formats.map { it.h to true }, r.ends)
    }

    @Test fun truncatedAndReset() {
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        val f = Format.R36
        val pcm = SstvEncoder(f).encode(leadingMs = 200.0)
        decoder.feed(pcm, pcm.size / 2)
        decoder.flush()
        decoder.flush()
        assertEquals(1, r.ends.size)
        assertFalse(r.ends.single().second)
        assertTrue(r.image.ended)
        assertTrue(r.image.progress in 0.45..0.55)
        assertTrue(r.image.pixels.drop(r.image.linesReceived * f.w).all { it == -0x1000000 })
        decoder.reset()
        assertEquals(0.0, decoder.measuredLineSeconds, 0.0)
        decoder.feed(pcm)
        decoder.flush()
        assertEquals(f.h to true, r.ends.last())
    }

    @Test fun lostSync() {
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        val pcm = SstvEncoder(Format.M1).encode()
        decoder.feed(pcm, pcm.size / 3)
        decoder.feed(ShortArray(24000))
        assertEquals(1, r.ends.size)
        assertFalse(r.ends.single().second)
        assertNull(decoder.currentMode)
    }

    @Test fun newHeaderInterruptsImage() {
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        val pcm = SstvEncoder(Format.SDX).encode()
        decoder.feed(pcm, pcm.size / 2)
        decoder.feed(SstvEncoder(Format.R36).encode(trailingMs = 100.0))
        assertEquals(listOf(Format.SDX.info to true, Format.R36.info to true), r.starts)
        assertEquals(listOf(false, true), r.ends.map { it.second })
    }

    @Test fun syncAcquisitionAfterSilence() {
        for (f in listOf(Format.R36, Format.M1, Format.S1, Format.PD120)) {
            val r = Receiver()
            val decoder = SstvDecoder(12000, r)
            decoder.feed(SstvEncoder(f).encode(leadingMs = 500.0, vis = false))
            decoder.flush()
            assertEquals(f.title, listOf(f.info to false), r.starts)
            assertEquals(f.title, listOf(f.h to true), r.ends)
        }
    }

    @Test fun badParityFallsBackToTiming() {
        val f = Format.R36
        val pcm = SstvEncoder(f).encode()
        // R36 has parity bit 1. Replace it with a 1300 Hz zero.
        val parity = 850 * 12
        for (i in 0 until 30 * 12) {
            pcm[parity + i] = (20000 * sin(2 * PI * 1300 * i / 12000)).toInt().toShort()
        }
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        decoder.feed(pcm)
        decoder.flush()
        assertEquals(listOf(f.info to false), r.starts)
        assertEquals(listOf(f.h to true), r.ends)
    }

    @Test fun missedPulse() {
        val f = Format.R36
        val pcm = SstvEncoder(f).encode()
        val start = (910 + 100 * 150) * 12
        pcm.fill(0, start, start + 9 * 12)
        val r = Receiver()
        val decoder = SstvDecoder(12000, r)
        decoder.feed(pcm)
        decoder.flush()
        assertEquals(listOf(f.h to true), r.ends)
    }
}
