// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.listen.ListenMode
import com.drummonds.qso2go.listen.ListenSourceKind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsbListenBridgeTest {
    private class Port : UsbDemodPort {
        val calls = mutableListOf<String>()
        var sink: UsbSdrDemodSink? = null
        override fun setDemodSink(sink: UsbSdrDemodSink?): Int {
            this.sink = sink
            calls.add("sink ${sink != null}")
            return 0
        }

        override fun setDemod(mode: Int, bandwidthHz: Int, cwPitchHz: Int, offsetHz: Double): Int {
            calls.add("$mode $bandwidthHz $cwPitchHz $offsetHz")
            return 0
        }
    }

    @Test fun attachReplaysSettingsAndDetachStopsUpdates() {
        var samples = ShortArray(0)
        var rate = 0
        val output = object : ListenSink {
            override fun write(pcm: ShortArray, n: Int, sampleRate: Int) {
                samples = pcm.copyOf(n)
                rate = sampleRate
            }
            override fun stop() {}
            override fun release() {}
        }
        val controller = ListenController(ApplicationProvider.getApplicationContext<Context>(), output)
        val bridge = UsbListenBridge(controller)
        val port = Port()
        with(controller) {
            onUsbDemod = bridge::apply
            source = ListenSourceKind.USB_IQ
            mode = ListenMode.USB
            cwWidth = 250
            volume = 1f
            enabled = true
            bridge.attach(port)
            val widths = listOf(2700, 2700, 8000, 12500, 180000, 250)
            ListenMode.entries.forEachIndexed { id, choice ->
                mode = choice
                assertSame(bridge, port.sink)
                assertEquals(listOf("sink true", "$id ${widths[id]} 600 0.0"), port.calls)
                port.calls.clear()
            }
            val block = ShortArray(960) { 9000 }
            port.sink!!.onDemodAudio(block)
            assertEquals(48000, rate)
            assertTrue(samples.last() > 0)
            mute = true
            port.sink!!.onDemodAudio(block)
            assertTrue(samples.drop(480).all { it.toInt() == 0 })
            enabled = false
            assertNull(port.sink)
            assertEquals(listOf("-1 0 0 0.0", "sink false"), port.calls)
            enabled = true
            port.calls.clear()
            bridge.detach()
            assertNull(port.sink)
            mode = ListenMode.AM
            assertEquals(listOf("sink false", "-1 0 0 0.0"), port.calls)
            release()
        }
    }
}
