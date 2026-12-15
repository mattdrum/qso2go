// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import com.drummonds.qso2go.listen.KiwiTune
import okhttp3.WebSocket
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class KiwiTuneTest {
    @Test fun initialTuneAndLiveChangesUseTheLatestFrequencyAndPassband() {
        val sent = mutableListOf<String>()
        val log = mutableListOf<String>()
        val socket = Proxy.newProxyInstance(WebSocket::class.java.classLoader, arrayOf(WebSocket::class.java)) {
            _, method, args ->
            if (method.name == "send") sent.add(args[0] as String)
            true
        } as WebSocket
        val client = KiwiClient({ _, _ -> fail() }, { log.add(it) }, { fail(it) })
        val usb = KiwiTune("usb", 0, 3000)
        assertEquals(usb, client.kiwiTune)
        val am = KiwiTune("am", -4500, 4500)
        client.setTune(am)
        client.tune(14230.0)
        assertTrue(sent.isEmpty())
        client.handleText(socket, "audio_init audio_rate=12000")
        assertEquals(am.command(14230.0), sent.single { it.startsWith("SET mod=") })
        client.tune(7074.125)
        assertEquals(am.command(7074.125), sent.last())
        client.setTune(usb)
        assertEquals(usb.command(7074.125), sent.last())
        assertEquals("SDR queued: ${sent.last()}", log.last())
        client.stop()
    }
}
