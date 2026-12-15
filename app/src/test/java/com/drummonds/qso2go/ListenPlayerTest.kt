// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListenPlayerTest {
    @Test fun capsLatencyChangesRateAndRestartsAfterStop() {
        val writes = LinkedBlockingQueue<Triple<Int, Int, Int>>()
        val listener = ShadowAudioTrack.OnAudioDataWrittenListener { _, data, format ->
            val first = ByteBuffer.wrap(data).order(ByteOrder.nativeOrder()).short
            writes.add(Triple(format.sampleRate, data.size / 2, first.toInt()))
        }
        val player = ListenPlayer()
        val input = ShortArray(10000) { it.toShort() }
        ShadowAudioTrack.addAudioDataListener(listener)
        try {
            player.write(input, input.size, 12000)
            assertEquals(Triple(12000, 7200, 2800), writes.poll(3, TimeUnit.SECONDS))
            player.write(input, input.size, 48000)
            assertEquals(Triple(48000, 10000, 0), writes.poll(3, TimeUnit.SECONDS))
            player.stop()
            player.write(input, 50, 48000)
            assertEquals(Triple(48000, 50, 0), writes.poll(3, TimeUnit.SECONDS))
        } finally {
            player.release()
            ShadowAudioTrack.removeAudioDataListener(listener)
        }
    }
}
