// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One public KiwiSDR connection. Identifies as QRG. Does not spoof a browser.
 * The receiver's own AGC stays on. We do not add a second AGC before the decoder.
 */
class KiwiClient(
    private val onPcm: (rate: Int, samples: ShortArray) -> Unit,
    private val onText: (String) -> Unit,
) {
    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val closed = AtomicBoolean(false)
    private var socket: WebSocket? = null
    private var audioRate = 12000
    private var armed = false
    private var nextKeep = 0L

    fun start(candidate: KiwiCandidate, freqKhz: Double) {
        closed.set(false)
        armed = false
        val url = "ws://${candidate.host}:${candidate.port}/kiwi/${System.currentTimeMillis() / 1000}/SND"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("SET auth t=kiwi p=")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleText(webSocket, text, freqKhz)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val raw = bytes.toByteArray()
                if (raw.size >= 3 && raw[0] == 'M'.code.toByte()) {
                    handleText(webSocket, raw.decodeToString().removePrefix("MSG").trim(), freqKhz)
                    return
                }
                if (!armed) return
                if (System.currentTimeMillis() > nextKeep) {
                    webSocket.send("SET keepalive")
                    nextKeep = System.currentTimeMillis() + 4_000
                }
                val pcm = parseKiwiSnd(raw) ?: return
                onPcm(audioRate, pcm)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!closed.get()) onText("SDR closed: ${t.message ?: "failed"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closed.get()) onText("SDR closed")
            }
        })
    }

    fun stop() {
        closed.set(true)
        socket?.close(1000, "QRG stop")
        socket = null
        http.dispatcher.executorService.shutdown()
    }

    private fun handleText(webSocket: WebSocket, text: String, freqKhz: Double) {
        if (text.contains("too_busy=1") || text.contains("badp=1")) {
            onText("SDR refused the connection")
            stop()
            return
        }
        if (!armed && (text.startsWith("audio_init") || text.contains("audio_rate="))) {
            for (part in text.replace(",", " ").split(' ')) {
                if (part.startsWith("audio_rate=")) {
                    audioRate = part.substringAfter("=").toFloatOrNull()?.toInt() ?: audioRate
                }
            }
            webSocket.send("SET ident_user=QRG")
            webSocket.send("SET compression=0")
            webSocket.send("SET mod=usb low_cut=0 high_cut=3000 freq=${"%.3f".format(freqKhz)}")
            webSocket.send("SET agc=1 hang=0 thresh=-100 slope=6 decay=1000 manGain=50")
            webSocket.send("SET AR OK in=$audioRate out=$audioRate")
            armed = true
            onText("SDR audio $audioRate Hz")
        }
    }

    companion object {
        const val USER_AGENT = "QRG/0.3 (K4MBD; one receiver)"

        fun firstOpen(): KiwiCandidate? {
            val client = OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
            try {
                for (candidate in kiwiCandidates) {
                    val fields = status(client, candidate) ?: continue
                    if (kiwiSlotOpen(fields)) return candidate
                }
                return null
            } finally {
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
            }
        }

        fun status(client: OkHttpClient, candidate: KiwiCandidate): Map<String, String>? {
            return try {
                val request = Request.Builder()
                    .url("http://${candidate.host}:${candidate.port}/status")
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return null
                    parseKiwiStatus(response.body?.string().orEmpty())
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
