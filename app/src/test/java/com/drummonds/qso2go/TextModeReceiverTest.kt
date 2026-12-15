// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextModeReceiverTest {
    private class FakeEngine(private val decode: (Short) -> String) : TextDecoderEngine {
        override fun process(pcm: ShortArray, n: Int): String = decode(pcm[0])
        override var carrierHz = 700.0
            private set
        val retunes = mutableListOf<Double>()
        override val wpm = 22.0
        override val snrDb = 12.0
        override val dcd = true
        override fun setCarrier(hz: Double) {
            carrierHz = hz
            retunes.add(hz)
        }
        override fun setAfc(on: Boolean) = Unit
        override fun setSquelch(on: Boolean) = Unit
        override fun close() = Unit
    }

    private class Fixture(
        sampleRate: Int = 8_000,
        autoCenter: Boolean = false,
        trackerFactory: ((Int) -> CarrierTracker)? = null,
        decode: (Short) -> String,
    ) {
        val clock = AtomicLong()
        val updates = LinkedBlockingQueue<TextReceiveSnapshot>()
        val lines = LinkedBlockingQueue<HeardDecode>()
        val engine = FakeEngine(decode)
        val receiver = TextModeReceiver(ReceiveContext("20m", "CW", "14.030", ""), sampleRate,
            TextDecoderSettings(700.0, autoCenter = autoCenter), engineFactory = { engine },
            autoCenterFactory = trackerFactory, clock = clock::get,
        ) { snapshot, finished ->
            lines.addAll(finished)
            updates.add(snapshot)
        }

        fun line(): HeardDecode = checkNotNull(lines.poll(3, TimeUnit.SECONDS))
        fun update(): TextReceiveSnapshot = checkNotNull(updates.poll(3, TimeUnit.SECONDS))
    }

    private class FakeTracker : CarrierTracker {
        override var centerHz = 0.0
            private set
        var feeds = 0

        override fun reset(centerHz: Double) {
            this.centerHz = centerHz
        }

        override fun feed(pcm: ShortArray, n: Int): Double? {
            if (++feeds != 1) return null
            centerHz = 1032.0
            return centerHz
        }
    }

    @Test fun autoCenterTunesEngineAndPublishesSnapshot() {
        val tracker = FakeTracker()
        val fixture = Fixture(autoCenter = true, trackerFactory = { tracker }) { "x" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals(1032.0, fixture.update().carrierHz, 0.0)
            assertEquals(1032.0, it.snapshot.carrierHz, 0.0)
            it.configure(TextDecoderSettings(1032.0, autoCenter = true))
            it.feed(shortArrayOf(2))
            assertEquals("xx", fixture.update().partial)
            assertEquals(listOf(1032.0), fixture.engine.retunes)
            assertEquals(2, tracker.feeds)
        }
    }

    @Test fun disabledAutoCenterDoesNotFeedTracker() {
        val tracker = FakeTracker()
        val fixture = Fixture(trackerFactory = { tracker }) { "x" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals(700.0, fixture.update().carrierHz, 0.0)
            assertEquals(0, tracker.feeds)
            assertTrue(fixture.engine.retunes.isEmpty())
        }
    }

    @Test fun newlineSplitsLinesAndKeepsThePartial() {
        val fixture = Fixture { "CQ CQ DE K4MBD K4MBD K\n\n  hello\nnext" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            val row = fixture.line()
            assertEquals(HeardDecode("00:00:00", "CQ CQ DE K4MBD K4MBD K", "K4MBD", null, null,
                "20m", "CW", "14.030", utcDate = "19700101"), row)
            assertEquals("hello", fixture.line().text)
            val live = fixture.update()
            assertEquals(TextReceiveSnapshot(700.0, "next", 22.0, 12.0, true), live)
            assertNull(fixture.lines.poll())
        }
    }

    @Test fun wrapsAtTheLastSpaceAndPreservesFollowingText() {
        val first = "abc ".repeat(15).trimEnd()
        val fixture = Fixture { "$first tailword\n" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals(first, fixture.line().text)
            assertEquals("tailword", fixture.line().text)
        }
    }

    @Test fun wrapsAnUnbrokenWordAt64Characters() {
        val word = "a".repeat(64)
        val fixture = Fixture { "${word}b\n" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals(word, fixture.line().text)
            assertEquals("b", fixture.line().text)
        }
    }

    @Test fun flushesAfterThreeSecondsWithoutNewCharacters() {
        val fixture = Fixture { if (it == 1.toShort()) "hello" else "\r\t\u0000" }
        fixture.receiver.use {
            fixture.clock.set(5_000)
            it.feed(shortArrayOf(1))
            assertEquals("hello", fixture.update().partial)
            fixture.clock.set(7_999)
            it.feed(shortArrayOf(2))
            assertNull(fixture.lines.poll())
            fixture.clock.set(8_000)
            val row = fixture.line()
            assertEquals("hello", row.text)
            assertEquals("00:00:05", row.utc)
            assertEquals("", fixture.update().partial)
        }
    }

    @Test fun stripsControlsAndUsesTheFirstCallEvenWithoutCq() {
        val fixture = Fixture { "Em73\t k4mbd\u007f N0CALL\r\n" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            val row = fixture.line()
            assertEquals("Em73 k4mbd N0CALL", row.text)
            assertEquals("K4MBD", row.callsign)
            assertNull(row.grid)
            assertNull(row.report)
        }
    }

    @Test fun queueOverflowDropsOldestChunksAndCountsThem() {
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val fixture = Fixture(sampleRate = 8_000) {
            if (it == 1.toShort()) {
                started.countDown()
                check(resume.await(3, TimeUnit.SECONDS))
            }
            "$it\n"
        }
        fixture.receiver.use {
            try {
                it.feed(ShortArray(8_000) { 1 })
                assertTrue(started.await(3, TimeUnit.SECONDS))
                it.feed(ShortArray(8_000) { 2 })
                it.feed(ShortArray(8_000) { 3 })
                it.feed(ShortArray(8_000) { 4 })
                assertEquals(1L, it.droppedChunks)
            } finally {
                resume.countDown()
            }
            assertEquals(listOf("1", "3", "4"), List(3) { fixture.line().text })
        }
    }

    @Test fun resetClearsPartialBeforeTheNextChunk() {
        val fixture = Fixture { if (it == 1.toShort()) "before" else "after\n" }
        fixture.receiver.use {
            it.feed(shortArrayOf(1))
            assertEquals("before", fixture.update().partial)
            it.reset()
            assertEquals("", it.snapshot.partial)
            it.feed(shortArrayOf(2))
            assertEquals("after", fixture.line().text)
            assertNull(fixture.lines.poll())
        }
    }
}
