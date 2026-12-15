// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

interface TextDecoderEngine : AutoCloseable {
    fun process(pcm: ShortArray, n: Int): String
    val carrierHz: Double
    val wpm: Double
    val snrDb: Double
    val dcd: Boolean
    fun setCarrier(hz: Double)
    fun setAfc(on: Boolean)
    fun setSquelch(on: Boolean)
    override fun close()
}

enum class TextDecoderMode(val bandwidthHz: Double, internal val nativeMode: Int) {
    CW(100.0, TextModeBridge.MODE_CW),
    BPSK31(62.0, TextModeBridge.MODE_BPSK31),
    QPSK31(62.0, TextModeBridge.MODE_QPSK31),
    BPSK63(125.0, TextModeBridge.MODE_BPSK63),
}

class NativeTextDecoderEngine(
    private val mode: TextDecoderMode,
    sampleRate: Int,
    carrierHz: Double,
) : TextDecoderEngine {
    private val handle = TextModeBridge.create(mode.nativeMode, sampleRate, carrierHz.coerceAtLeast(1.0))

    init {
        check(handle != 0L) { "Could not create the text decoder" }
        setCarrier(carrierHz)
    }

    override fun process(pcm: ShortArray, n: Int) = TextModeBridge.process(handle, pcm, n)
    override val carrierHz get() = TextModeBridge.carrier(handle)
    override val wpm get() = TextModeBridge.wpm(handle)
    override val snrDb get() = TextModeBridge.snrDb(handle)
    override val dcd get() = TextModeBridge.dcd(handle)

    override fun setCarrier(hz: Double) {
        val half = mode.bandwidthHz / 2
        TextModeBridge.setPassband(handle, (hz - half).coerceAtLeast(1.0), (hz + half).coerceAtMost(WATERFALL_HZ.toDouble()))
        TextModeBridge.setCarrier(handle, hz.coerceAtLeast(1.0))
    }

    override fun setAfc(on: Boolean) = TextModeBridge.setAfc(handle, on)
    override fun setSquelch(on: Boolean) = TextModeBridge.setSquelch(handle, on)
    override fun close() = TextModeBridge.destroy(handle)
}

data class TextDecoderSettings(
    val carrierHz: Double,
    val afc: Boolean = true,
    val squelch: Boolean = true,
    val autoCenter: Boolean = false,
)

data class TextReceiveSnapshot(
    val carrierHz: Double,
    val partial: String = "",
    val wpm: Double = 0.0,
    val snrDb: Double = 0.0,
    val dcd: Boolean = false,
)

/**
 * PCM submission copies the samples. The worker owns the engine and line assembly.
 * The update callback runs on the worker and should return promptly.
 */
