// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceHealthTest {
    private val input = SourceHealthInput(
        sourceChosen = true,
        isSdr = true,
        running = true,
        phase = SdrPhase.Streaming,
        nowMs = 11_000L,
        streamStartMs = 1_000L,
        lastSampleMs = 11_000L,
        lastNonFlatMs = 11_000L,
        lastDecodeMs = 0L,
        cycleMs = 15_000L,
    )

    @Test fun noSourceTakesPrecedence() {
        assertEquals(HealthState.NoSource, SourceHealth.evaluate(input.copy(sourceChosen = false, phase = SdrPhase.Failed)))
    }

    @Test fun offlineSdrReportsNoInternetWhenRunningOrAttemptingConnection() {
        val offline = input.copy(online = false)
        assertEquals(HealthState.NoInternet, SourceHealth.evaluate(offline))
        assertEquals(HealthState.NoInternet, SourceHealth.evaluate(offline.copy(phase = SdrPhase.Idle)))
        val checking = offline.copy(running = false, phase = SdrPhase.Checking)
        assertEquals(HealthState.NoInternet, SourceHealth.evaluate(checking))
        assertEquals(HealthState.NoSource, SourceHealth.evaluate(checking.copy(sourceChosen = false)))
    }

    @Test fun offlineMicAndIdleSdrStayHealthy() {
        val offline = input.copy(online = false, phase = SdrPhase.Idle)
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(offline.copy(isSdr = false)))
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(offline.copy(running = false)))
    }

    @Test fun checkingReceivers() {
        assertEquals(HealthState.Checking, SourceHealth.evaluate(input.copy(phase = SdrPhase.Checking)))
    }

    @Test fun connectingToReceiver() {
        assertEquals(HealthState.Connecting, SourceHealth.evaluate(input.copy(phase = SdrPhase.Connecting)))
    }

    @Test fun failedUsbShowsDeviceFailureEvenOffline() {
        val failed = input.copy(isUsb = true, phase = SdrPhase.Failed, running = false)
        assertEquals(HealthState.UsbFailed, SourceHealth.evaluate(failed))
        assertEquals(HealthState.UsbFailed, SourceHealth.evaluate(failed.copy(online = false)))
    }

    @Test fun failedPublicSdrHasNoReceiver() {
        val failed = input.copy(phase = SdrPhase.Failed, running = false)
        assertEquals(HealthState.NoReceiver, SourceHealth.evaluate(failed))
    }

    @Test fun failedMicHasNoAudio() {
        val failed = input.copy(phase = SdrPhase.Failed, running = false, isSdr = false)
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(failed))
    }

    @Test fun reconnectingMeansDropped() {
        assertEquals(HealthState.Dropped, SourceHealth.evaluate(input.copy(phase = SdrPhase.Reconnecting)))
    }

    @Test fun absentOrStaleSamplesMeanNoAudio() {
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(input.copy(lastSampleMs = 0L)))
        val stopped = input.copy(nowMs = 21_001L)
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(stopped))
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(stopped.copy(nowMs = 21_000L)))
    }

    @Test fun flatSamplesBecomeNoAudioAfterTimeout() {
        val flat = input.copy(lastNonFlatMs = 0L)
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(flat))
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(flat.copy(nowMs = 11_001L)))
        val wentFlat = input.copy(nowMs = 21_001L, lastSampleMs = 21_001L)
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(wentFlat))
    }

    @Test fun ft8HasNoDecodesAfterExactlyThreeCycles() {
        val live = input.copy(nowMs = 45_000L, lastSampleMs = 45_000L, lastNonFlatMs = 45_000L)
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(live))
        assertEquals(HealthState.NoDecodes, SourceHealth.evaluate(live.copy(nowMs = 46_000L)))
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(live.copy(nowMs = 46_000L, lastDecodeMs = 2_000L)))
    }

    @Test fun js8UsesSlowestEnabledPeriod() {
        val js8 = input.copy(
            cycleMs = SourceHealth.cycleMs("JS8", listOf(15_000L, 30_000L, 10_000L)),
            nowMs = 90_999L,
            lastSampleMs = 90_999L,
            lastNonFlatMs = 90_999L,
        )
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(js8))
        assertEquals(HealthState.NoDecodes, SourceHealth.evaluate(js8.copy(nowMs = 91_000L)))
    }

    @Test fun cwHasNoDecodeDeadline() {
        val cw = input.copy(
            cycleMs = SourceHealth.cycleMs("CW", emptyList()),
            nowMs = 120_000L,
            lastSampleMs = 120_000L,
            lastNonFlatMs = 120_000L,
        )
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(cw))
    }

    @Test fun liveAudioIsHealthyWithinDecodeWindow() {
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(input))
    }

    @Test fun idleChosenSourceIsHealthyUntilListening() {
        val idle = input.copy(phase = SdrPhase.Idle, running = false, lastSampleMs = 0L)
        assertEquals(HealthState.Healthy, SourceHealth.evaluate(idle))
        assertEquals(HealthState.NoAudio, SourceHealth.evaluate(idle.copy(running = true)))
    }

    @Test fun headerStatusMapping() {
        val listeningStatuses = mapOf(
            HealthState.Healthy to HeaderStatus.Listening,
            HealthState.NoSource to HeaderStatus.Listening,
            HealthState.Checking to HeaderStatus.Connecting,
            HealthState.Connecting to HeaderStatus.Connecting,
            HealthState.NoInternet to HeaderStatus.NoSignal,
            HealthState.NoReceiver to HeaderStatus.NoSignal,
            HealthState.UsbFailed to HeaderStatus.NoSignal,
            HealthState.Dropped to HeaderStatus.Connecting,
            HealthState.NoAudio to HeaderStatus.NoSignal,
            HealthState.NoDecodes to HeaderStatus.Listening,
        )
        listeningStatuses.forEach { (health, status) ->
            assertEquals(status, SourceHealth.headerStatus(listening = true, playing = false, health = health))
            assertEquals(HeaderStatus.Idle, SourceHealth.headerStatus(listening = false, playing = false, health = health))
            assertEquals(HeaderStatus.Playing, SourceHealth.headerStatus(listening = true, playing = true, health = health))
        }
    }

    @Test fun cycleMapping() {
        assertEquals(15_000L, SourceHealth.cycleMs("FT8", emptyList()))
        assertEquals(7_500L, SourceHealth.cycleMs("FT4", emptyList()))
        assertEquals(30_000L, SourceHealth.cycleMs("JS8", listOf(30_000L, 15_000L)))
        assertEquals(15_000L, SourceHealth.cycleMs("JS8", emptyList()))
        assertEquals(15_000L, SourceHealth.cycleMs("JS8", null))
        assertEquals(null, SourceHealth.cycleMs("CW", emptyList()))
        assertEquals(null, SourceHealth.cycleMs("PSK", emptyList()))
    }

    @Test fun waterfallOverlayMapping() {
        val signalLost = setOf(
            HealthState.Checking, HealthState.Connecting, HealthState.NoReceiver, HealthState.UsbFailed,
            HealthState.Dropped, HealthState.NoAudio, HealthState.NoInternet,
        )
        HealthState.values().forEach { health ->
            assertEquals(health in signalLost, SourceHealth.isSignalLost(health))
        }
    }
}
