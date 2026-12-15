// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.listen.*
import com.drummonds.qso2go.listen.ListenMode.*
import com.drummonds.qso2go.listen.ListenSourceKind.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListenControllerTest {
    private class Sink : ListenSink {
        var samples = ShortArray(0)
        var rate = 0
        var stopped = false
        var released = false
        override fun write(pcm: ShortArray, n: Int, sampleRate: Int) {
            samples = pcm.copyOf(n)
            rate = sampleRate
            stopped = false
        }
        override fun stop() { stopped = true }
        override fun release() { released = true }
    }

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val sink = Sink()
    private lateinit var controller: ListenController

    @Before fun setup() {
        context.getSharedPreferences("listen_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        controller = ListenController(context, sink)
    }

    @Test fun onlySettingsSurviveRestart() = with(controller) {
        assertFalse(enabled)
        assertFalse(mute)
        assertEquals(USB, mode)
        assertEquals(250, cwWidth)
        assertEquals(0.7f, volume, 0f)
        enabled = true
        mute = true
        mode = CW
        cwWidth = 100
        volume = 2f
        assertEquals(1f, volume, 0f)
        volume = 0.4f
        val next = ListenController(context, sink)
        assertFalse(next.enabled)
        assertFalse(next.mute)
        assertEquals(CW, next.mode)
        assertEquals(100, next.cwWidth)
        assertEquals(0.4f, next.volume, 0f)
    }

    @Test fun sourceLimitsAndDecoderGate() = with(controller) {
        source = USB_IQ
        mode = WFM
        source = KIWI
        assertEquals(USB, mode)
        mode = AM
        mode = WFM
        assertEquals(AM, mode)
        source = MIC
        assertEquals(USB, mode)
        for (input in ListenSourceKind.entries) {
            source = input
            for (choice in ListenMode.entries) {
                val before = mode
                mode = choice
                assertEquals(if (availableOn(input, choice)) choice else before, mode)
                enabled = true
                assertEquals(input != MIC && mode != USB && mode != CW, decodersPaused)
                enabled = false
                assertFalse(decodersPaused)
            }
        }
    }

    @Test fun kiwiCommands() = with(controller) {
        val commands = mutableListOf<KiwiTune>()
        onKiwiTune = { commands.add(it) }
        val usb = KiwiTune("usb", 0, 3000)
        source = KIWI
        enabled = true
        mode = CW
        cwWidth = 500
        mode = USB
        assertEquals(List(5) { usb }, commands)
        for (choice in listOf(LSB, AM, NFM)) {
            mode = choice
            assertEquals(kiwiTune(choice), commands.last())
        }
        enabled = false
        assertEquals(usb, commands.last())
        assertEquals(9, commands.size)
    }

    private fun power(samples: ShortArray, hz: Int): Double {
        // Goertzel on the steady-state half of the packet.
        val coefficient = 2 * cos(2 * PI * hz / sink.rate)
        var a = 0.0
        var b = 0.0
        for (k in samples.size / 2 until samples.size) {
            val next = samples[k] + coefficient * a - b
            b = a
            a = next
        }
        return a * a + b * b - coefficient * a * b
    }

    @Test fun audioPitchMuteAndStop() = with(controller) {
        fun feed(rate: Int) {
            val pcm = ShortArray(rate) { (12000 * sin(2 * PI * 700 * it / rate)).toInt().toShort() }
            feedAudio(pcm, rate, rate, 700.0)
        }
        feed(48000)
        assertEquals(0, sink.rate)
        enabled = true
        feed(48000)
        assertEquals(48000, sink.rate)
        assertTrue(power(sink.samples, 700) > 100 * power(sink.samples, 600))
        source = KIWI
        mode = CW
        feed(12000)
        assertEquals(12000, sink.rate)
        assertTrue(power(sink.samples, 600) > 100 * power(sink.samples, 700))
        mute = true
        feed(12000)
        assertTrue(sink.samples.drop(120).all { it == 0.toShort() })
        stop()
        assertTrue(sink.stopped)
        release()
        assertTrue(sink.released)
    }

    @Test fun sourceMapping() {
        assertEquals(MIC, listenSource(SourcePolicy.MIC))
        assertEquals(MIC, listenSource("unknown"))
        assertEquals(KIWI, listenSource(SourcePolicy.ONLINE_SDR))
        assertEquals(USB_IQ, listenSource(SourcePolicy.USB_SDR))
    }

    @Test fun usbRequests() = with(controller) {
        val requests = mutableListOf<UsbDemodRequest?>()
        onUsbDemod = { requests.add(it) }
        source = USB_IQ
        assertNull(requests.single())
        enabled = true
        for (choice in ListenMode.entries) {
            mode = choice
            val nativeMode = UsbDemodMode.valueOf(choice.name)
            val bandwidth = if (choice == CW) 250 else nativeMode.defaultBandwidthHz
            assertEquals(UsbDemodRequest(nativeMode, bandwidth, 600), requests.last())
        }
        mode = CW
        for (width in CW_WIDTHS) {
            cwWidth = width
            assertEquals(UsbDemodRequest(UsbDemodMode.CW, width, 600), requests.last())
        }
        enabled = false
        assertNull(requests.last())
    }

    @Test fun onlyDemodulatedUsbAudioReachesPlayer() = with(controller) {
        val pcm = ShortArray(4800) { (12000 * sin(2 * PI * 1000 * it / 48000)).toInt().toShort() }
        source = USB_IQ
        feedDemod(pcm, pcm.size)
        enabled = true
        mode = CW
        feedAudio(pcm, pcm.size, 12000, 1000.0)
        assertEquals(0, sink.rate)
        feedDemod(pcm, 2400)
        assertEquals(48000, sink.rate)
        assertEquals(2400, sink.samples.size)
        assertTrue(power(sink.samples, 1000) > 100 * power(sink.samples, 600))
        stop()
        feedDemod(pcm, pcm.size)
        assertTrue(sink.stopped)
        source = KIWI
        enabled = true
        feedDemod(pcm, pcm.size)
        assertTrue(sink.stopped)
    }
}