class TextModeReceiver(
    private val context: ReceiveContext,
    private val sampleRate: Int,
    initialSettings: TextDecoderSettings,
    private val engineFactory: (Double) -> TextDecoderEngine,
    private val autoCenterFactory: ((sampleRate: Int) -> CarrierTracker)? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onUpdate: (TextReceiveSnapshot, List<HeardDecode>) -> Unit,
) : AutoCloseable {
    private data class Chunk(val pcm: ShortArray, val time: Long)
    private data class Work(
        val generation: Int,
        val settings: TextDecoderSettings,
        val retuneCarrier: Boolean,
        val chunk: Chunk?,
    )

    private val lock = Any()
    private val queue = ArrayDeque<Chunk>()
    private var queuedSamples = 0
    private var settings = initialSettings
    private var retuneCarrier = false
    private var generation = 0
    private var closed = false
    @Volatile var droppedChunks = 0L
        private set
    @Volatile var snapshot = TextReceiveSnapshot(initialSettings.carrierHz)
        private set

    private var engine: TextDecoderEngine? = null
    private var autoCenter: CarrierTracker? = null
    private var appliedSettings: TextDecoderSettings? = null
    private var workerGeneration = 0
    private val partial = StringBuilder()
    private val receivedTimes = mutableListOf<Long>()

    private val executor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "Text mode decoder").apply { isDaemon = true }
    }
    private val work = executor.scheduleWithFixedDelay(::drain, 0, 50, TimeUnit.MILLISECONDS)

    fun feed(pcm: ShortArray, n: Int = pcm.size) {
        require(n in 0..pcm.size)
        if (n == 0) return
        synchronized(lock) {
            if (closed) return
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

    fun configure(value: TextDecoderSettings, retune: Boolean = false) {
        synchronized(lock) {
            settings = value
            retuneCarrier = retuneCarrier || retune
        }
    }

    fun reset() {
        synchronized(lock) {
            generation++
            clearQueue()
            snapshot = TextReceiveSnapshot(settings.carrierHz)
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            clearQueue()
            work.cancel(false)
            executor.execute { releaseEngine() }
            executor.shutdown()
        }
    }

    private fun clearQueue() {
        queue.clear()
        queuedSamples = 0
    }

    private fun releaseEngine() {
        engine?.close()
        engine = null
        autoCenter = null
        appliedSettings = null
    }

    private fun drain() {
        val lines = mutableListOf<HeardDecode>()
        // Bound each drain so a continually full queue still publishes progress.
        var processed = 0
        while (processed < sampleRate / 4) {
            val (currentGeneration, currentSettings, retune, chunk) = synchronized(lock) {
                if (closed) return
                val chunk = queue.removeFirstOrNull()?.also { queuedSamples -= it.pcm.size }
                Work(generation, settings, retuneCarrier, chunk).also { retuneCarrier = false }
            }
            if (currentGeneration != workerGeneration) {
                releaseEngine()
                partial.clear()
                receivedTimes.clear()
                lines.clear()
                workerGeneration = currentGeneration
            }
            val decoder = engine ?: chunk?.let { engineFactory(currentSettings.carrierHz).also { engine = it } }
            if (decoder != null) applySettings(decoder, currentSettings, retune)
            val now = chunk?.time ?: clock()
            if (receivedTimes.lastOrNull()?.let { now - it >= 3_000 } == true) finish(partial.length, lines)
            if (chunk == null) break
            append(checkNotNull(decoder).process(chunk.pcm, chunk.pcm.size), now, lines)
            autoCenter?.feed(chunk.pcm, chunk.pcm.size)?.let { hz ->
                decoder.setCarrier(hz)
                appliedSettings = currentSettings.copy(carrierHz = hz)
                synchronized(lock) {
                    // Keep the next drain in tune without overwriting a pending user retune.
                    if (generation == currentGeneration && !retuneCarrier && settings.autoCenter &&
                        settings.carrierHz == currentSettings.carrierHz
                    ) {
                        settings = settings.copy(carrierHz = hz)
                    }
                }
            }
            processed += chunk.pcm.size
        }

        val decoder = engine
        val next = if (decoder == null) null else TextReceiveSnapshot(
            decoder.carrierHz, partial.toString(), decoder.wpm, decoder.snrDb, decoder.dcd,
        )
        synchronized(lock) {
            if (closed || generation != workerGeneration || next == null) return
            if (snapshot != next || lines.isNotEmpty()) {
                snapshot = next
                onUpdate(next, lines)
            }
        }
    }

    private fun applySettings(decoder: TextDecoderEngine, value: TextDecoderSettings, retune: Boolean) {
        val previous = appliedSettings
        val tune = retune || previous?.carrierHz != value.carrierHz
        if (!value.autoCenter) {
            autoCenter = null
        } else if (autoCenter == null || tune) {
            if (autoCenter == null) autoCenter = autoCenterFactory?.invoke(sampleRate)
            autoCenter?.reset(value.carrierHz)
        }
        if (previous != null && tune) {
            decoder.setCarrier(value.carrierHz)
        }
        if (previous?.afc != value.afc) decoder.setAfc(value.afc)
        if (previous?.squelch != value.squelch) decoder.setSquelch(value.squelch)
        appliedSettings = value
    }

    private fun append(text: String, time: Long, lines: MutableList<HeardDecode>) {
        for (char in text) {
            if (char == '\n') {
                finish(partial.length, lines)
            } else if (!char.isISOControl() && (partial.isNotEmpty() || !char.isWhitespace())) {
                partial.append(char)
                receivedTimes.add(time)
                if (partial.length > 64) {
                    val space = partial.lastIndexOf(' ')
                    finish(if (space > 0) space else 64, lines)
                }
            }
        }
    }

    private fun finish(end: Int, lines: MutableList<HeardDecode>) {
        val text = partial.substring(0, end).trim()
        if (text.isNotBlank()) {
            val start = receivedTimes.first()
            val callsign = text.uppercase().split(Regex("\\s+")).firstOrNull(::looksLikeCallsign)
            lines += HeardDecode(utcAt(start), text, callsign, null, null, context.band, context.mode,
                context.dialMhz, utcDate = utcDateAt(start))
        }
        var consumed = end
        while (consumed < partial.length && partial[consumed].isWhitespace()) consumed++
        partial.delete(0, consumed)
        receivedTimes.subList(0, consumed).clear()
    }
}
