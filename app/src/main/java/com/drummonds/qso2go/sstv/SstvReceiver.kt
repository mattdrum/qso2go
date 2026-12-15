// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class SstvLiveImage(
    val modeName: String, val visCode: Int?, val viaVis: Boolean,
    val width: Int, val height: Int, val startedAtMs: Long,
    val linesReceived: Int, val pixels: IntArray,
) {
    val percent: Int get() = linesReceived * 100 / height
}

data class SstvFinishedImage(
    val modeName: String, val visCode: Int?, val viaVis: Boolean,
    val width: Int, val height: Int, val startedAtMs: Long,
    val linesReceived: Int, val complete: Boolean, val pixels: IntArray,
)

/** Only the worker touches the decoder and builder. Callbacks run on that worker. */
class SstvReceiver(
    sampleRate: Int,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onLive: (SstvLiveImage) -> Unit,
    private val onFinished: (SstvFinishedImage) -> Unit,
) : AutoCloseable {
    private val image = SstvImageBuilder()
    private var started = 0L
    private var lastUpdate = 0L
    private var publishedLines = 0

    private fun publish(mode: SstvModeInfo, now: Long) {
        publishedLines = image.linesReceived
        lastUpdate = now
        onLive(SstvLiveImage(mode.name, mode.visCode, image.viaVis, mode.width, mode.height,
            started, publishedLines, image.pixels.copyOf()))
    }

    private val decoder = SstvDecoder(sampleRate, object : SstvListener {
        override fun onImageStart(mode: SstvModeInfo, viaVis: Boolean) {
            started = clock()
            image.onImageStart(mode, viaVis)
            publishedLines = 0
        }

        override fun onLine(mode: SstvModeInfo, line: Int, argb: IntArray) {
            image.onLine(mode, line, argb)
            val now = clock()
            if (line == 0 || now - lastUpdate >= 200) publish(mode, now)
        }

        override fun onImageEnd(mode: SstvModeInfo, completedLines: Int, complete: Boolean) {
            image.onImageEnd(mode, completedLines, complete)
            if (completedLines == 0 || publishedLines != completedLines) publish(mode, clock())
            onFinished(SstvFinishedImage(mode.name, mode.visCode, image.viaVis, mode.width,
                mode.height, started, completedLines, complete, image.pixels.copyOf()))
        }
    })

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "SSTV decoder").apply { isDaemon = true }
    }
    private val queue = ArrayDeque<ShortArray>()
    private val limit = sampleRate * 2
    private var queued = 0
    private var draining = false
    private var discontinuity = false

    fun feed(pcm: ShortArray, n: Int = pcm.size) {
        require(n in 0..pcm.size)
        synchronized(queue) {
            if (n == 0 || worker.isShutdown) return
            while (queue.isNotEmpty() && queued + n > limit) {
                queued -= queue.removeFirst().size
                discontinuity = true
            }
            if (n > limit) discontinuity = true
            val copy = pcm.copyOfRange((n - limit).coerceAtLeast(0), n)
            queue.addLast(copy)
            queued += copy.size
            schedule()
        }
    }

    private fun schedule() {
        if (draining) return
        draining = true
        worker.execute {
            while (true) {
                val chunk = synchronized(queue) {
                    if (discontinuity) {
                        discontinuity = false
                        null
                    } else {
                        val next = queue.removeFirstOrNull()
                        if (next == null) {
                            draining = false
                            return@execute
                        }
                        queued -= next.size
                        next
                    }
                }
                if (chunk == null) decoder.reset() else decoder.feed(chunk)
            }
        }
    }

    // Let offline producers pace themselves without sleeping or dropping samples.
    internal fun awaitIdle() {
        worker.submit {}.get(5, TimeUnit.SECONDS)
    }

    fun reset() {
        synchronized(queue) {
            if (worker.isShutdown) return
            queue.clear()
            queued = 0
            discontinuity = true
            schedule()
        }
    }

    override fun close() {
        synchronized(queue) {
            if (worker.isShutdown) return
            reset()
            worker.shutdown()
        }
    }
}
