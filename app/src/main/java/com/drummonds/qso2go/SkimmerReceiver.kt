// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Copies incoming PCM. The worker owns the engine, channel history and update callback. */
class SkimmerReceiver(
    private val context: ReceiveContext,
    private val sampleRate: Int,
    private val settings: SkimSettings,
    private val engineFactory: (Int, SkimSettings) -> SkimEngine,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onUpdate: (SkimSnapshot, List<HeardDecode>) -> Unit,
) : AutoCloseable {
    private data class Chunk(val pcm: ShortArray, val time: Long)
    private class Stream(context: ReceiveContext) {
        val assembler = TextLineAssembler(context)
        var text = ""
    }

    private val queue = ArrayDeque<Chunk>()
    private var queuedSamples = 0
    private var closed = false
    @Volatile var droppedChunks = 0L
        private set
    @Volatile var snapshot = SkimSnapshot()
        private set

    private var engine: SkimEngine? = null
    private val streams = mutableMapOf<Int, Stream>()
    private val executor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "Skimmer decoder").apply { isDaemon = true }
    }
    private val work = executor.scheduleWithFixedDelay(::drain, 0, 50, TimeUnit.MILLISECONDS)

    fun feed(pcm: ShortArray, n: Int = pcm.size) {
        require(n in 0..pcm.size)
        synchronized(queue) {
            if (closed || n == 0) return
            val limit = 2 * sampleRate
            if (n > limit) {
                droppedChunks++
                return
            }
            while (queuedSamples + n > limit) {
                queuedSamples -= queue.removeFirst().pcm.size
                droppedChunks++
            }
            queue.addLast(Chunk(pcm.copyOf(n), clock()))
            queuedSamples += n
        }
    }

    override fun close() {
        synchronized(queue) {
            if (closed) return
            closed = true
            queue.clear()
            queuedSamples = 0
            work.cancel(false)
            executor.execute { engine?.close() }
            executor.shutdown()
        }
    }

    private fun drain() {
        val lines = mutableListOf<HeardDecode>()
        var next = snapshot
        var processed = 0
        while (processed < (sampleRate / 4).coerceAtLeast(1)) {
            val chunk = synchronized(queue) {
                if (closed) return
                queue.removeFirstOrNull()?.also { queuedSamples -= it.pcm.size }
            }
            if (chunk == null) {
                val now = clock()
                streams.values.forEach { it.assembler.flushIfQuiet(now, lines) }
                break
            }
            val decoder = engine ?: engineFactory(sampleRate, settings).also { engine = it }
            val channels = decoder.process(chunk.pcm, chunk.pcm.size)
            for (id in streams.keys - channels.map { it.id }.toSet()) {
                streams.remove(id)?.assembler?.flush(lines)
            }
            val rows = channels.sortedWith(compareBy<SkimChannel> { it.pitchHz }.thenBy { it.id }).map { channel ->
                val stream = streams.getOrPut(channel.id) { Stream(context) }
                val text = decoder.drain(channel.id)
                stream.assembler.append(text, chunk.time, lines)
                if (text.isNotEmpty()) {
                    val printable = text.replace('\n', ' ').filterNot { it.isISOControl() }
                    stream.text = (stream.text + printable).takeLast(200)
                }
                SkimRow(channel, stream.text)
            }
            next = SkimSnapshot(rows)
            processed += chunk.pcm.size
        }
        synchronized(queue) {
            if (!closed && (snapshot != next || lines.isNotEmpty())) {
                snapshot = next
                onUpdate(next, lines)
            }
        }
    }
}
