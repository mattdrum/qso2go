// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.drummonds.qso2go.listen.*

class ListenController(context: Context, private val sink: ListenSink = ListenPlayer()) {
    private val prefs = context.getSharedPreferences("listen_prefs", Context.MODE_PRIVATE)
    private var active by mutableStateOf(false)
    private var selected by mutableStateOf(
        ListenMode.entries.find { it.name == prefs.getString("mode", null) } ?: ListenMode.USB
    )
    private var width by mutableStateOf(
        prefs.getInt("width", DEFAULT_CW_WIDTH).takeIf { it in CW_WIDTHS } ?: DEFAULT_CW_WIDTH
    )
    private var level by mutableStateOf(prefs.getFloat("volume", 0.7f).coerceIn(0f, 1f))
    private var input by mutableStateOf(ListenSourceKind.MIC)
    var mute by mutableStateOf(false)
    var onKiwiTune: ((KiwiTune) -> Unit)? = null

    var enabled: Boolean
        get() = active
        @Synchronized set(value) {
            if (active == value) return
            active = value
            if (!value) resetStream()
            updateKiwi()
        }

    var source: ListenSourceKind
        get() = input
        @Synchronized set(value) {
            if (input == value && availableOn(value, mode)) return
            input = value
            if (!availableOn(value, mode)) {
                mode = ListenMode.USB
                return
            }
            resetStream()
            updateKiwi()
        }

    var mode: ListenMode
        get() = selected
        @Synchronized set(value) {
            if (value == selected || !availableOn(source, value)) return
            selected = value
            prefs.edit().putString("mode", value.name).apply()
            resetStream()
            updateKiwi()
        }

    var cwWidth: Int
        get() = width
        @Synchronized set(value) {
            if (value == width || value !in CW_WIDTHS) return
            width = value
            prefs.edit().putInt("width", value).apply()
            demod = null
            updateKiwi()
        }

    var volume: Float
        get() = level
        set(value) {
            if (!value.isFinite()) return
            level = value.coerceIn(0f, 1f)
            prefs.edit().putFloat("volume", level).apply()
        }

    val decodersPaused: Boolean
        get() = enabled && source == ListenSourceKind.KIWI && requiresDecodersPaused(mode)

    // Keep the full USB passband for the local CW filter and digital decoders.
    internal val currentTune: KiwiTune
        get() = if (!enabled || mode == ListenMode.USB || mode == ListenMode.CW)
            KiwiTune("usb", 0, 3000) else checkNotNull(kiwiTune(mode))

    private fun updateKiwi() {
        if (source == ListenSourceKind.KIWI) onKiwiTune?.invoke(currentTune)
    }

    private var filter: CwListenFilter? = null
    private var filterRate = 0
    private var carrier = Double.NaN
    private var filterWidth = 0
    private var demod: IqDemod? = null
    private var gain = ListenGain()
    private var gainRate = 12000

    @Synchronized
    fun feedAudio(pcm: ShortArray, n: Int, sampleRate: Int, cwCarrierHz: Double) {
        if (!enabled || n == 0) return
        val audio = if (mode == ListenMode.CW) {
            if (filter == null || filterRate != sampleRate) {
                filter = CwListenFilter(sampleRate)
                filterRate = sampleRate
                carrier = Double.NaN
            }
            val cw = checkNotNull(filter)
            if (carrier != cwCarrierHz || filterWidth != width) {
                carrier = cwCarrierHz
                filterWidth = width
                cw.configure(carrier, width.toDouble())
            }
            cw.process(pcm, n)
        } else FloatArray(n) { pcm[it] / 32768f }
        output(audio, sampleRate)
    }

    // The USB SDR branch will feed IQ here. No IQ source is wired in this activity yet.
    @Synchronized
    fun feedIq(i: FloatArray, q: FloatArray, n: Int, sampleRate: Double) {
        if (!enabled || n == 0 || (mode == ListenMode.WFM && sampleRate < 240000)) return
        val receiver = demod?.takeIf { it.sampleRate == sampleRate } ?: IqDemod(sampleRate).also {
            if (mode == ListenMode.CW) it.configure(mode, width.toDouble()) else it.configure(mode)
            demod = it
        }
        output(receiver.process(i, q, n), receiver.audioRate)
    }

    private fun output(audio: FloatArray, rate: Int) {
        if (audio.isEmpty()) return
        if (gainRate != rate) {
            gain = ListenGain(rate)
            gainRate = rate
        }
        gain.volume = volume.toDouble()
        gain.mute = mute
        gain.apply(audio, audio.size)
        val pcm = ShortArray(audio.size)
        toPcm16(audio, audio.size, pcm)
        sink.write(pcm, pcm.size, rate)
    }

    private fun resetStream() {
        filter = null
        demod = null
        sink.stop()
    }

    fun stop() { enabled = false }

    fun release() {
        stop()
        sink.release()
    }
}

internal fun listenSource(input: String) =
    if (input == "Public SDR") ListenSourceKind.KIWI else ListenSourceKind.MIC
