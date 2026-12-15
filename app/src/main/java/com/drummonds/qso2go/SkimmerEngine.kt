// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** Add a native mode constant and its rate unit here for PSK31, PSK63 or RTTY. */
enum class SkimMode(val rateUnit: String, internal val nativeMode: Int) {
    CW("WPM", SkimmerBridge.MODE_CW),
}

enum class SkimChannelState { Active, Idle }

data class SkimSettings(val maxChannels: Int = 8, val silenceTimeoutS: Int = 30)

data class SkimChannel(
    val id: Int,
    val mode: SkimMode,
    val pitchHz: Double,
    val rate: Double,
    val snrDb: Double,
    val state: SkimChannelState,
    val lastActiveS: Double,
    val ageS: Double,
)

data class SkimRow(val channel: SkimChannel, val text: String)
data class SkimSnapshot(val rows: List<SkimRow> = emptyList())

/** Selected audio pitch, exposed as targetOffsetHz for a future "reply on this frequency" transmit path. */
data class ChannelTarget(val mode: SkimMode, val offsetHz: Double)

/** Receives a tuning selection without initiating transmission. */
fun interface ReplyTargetListener {
    fun onReplyTarget(target: ChannelTarget)
}

internal data class CwSelection(val cwAuto: Boolean, val target: ChannelTarget)

internal fun SkimRow.selectForManual() = CwSelection(false, ChannelTarget(channel.mode, channel.pitchHz))

/**
 * Single-worker decoder. [process] consumes the first n samples and returns all live
 * channels, including idle ones. IDs remain stable until omitted from this list.
 * Call [drain] once per returned ID for its newly decoded text.
 * To support another mode, implement its native decoder and pass the corresponding
 * [SkimMode] to [NativeSkimEngine] via the receiver factory. Line assembly is shared.
 */
interface SkimEngine : AutoCloseable {
    fun process(pcm: ShortArray, n: Int): List<SkimChannel>
    fun drain(id: Int): String
    fun setMaxChannels(n: Int)
    fun setSilenceTimeout(seconds: Int)
    override fun close()
}

class NativeSkimEngine(
    private val mode: SkimMode,
    sampleRate: Int,
    settings: SkimSettings,
) : SkimEngine {
    private val handle = SkimmerBridge.create(
        mode.nativeMode, sampleRate, settings.maxChannels, settings.silenceTimeoutS.toDouble(),
    ).also { check(it != 0L) { "Could not create the skimmer" } }

    override fun process(pcm: ShortArray, n: Int): List<SkimChannel> {
        val count = SkimmerBridge.process(handle, pcm, n)
        val data = SkimmerBridge.snapshot(handle)
        check(data.size == count * 7) { "Invalid skimmer snapshot" }
        return List(count) { index ->
            val i = index * 7
            SkimChannel(
                data[i].toInt(), mode, data[i + 1], data[i + 2], data[i + 3],
                if (data[i + 4] == 0.0) SkimChannelState.Active else SkimChannelState.Idle,
                data[i + 5], data[i + 6],
            )
        }
    }

    override fun drain(id: Int) = SkimmerBridge.drain(handle, id)
    override fun setMaxChannels(n: Int) = SkimmerBridge.setMaxChannels(handle, n)
    override fun setSilenceTimeout(seconds: Int) = SkimmerBridge.setSilenceTimeout(handle, seconds.toDouble())
    override fun close() = SkimmerBridge.destroy(handle)
}
