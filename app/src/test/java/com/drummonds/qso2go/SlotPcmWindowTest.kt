// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotPcmWindowTest {
    @Test fun emitsOverlappingDoublePeriodWindowsWithoutDroppingPackets() {
        val period = 4_000L
        val window = SlotPcmWindow(period)
        val stream = ShortArray(4 * 4_000 * 12) { (it % 20_000).toShort() }
        val frames = mutableListOf<CapturedPcmSlot>()
        for (start in stream.indices step 240) {
            val end = minOf(start + 240, stream.size)
            frames += window.push(stream.copyOfRange(start, end))
        }
        assertEquals(3, frames.size)
        for (index in frames.indices) {
            assertArrayEquals(stream.copyOfRange(index * 4_000 * 12, (index + 2) * 4_000 * 12), frames[index].pcm)
            assertEquals(index.toLong(), frames[index].slotId)
        }
    }

    @Test fun eachJs8FixtureSurvivesIrregularPacketsAndUnknownDelay() {
        val root = java.io.File(System.getProperty("user.dir"))
        val fixtures = listOf(root.resolve("fixtures"), root.resolve("../fixtures")).first { it.exists() }
        for ((speed, period) in listOf("normal" to 15_000L, "fast" to 10_000L,
            "turbo" to 6_000L, "slow" to 30_000L, "ultra" to 4_000L)) {
            val data = fixtures.resolve("js8-$speed-cq-kn4crd.wav").readBytes()
            val original = ShortArray((data.size - 44) / 2)
            java.nio.ByteBuffer.wrap(data, 44, data.size - 44)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(original)
            val stride = (period * 12).toInt()
            val delaySamples = stride / 2 + 17
            val stream = ShortArray(delaySamples + original.size + stride * 2)
            original.copyInto(stream, delaySamples)
            val window = SlotPcmWindow(period)
            val frames = mutableListOf<CapturedPcmSlot>()
            var index = 0
            var packet = 0
            while (index < stream.size) {
                val end = minOf(stream.size, index + intArrayOf(96, 240, 480)[packet % 3])
                frames += window.push(stream.copyOfRange(index, end))
                index = end
                packet++
            }
            assertEquals(speed, true, frames.any { captured ->
                val offset = captured.pcm.indexOfFirst { it != 0.toShort() } - original.indexOfFirst { it != 0.toShort() }
                offset >= 0 && offset + original.size <= captured.pcm.size &&
                    captured.pcm.copyOfRange(offset, offset + original.size).contentEquals(original)
            })
        }
    }

    @Test fun resetDoesNotMixAudioFromPreviousDial() {
        val window = SlotPcmWindow(4_000)
        window.push(ShortArray(6_000) { 7 })
        window.reset()
        val slots = mutableListOf<CapturedPcmSlot>()
        for (i in 0 until 400) slots += window.push(ShortArray(240) { 9 })
        assertEquals(true, slots.isNotEmpty())
        assertEquals(true, slots.all { entry -> entry.pcm.all { it == 9.toShort() } })
    }
}
