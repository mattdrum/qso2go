// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PskAutoCenterTest {
    private val tracker = PskAutoCenter(12_000).apply { reset(1000.0) }

    private fun signal(
        hz: Double,
        receiver: PskAutoCenter = tracker,
        rate: Int = 12_000,
        seconds: Int = 3,
        idle: Boolean = false,
        drift: Double = 0.0,
        amplitude: Double = 0.3,
        onChunk: (Double?) -> Unit = {},
    ) {
        val random = Random(31)
        val symbol = (rate / 31.25).roundToInt()
        var sign = 1.0
        var reversal = false
        var phase = 0.0
        val pcm = ShortArray(1024)
        for (start in 0 until seconds * rate step pcm.size) {
            val n = minOf(pcm.size, seconds * rate - start)
            for (i in 0 until n) {
                val sample = start + i
                val offset = sample % symbol
                if (offset == 0) {
                    if (reversal) sign = -sign
                    reversal = idle || !random.nextBoolean()
                }
                val envelope = if (reversal) sign * cos(PI * offset / symbol) else sign
                val value = amplitude * envelope * cos(phase) + 0.1 * random.nextGaussian()
                pcm[i] = (value * 32767).roundToInt().coerceIn(-32768, 32767).toShort()
                phase += 2 * PI * (hz + drift * sample / rate) / rate
            }
            onChunk(receiver.feed(pcm, n))
        }
    }

    @Test fun idleSnapsWithinThreeSeconds() {
        var published: Double? = null
        signal(1035.0, idle = true) { if (it != null) published = it }
        assertEquals(1035.0, checkNotNull(published), 2.0)
        assertTrue(tracker.locked)
    }

    @Test fun randomDataBelowTarget() {
        var snap: Double? = null
        signal(968.0, seconds = 30) { if (snap == null) snap = it }
        assertEquals(968.0, checkNotNull(snap), 2.0)
        assertEquals(968.0, tracker.centerHz, 2.0)
        assertTrue(tracker.locked)
    }

    @Test fun outsideSearchWindow() {
        signal(1080.0, idle = true) { assertNull(it) }
        assertEquals(1000.0, tracker.centerHz, 0.0)
        assertFalse(tracker.locked)
    }

    @Test fun noiseAloneDoesNotLock() {
        signal(1000.0, amplitude = 0.0) { assertNull(it) }
        assertFalse(tracker.locked)
    }

    private fun checkDrift(drift: Double) {
        var acquired = false
        signal(1020.0, seconds = 30, drift = drift) {
            if (acquired) assertTrue(tracker.locked)
            acquired = tracker.locked
        }
        assertTrue(acquired)
        assertEquals(1020.0 + drift * 30, tracker.centerHz, 2.0)
    }

    @Test fun tracksUp() = checkDrift(0.4)
    @Test fun tracksDown() = checkDrift(-0.4)

    @Test fun microphoneRate() {
        val mic = PskAutoCenter(48_000).apply { reset(1000.0) }
        signal(1010.0, receiver = mic, rate = 48_000, idle = true)
        assertEquals(1010.0, mic.centerHz, 2.0)
        assertTrue(mic.locked)
    }

    @Test fun silenceUnlocksAndPreservesPublishedCenter() {
        signal(1035.0, idle = true)
        assertTrue(tracker.locked)
        val silence = ShortArray(1024)
        // Flush overlapping signal frames, then allow eight full silent hops.
        repeat(4) { tracker.feed(silence, silence.size) }
        val last = tracker.centerHz
        repeat(14) { assertNull(tracker.feed(silence, silence.size)) }
        assertTrue(tracker.locked)
        repeat(2) { assertNull(tracker.feed(silence, silence.size)) }
        assertFalse(tracker.locked)
        assertEquals(last, tracker.centerHz, 0.0)
    }

    @Test fun resetRetargets() {
        signal(1035.0, idle = true)
        assertTrue(tracker.locked)
        tracker.reset(1200.0)
        assertFalse(tracker.locked)
        assertEquals(1200.0, tracker.centerHz, 0.0)
        signal(1220.0, idle = true)
        assertEquals(1220.0, tracker.centerHz, 2.0)
        assertTrue(tracker.locked)
    }
}
