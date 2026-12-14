// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Ft8SlotCollectorTest {
    private class Stream(private val startMs: Long, val collector: Ft8SlotCollector = Ft8SlotCollector()) {
        var samples = 0
        val captures = mutableListOf<Ft8SlotCollector.Capture>()

        fun packet(size: Int = 512, receiptMs: Long? = null) {
            val pcm = ShortArray(size) { (samples + it + 1).toShort() }
            samples += size
            captures += collector.push(pcm, receiptMs ?: (startMs + samples / 12))
        }

        fun through(sample: Int) {
            while (samples < sample) packet()
        }
    }

    @Test fun placesBoundaryFromPacketEndAndEmitsExactlyOneWindow() {
        val stream = Stream(13_000)
        // First receipt after 15:000 is at 15:005. Its packet ends at sample 24,064.
        stream.through(227_840)
        assertTrue(stream.captures.isEmpty())
        stream.packet()
        val capture = stream.captures.single()
        assertEquals(15_000L, capture.utcStartMs)
        assertEquals(216_000, capture.pcm.size)
        assertEquals(12_005.toShort(), capture.pcm.first())
        assertEquals(228_004.toShort(), capture.pcm.last())
    }

    @Test fun consecutiveWindowsOverlap() {
        val stream = Stream(13_000)
        stream.through(409_000)
        val (first, second) = stream.captures
        assertEquals(listOf(15_000L, 30_000L), stream.captures.map { it.utcStartMs })
        // The first boundary is rounded 4 samples later than the second.
        val offset = 180_000 - 4
        assertArrayEquals(first.pcm.copyOfRange(offset, first.pcm.size),
            second.pcm.copyOfRange(0, first.pcm.size - offset))
    }

    @Test fun ft4CapturesHalfSecondBoundariesWithOneSecondLeadAndTail() {
        val stream = Stream(5_500, Ft8SlotCollector(periodMs = 7_500, windowSamples = 114_000))
        repeat(419) { stream.packet(size = 300) }
        assertTrue(stream.captures.isEmpty())
        stream.packet(size = 300)
        val capture = stream.captures.single()
        assertEquals(7_500L, capture.utcStartMs)
        assertEquals(114_000, capture.pcm.size)
        assertEquals(12_001.toShort(), capture.pcm.first())
        assertEquals(126_000.toShort(), capture.pcm.last())
    }

    @Test fun ft4ConsecutiveWindowsOverlapByTwoSeconds() {
        val stream = Stream(5_500, Ft8SlotCollector(periodMs = 7_500, windowSamples = 114_000))
        repeat(720) { stream.packet(size = 300) }
        val (first, second) = stream.captures
        assertEquals(listOf(7_500L, 15_000L), stream.captures.map { it.utcStartMs })
        assertArrayEquals(first.pcm.copyOfRange(90_000, 114_000), second.pcm.copyOfRange(0, 24_000))
    }

    @Test fun packetStraddlingBoundaryContributesSamplesOnBothSides() {
        val stream = Stream(13_000)
        stream.packet(23_808)
        stream.packet(receiptMs = 15_026) // 23,808..24,319, boundary estimated at 24,008.
        stream.through(229_000)
        val pcm = stream.captures.single().pcm
        assertEquals(24_008.toShort(), pcm[11_999])
        assertEquals(24_009.toShort(), pcm[12_000])
    }

    @Test fun resetClearsPendingWindowsAndOldHistory() {
        val stream = Stream(13_000)
        stream.through(26_000)
        stream.collector.reset()
        val captures = mutableListOf<Ft8SlotCollector.Capture>()
        repeat(400) { packet ->
            val receivedAtMs = 29_990L + (packet + 1) * 50
            captures += stream.collector.push(ShortArray(600) { 9 }, receivedAtMs)
        }
        val capture = captures.single()
        assertEquals(30_000L, capture.utcStartMs)
        assertEquals(0.toShort(), capture.pcm[11_879])
        assertEquals(9.toShort(), capture.pcm[11_880])
        assertEquals(9.toShort(), capture.pcm.last())
    }

    @Test fun missingTheAcquisitionPeriodSkipsOnlyThatSlot() {
        val stream = Stream(13_000)
        stream.through(203_000)
        while (stream.samples < 210_000) stream.packet(receiptMs = 30_500L)
        stream.through(590_000)
        assertEquals(listOf(15_000L, 45_000L), stream.captures.map { it.utcStartMs })
    }
}
