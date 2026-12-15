// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import org.junit.Assert.*
import org.junit.Test

class SstvReceiverTest {
    private val live = mutableListOf<SstvLiveImage>()
    private val finished = mutableListOf<SstvFinishedImage>()

    private fun receive(pcm: ShortArray) {
        var time = 1000L
        SstvReceiver(12000, { time.also { time += 25 } }, { live.add(it) }, { finished.add(it) }).use { rx ->
            val buffer = ShortArray(997)
            for (start in pcm.indices step buffer.size) {
                val n = minOf(buffer.size, pcm.size - start)
                pcm.copyInto(buffer, 0, start, start + n)
                rx.feed(buffer, n)
                buffer.fill(0)
                if (start / buffer.size % 16 == 15) rx.awaitIdle()
            }
            rx.awaitIdle()
        }
    }

    @Test fun robot36() {
        receive(SstvEncoder(Format.R36).encode(trailingMs = 500.0))
        assertEquals(1, live.first().linesReceived)
        assertEquals(0, live.first().percent)
        assertEquals(-0x1000000, live.first().pixels.last())
        assertTrue(live.zipWithNext().all { (a, b) -> a.percent < b.percent })
        assertEquals(100, live.last().percent)
        val result = finished.single()
        assertTrue(result.complete && result.viaVis)
        assertEquals("Robot 36", result.modeName)
        assertEquals(8, result.visCode)
        assertEquals(320, result.width)
        assertEquals(240, result.height)
        assertEquals(1000L, result.startedAtMs)
        assertEquals(320 * 240, result.pixels.size)
        assertArrayEquals(live.last().pixels, result.pixels)
    }

    @Test fun resetFinishesPartialOnceAndClearsHistory() {
        val audio = SstvEncoder(Format.R36).encode()
        SstvReceiver(12000, { 1L }, { live.add(it) }, { finished.add(it) }).use { rx ->
            for (offset in 0 until 120000 step 12000) {
                rx.feed(audio.copyOfRange(offset, offset + 12000))
                rx.awaitIdle()
            }
            rx.reset()
            rx.awaitIdle()
            rx.feed(ShortArray(12000))
            rx.awaitIdle()
            val result = finished.single()
            assertFalse(result.complete)
            assertTrue(result.linesReceived in 24..100)
            assertEquals(listOf(1, result.linesReceived), live.map { it.linesReceived })
            assertArrayEquals(result.pixels, live.last().pixels)
        }
    }

    @Test fun silence() {
        receive(ShortArray(120000))
        assertTrue(live.isEmpty() && finished.isEmpty())
    }
}
