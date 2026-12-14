// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwiAudioTest {
    @Test
    fun streamingResamplerKeepsPhaseAcrossKiwiPackets() {
        val signal = ShortArray(20_250) { i ->
            (12_000 * kotlin.math.sin(2 * Math.PI * 125.0 * i / 20_250)).toInt().toShort()
        }
        val whole = StreamingPcmResampler(20_250, 12_000).push(signal)
        val packetized = StreamingPcmResampler(20_250, 12_000)
        val parts = ArrayList<Short>()
        for (start in signal.indices step 512) {
            parts.addAll(packetized.push(signal.copyOfRange(start, minOf(start + 512, signal.size))).toList())
        }
        assertEquals(12_000, whole.size)
        assertEquals(whole.toList(), parts)
    }

    @Test
    fun untrustedKiwiRateCannotExpandOnePacketIntoMillionsOfSamples() {
        assertNull(acceptedKiwiAudioRate("1"))
        assertNull(acceptedKiwiAudioRate("999999999"))
        assertNull(acceptedKiwiAudioRate("oops"))
        assertEquals(20_250, acceptedKiwiAudioRate("20250"))
        try {
            StreamingPcmResampler(1, 48_000)
            throw AssertionError("1 Hz must not be accepted")
        } catch (_: IllegalArgumentException) { }
    }

    @Test
    fun waterfallPacketsMatchWholeStreamAfterResampling() {
        val signal = ShortArray(20_250) { i -> (10_000 * kotlin.math.sin(i * 0.13)).toInt().toShort() }
        val whole = StreamingPcmResampler(20_250, 48_000).push(signal)
        val packetized = StreamingPcmResampler(20_250, 48_000)
        val parts = ArrayList<Short>()
        for (start in signal.indices step 512) {
            parts.addAll(packetized.push(signal.copyOfRange(start, minOf(start + 512, signal.size))).toList())
        }
        assertEquals(whole.toList(), parts)
    }

    @Test
    fun streamingResamplerResetsWithNewConnection() {
        val first = shortArrayOf(10, 20, 30, 40)
        val r = StreamingPcmResampler(20_250, 12_000)
        r.push(first)
        r.reset()
        assertEquals(StreamingPcmResampler(20_250, 12_000).push(first).toList(), r.push(first).toList())
    }
    @Test
    fun closedApiOrLastSlotIsNotTaken() {
        assertFalse(kiwiSlotOpen(mapOf("ext_api" to "0", "users" to "0", "users_max" to "4")))
        assertFalse(kiwiSlotOpen(mapOf("users" to "0", "users_max" to "4")))
        assertFalse(kiwiSlotOpen(mapOf("ext_api" to "1", "users" to "2", "users_max" to "3")))
        assertTrue(kiwiSlotOpen(mapOf("ext_api" to "3", "users" to "0", "users_max" to "3")))
    }

    @Test
    fun sndPayloadIsBigEndianAndCompressedIsRefused() {
        val msg = byteArrayOf(
            'S'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(),
            0, 0, 0, 0, 0, 0, 0,
            0x12, 0x34,
        )
        assertEquals(0x1234.toShort(), parseKiwiSnd(msg)!!.single())
        val compressed = msg.copyOf()
        compressed[3] = 0x10
        assertNull(parseKiwiSnd(compressed))
    }

    @Test
    fun oversizedKiwiPacketIsRejectedBeforeResampling() {
        val header = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(), 0, 0, 0, 0, 0, 0, 0)
        assertNull(parseKiwiSnd(header + ByteArray(8_193 * 2)))
    }

    @Test
    fun refusedKiwiConnectionEmitsOneTerminalEvent() {
        val events = mutableListOf<String>()
        val socket = java.lang.reflect.Proxy.newProxyInstance(
            okhttp3.WebSocket::class.java.classLoader,
            arrayOf(okhttp3.WebSocket::class.java),
        ) { _, _, _ -> null } as okhttp3.WebSocket
        val client = KiwiClient(onPcm = { _, _ -> throw AssertionError("unexpected PCM") },
            onText = { throw AssertionError("unexpected status: $it") }, onTerminal = { events.add(it) })
        client.handleText(socket, "too_busy=1")
        client.handleText(socket, "badp=1")
        assertEquals(listOf("SDR refused the connection"), events)
    }

    @Test
    fun invalidKiwiRateEmitsTerminalEventInsteadOfOpeningAudio() {
        val events = mutableListOf<String>()
        val socket = java.lang.reflect.Proxy.newProxyInstance(
            okhttp3.WebSocket::class.java.classLoader,
            arrayOf(okhttp3.WebSocket::class.java),
        ) { _, _, _ -> null } as okhttp3.WebSocket
        val client = KiwiClient(onPcm = { _, _ -> throw AssertionError("unexpected PCM") },
            onText = { throw AssertionError("unexpected status: $it") }, onTerminal = { events.add(it) })
        client.handleText(socket, "audio_init audio_rate=1")
        assertEquals(listOf("SDR refused: invalid audio rate"), events)
    }

    @Test
    fun dialHzBecomesKiwiKhz() {
        assertEquals(14074.0, dialKhz(14_074_000), 0.001)
        assertEquals(7074.0, dialKhz(7_074_000), 0.001)
    }

    @Test
    fun deadReceiverIsNotListedAndNearestOpenWins() {
        val html = """
            <h5>0-30 MHz SDR, K1RA, Virginia, USA</h5>
            <a href="http://kiwisdr.k1ra.us:8073/">x</a>
            <h5>Cottbus, Germany</h5>
            <a href="http://dab956kiwi.proxy.kiwisdr.com:8073/">x</a>
        """.trimIndent()
        val seeds = parseReceiverbook(html)
        assertEquals("kiwisdr.k1ra.us", seeds[0].host)
        val virginia = listingFromStatus(
            seeds[0],
            mapOf("ext_api" to "4", "users" to "1", "users_max" to "8", "name" to "K1RA, Virginia, USA", "gps" to "(38.74, -77.80)"),
        )!!
        val germany = listingFromStatus(
            seeds[1],
            mapOf("ext_api" to "3", "users" to "0", "users_max" to "3", "name" to "DAB956, Cottbus, Germany", "gps" to "(51.76, 14.33)"),
        )!!
        assertEquals("USA", virginia.country)
        assertEquals("Virginia", virginia.place)
        assertEquals("USA", germany.let { countryOf("White House, Tennessee", 36.2, -82.4) })
        val webOnly = listingFromStatus(seeds[0], mapOf("users" to "0", "users_max" to "4", "name" to "Knoxville, Tennessee"))
        assertEquals("USA", webOnly!!.country)
        assertFalse(webOnly.open)
        val nearest = nearestOpen(listOf(germany, virginia), 36.2, -82.5)
        assertEquals("kiwisdr.k1ra.us", nearest!!.host)
        assertEquals("USA", groupByPlace(listOf(germany, virginia), 36.2, -82.5).first().first)
    }

    @Test
    fun lookupKeepsDirectoryAndStatusFailuresDistinct() {
        val directoryDown = KiwiLookup(emptyList(), directoryPages = 0, seeds = 4, statusReplies = 0)
        assertEquals(0, directoryDown.directoryPages)
        assertEquals(4, directoryDown.seeds)
        val noApi = KiwiLookup(emptyList(), directoryPages = 29, seeds = 610, statusReplies = 120)
        assertTrue(noApi.directoryPages > 0)
        assertTrue(noApi.statusReplies > 0)
    }
}
