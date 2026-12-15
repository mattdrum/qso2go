// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

interface ListenSink {
    fun write(pcm: ShortArray, n: Int, sampleRate: Int)
    fun stop()
    fun release()
}

/** The writer owns the track. Producers never wait for the device to consume audio. */
class ListenPlayer : ListenSink {
    private val lock = Object()
    private val queue = ArrayDeque<ByteBuffer>()
    private var queuedBytes = 0
    private var rate = 0
    private var writer: Thread? = null
    private var released = false

    override fun write(pcm: ShortArray, n: Int, sampleRate: Int) {
        synchronized(lock) {
            if (released || n <= 0 || sampleRate <= 0) return
            if (rate != sampleRate) {
                stop()
                rate = sampleRate
            }
            val limit = (sampleRate * 0.6).toInt().coerceAtLeast(1)
            val count = minOf(n, limit)
            val block = ByteBuffer.allocate(count * 2).order(ByteOrder.nativeOrder())
            block.asShortBuffer().put(pcm, n - count, count)
            while (queuedBytes + block.remaining() > limit * 2) queuedBytes -= queue.removeFirst().remaining()
            queue.addLast(block)
            queuedBytes += block.remaining()
            if (writer == null) writer = thread(name = "ListenPlayer") { play(sampleRate) }
            lock.notifyAll()
        }
    }

    override fun stop() {
        synchronized(lock) {
            queue.clear()
            queuedBytes = 0
            writer = null
            lock.notifyAll()
        }
    }

    override fun release() {
        synchronized(lock) {
            released = true
            stop()
        }
    }

    private fun play(sampleRate: Int) {
        var track: AudioTrack? = null
        try {
            while (true) {
                val block = synchronized(lock) {
                    while (writer === Thread.currentThread() && queue.isEmpty()) lock.wait()
                    if (writer !== Thread.currentThread()) return
                    queue.removeFirst().also { queuedBytes -= it.remaining() }
                }
                try {
                    val output = track ?: openTrack(sampleRate).also {
                        track = it
                        it.play()
                    }
                    while (block.hasRemaining()) {
                        synchronized(lock) { if (writer !== Thread.currentThread()) return }
                        val written = output.write(block, block.remaining(), AudioTrack.WRITE_NON_BLOCKING)
                        check(written >= 0)
                        if (written == 0) Thread.sleep(5)
                    }
                } catch (_: RuntimeException) {
                    // A route change can invalidate a track. Retry with the next packet.
                    track?.release()
                    track = null
                }
            }
        } finally {
            track?.let {
                try {
                    it.pause()
                    it.flush()
                } catch (_: IllegalStateException) {
                    // The audio device has already gone away.
                } finally {
                    it.release()
                }
            }
        }
    }

    private fun openTrack(rate: Int): AudioTrack {
        val mono = AudioFormat.CHANNEL_OUT_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioTrack.getMinBufferSize(rate, mono, pcm)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setChannelMask(mono).setEncoding(pcm).setSampleRate(rate).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, rate / 10 * 2))
            .build()
    }
}
