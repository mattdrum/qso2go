// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class SdrPhase { Idle, Checking, Connecting, Streaming, Reconnecting, Failed }
enum class HealthState { Healthy, NoSource, NoInternet, Checking, Connecting, NoReceiver, UsbFailed, Dropped, NoAudio, NoDecodes }
enum class HeaderStatus { Idle, Playing, Listening, Connecting, NoSignal }

data class SourceHealthInput(
    val sourceChosen: Boolean,
    val isSdr: Boolean,
    val running: Boolean,
    val phase: SdrPhase,
    val nowMs: Long,
    val streamStartMs: Long, // First samples for SDR, capture start for Mic. Zero means unset.
    val lastSampleMs: Long,
    val lastNonFlatMs: Long,
    val lastDecodeMs: Long,
    val cycleMs: Long?,
    val online: Boolean = true,
    val isUsb: Boolean = false,
)

object SourceHealth {
    const val SAMPLE_TIMEOUT_MS = 10_000L
    const val NO_DECODE_CYCLES = 3
    const val FLAT_PEAK = 0.0002f

    fun evaluate(i: SourceHealthInput): HealthState {
        if (!i.sourceChosen) return HealthState.NoSource
        if (i.isSdr && !i.isUsb && !i.online && (i.running || i.phase != SdrPhase.Idle)) return HealthState.NoInternet
        when (i.phase) {
            SdrPhase.Failed -> return when {
                i.isUsb -> HealthState.UsbFailed
                i.isSdr -> HealthState.NoReceiver
                else -> HealthState.NoAudio
            }
            SdrPhase.Checking -> return HealthState.Checking
            SdrPhase.Connecting -> return HealthState.Connecting
            SdrPhase.Reconnecting -> return HealthState.Dropped
            SdrPhase.Idle, SdrPhase.Streaming -> Unit
        }
        if (!i.running) return HealthState.Healthy
        if (i.lastSampleMs == 0L || i.nowMs - i.lastSampleMs > SAMPLE_TIMEOUT_MS) return HealthState.NoAudio
        if (i.nowMs - maxOf(i.lastNonFlatMs, i.streamStartMs) > SAMPLE_TIMEOUT_MS) return HealthState.NoAudio
        if (i.cycleMs != null && i.nowMs - maxOf(i.lastDecodeMs, i.streamStartMs) >= NO_DECODE_CYCLES * i.cycleMs) {
            return HealthState.NoDecodes
        }
        return HealthState.Healthy
    }

    fun headerStatus(listening: Boolean, playing: Boolean, health: HealthState): HeaderStatus = when {
        playing -> HeaderStatus.Playing
        !listening -> HeaderStatus.Idle
        health == HealthState.Checking || health == HealthState.Connecting || health == HealthState.Dropped ->
            HeaderStatus.Connecting
        health == HealthState.NoInternet || health == HealthState.NoReceiver ||
            health == HealthState.UsbFailed || health == HealthState.NoAudio -> HeaderStatus.NoSignal
        else -> HeaderStatus.Listening
    }

    fun cycleMs(mode: String, js8SpeedsPeriodsMs: List<Long>?): Long? = when (mode) {
        "FT8" -> 15_000L
        "FT4" -> 7_500L
        "JS8" -> js8SpeedsPeriodsMs?.maxOrNull() ?: 15_000L
        else -> null
    }

    fun isSignalLost(health: HealthState): Boolean = when (health) {
        HealthState.Checking, HealthState.Connecting, HealthState.NoReceiver, HealthState.UsbFailed,
        HealthState.Dropped, HealthState.NoAudio, HealthState.NoInternet -> true
        HealthState.Healthy, HealthState.NoSource, HealthState.NoDecodes -> false
    }
}
