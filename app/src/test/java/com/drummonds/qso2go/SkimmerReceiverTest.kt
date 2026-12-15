// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkimmerReceiverTest {
    private val low = SkimChannel(7, SkimMode.CW, 612.5, 18.0, 14.0, SkimChannelState.Active, 0.0, 2.0)
    private val high = low.copy(id = 2, pitchHz = 950.0)
    private val clock = AtomicLong()
    private val updates = LinkedBlockingQueue<SkimSnapshot>()
    private val lines = LinkedBlockingQueue<HeardDecode>()

    private class Fake : SkimEngine {
        var channels = emptyList<SkimChannel>()
        val text = mutableMapOf<Int, String>()
        val closed = CountDownLatch(1)
        var beforeProcess: (Short) -> Unit = {}
        override fun process(pcm: ShortArray, n: Int): List<SkimChannel> {
            beforeProcess(pcm.first())
            return channels
        }
        override fun drain(id: Int) = text.remove(id).orEmpty()
        override fun setMaxChannels(n: Int) = Unit
        override fun setSilenceTimeout(seconds: Int) = Unit
        override fun close() = closed.countDown()
    }

    private val engine = Fake()
    private fun receiver() = SkimmerReceiver(
        ReceiveContext("20m", "CW", "14.030", ""), 100, SkimSettings(),
        engineFactory = { _, _ -> engine }, clock = clock::get,
    ) { snapshot, finished ->
        lines.addAll(finished)
        updates.add(snapshot)
    }

    private fun update() = checkNotNull(updates.poll(3, TimeUnit.SECONDS))

    @Test fun rowsKeepTheirTextAcrossReorderingAndIdleUntilFreed() {
        receiver().use {
            engine.channels = listOf(high, low)
            engine.text[7] = "CQ "
            engine.text[2] = "DE"
            it.feed(shortArrayOf(1))
            assertEquals(listOf(SkimRow(low, "CQ "), SkimRow(high, "DE")), update().rows)

            val idle = low.copy(state = SkimChannelState.Idle)
            engine.channels = listOf(idle, high)
            engine.text[7] = "K4MBD"
            it.feed(shortArrayOf(2))
            assertEquals(listOf(SkimRow(idle, "CQ K4MBD"), SkimRow(high, "DE")), update().rows)
            assertTrue(lines.isEmpty())

            engine.channels = listOf(high)
            it.feed(shortArrayOf(3))
            assertEquals(listOf(SkimRow(high, "DE")), update().rows)
            assertEquals(HeardDecode("00:00:00", "CQ K4MBD", "K4MBD", null, null,
                "20m", "CW", "14.030", utcDate = "19700101"), lines.poll())

            clock.set(3_000)
            assertEquals("DE", lines.poll(3, TimeUnit.SECONDS)?.text)
        }
        assertTrue(engine.closed.await(3, TimeUnit.SECONDS))
    }

    @Test fun transcriptKeepsNewestTwoHundredCharactersAcrossLines() {
        receiver().use {
            engine.channels = listOf(low)
            engine.text[7] = "A".repeat(200)
            it.feed(shortArrayOf(1))
            assertEquals(200, update().rows.single().text.length)
            engine.text[7] = "\nEND"
            it.feed(shortArrayOf(1))
            assertEquals("A".repeat(196) + " END", update().rows.single().text)
            assertEquals(listOf(64, 64, 64, 8), lines.map { line -> line.text.length })
        }
    }

    @Test fun slowWorkerDropsOldestBeyondTwoSecondsAndCopiesInput() {
        val seen = LinkedBlockingQueue<Int>()
        val release = CountDownLatch(1)
        engine.beforeProcess = { sample ->
            seen.add(sample.toInt())
            release.await(3, TimeUnit.SECONDS)
        }
        val receiver = receiver()
        receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals(1, seen.poll(3, TimeUnit.SECONDS))
            val buffer = ShortArray(101)
            for (i in 2..4) {
                buffer[0] = i.toShort()
                it.feed(buffer, 100)
            }
            buffer[0] = 0
            assertEquals(1L, it.droppedChunks)
            release.countDown()
            assertEquals(3, seen.poll(3, TimeUnit.SECONDS))
            assertEquals(4, seen.poll(3, TimeUnit.SECONDS))
        }
        receiver.close()
        receiver.feed(shortArrayOf(5))
        assertTrue(engine.closed.await(3, TimeUnit.SECONDS))
        assertTrue(seen.isEmpty())
    }

    @Test fun markersIncludeOnlyActivePitchesAndHighlightTheSelection() {
        val idle = high.copy(id = 3, pitchHz = 800.0, state = SkimChannelState.Idle)
        val snapshot = SkimSnapshot(listOf(low, idle, high).map { SkimRow(it, "") })
        assertEquals(listOf(WaterfallMarker(613, "", true), WaterfallMarker(950, "", false)),
            snapshot.activeMarkers(ChannelTarget(SkimMode.CW, 612.5)))
    }

    @Test fun selectingRowLocksManualAtExactAudioOffset() {
        val selected = SkimRow(low, "CQ").selectForManual()
        assertFalse(selected.cwAuto)
        assertEquals(ChannelTarget(SkimMode.CW, 612.5), selected.target)
    }
}
