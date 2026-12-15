// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import com.drummonds.qso2go.listen.KiwiTune
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class KiwiLookup(
    val listings: List<KiwiListing>,
    val directoryPages: Int,
    val seeds: Int,
    val statusReplies: Int,
)

/**
 * One public KiwiSDR connection. Identifies as QSO2Go. Does not spoof a browser.
 * The receiver's own AGC stays on. We do not add a second AGC before the decoder.
 */
class KiwiClient(
    private val onPcm: (rate: Int, samples: ShortArray) -> Unit,
    private val onText: (String) -> Unit,
    private val onTerminal: (String) -> Unit,
) {
    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val closed = AtomicBoolean(false)
    private var socket: WebSocket? = null
    @Volatile private var freqKhz = 0.0
    @Volatile var kiwiTune: KiwiTune = KiwiTune("usb", 0, 3000)
    private var audioRate = 12000
    private var armed = false
    private var nextKeep = 0L

    fun start(listing: KiwiListing, freqKhz: Double) {
        this.freqKhz = freqKhz
        closed.set(false)
        armed = false
        val url = "ws://${listing.host}:${listing.port}/kiwi/${System.currentTimeMillis() / 1000}/SND"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("SET auth t=kiwi p=")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleText(webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val raw = bytes.toByteArray()
                if (raw.size >= 3 && raw[0] == 'M'.code.toByte()) {
                    handleText(webSocket, raw.decodeToString().removePrefix("MSG").trim())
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
                terminate("SDR closed: ${t.message ?: "failed"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                terminate("SDR closed: $reason")
            }
        })
    }

    @Synchronized
    fun setTune(t: KiwiTune) {
        kiwiTune = t
        tune(freqKhz)
    }

    @Synchronized
    fun tune(khz: Double) {
        freqKhz = khz
        if (armed) {
            val command = kiwiTune.command(khz)
            if (socket?.send(command) == true) onText("SDR queued: $command")
            else onText("SDR tuning failed: connection is closed")
        }
    }

    fun stop() {
        closed.set(true)
        socket?.close(1000, "QSO2Go stop")
        socket = null
        http.dispatcher.executorService.shutdown()
    }

    private fun terminate(reason: String) {
        if (!closed.compareAndSet(false, true)) return
        socket?.close(1000, "QSO2Go stop")
        socket = null
        http.dispatcher.executorService.shutdown()
        onTerminal(reason)
    }

    @Synchronized
    internal fun handleText(webSocket: WebSocket, text: String) {
        if (text.contains("too_busy=1") || text.contains("badp=1")) {
            terminate("SDR refused the connection")
            return
        }
        if (!armed && (text.startsWith("audio_init") || text.contains("audio_rate="))) {
            for (part in text.replace(",", " ").split(' ')) {
                if (part.startsWith("audio_rate=")) {
                    val rate = acceptedKiwiAudioRate(part.substringAfter('='))
                    if (rate == null) {
                        terminate("SDR refused: invalid audio rate")
                        return
                    }
                    audioRate = rate
                }
            }
            webSocket.send("SET ident_user=QSO2Go")
            webSocket.send("SET compression=0")
            socket = webSocket
            webSocket.send(kiwiTune.command(freqKhz))
            webSocket.send("SET agc=1 hang=0 thresh=-100 slope=6 decay=1000 manGain=50")
            webSocket.send("SET AR OK in=$audioRate out=$audioRate")
            armed = true
            onText("SDR audio $audioRate Hz")
        }
    }

    companion object {
        const val USER_AGENT = "QSO2Go/0.3 (K4MBD; one receiver)"

        private val fallbackSeeds = listOf(
            KiwiSeed("kiwisdr.k1ra.us", 8073, "K1RA Virginia, USA"),
            KiwiSeed("dab956kiwi.proxy.kiwisdr.com", 8073, "Cottbus, Germany"),
            KiwiSeed("df3af.ddns.net", 8073, "Lippstadt, Germany"),
            KiwiSeed("dl0dtm.ddns.net", 8073, "Bonn, Germany"),
        )

        fun loadLive(): KiwiLookup {
            val client = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .build()
            client.dispatcher.maxRequests = 20
            client.dispatcher.maxRequestsPerHost = 2
            val pool = Executors.newFixedThreadPool(20)
            try {
                val fetched = fetchSeeds(client)
                val seeds = fetched.seeds.ifEmpty { fallbackSeeds }
                    .sortedByDescending { looksLikeUsa(it.label) }
                val jobs = seeds.map { seed ->
                    pool.submit<Pair<KiwiListing?, Boolean>> {
                        val fields = status(client, seed)
                        if (fields == null) null to false else listingFromStatus(seed, fields) to true
                    }
                }
                val deadline = System.currentTimeMillis() + 35_000
                val live = mutableListOf<KiwiListing>()
                var statusReplies = 0
                for (job in jobs) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0) {
                        job.cancel(true)
                        continue
                    }
                    val result = try {
                        job.get(left, TimeUnit.MILLISECONDS)
                    } catch (_: Exception) {
                        job.cancel(true)
                        null
                    }
                    if (result != null) {
                        if (result.second) statusReplies++
                        result.first?.let { live += it }
                    }
                }
                return KiwiLookup(live, fetched.pages, seeds.size, statusReplies)
            } finally {
                pool.shutdownNow()
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
            }
        }

        private data class FetchedSeeds(val seeds: List<KiwiSeed>, val pages: Int)

        private fun fetchSeeds(client: OkHttpClient): FetchedSeeds {
            val found = mutableListOf<KiwiSeed>()
            var pages = 0
            for (page in 1..40) {
                val html = try {
                    val request = Request.Builder()
                        .url("https://www.receiverbook.de/?type=kiwisdr&page=$page")
                        .header("User-Agent", USER_AGENT)
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use ""
                        response.body?.string().orEmpty()
                    }
                } catch (_: Exception) {
                    ""
                }
                if (html.isEmpty()) break
                pages++
                val pageSeeds = parseReceiverbook(html)
                if (pageSeeds.isEmpty()) break
                found += pageSeeds
            }
            return FetchedSeeds(found.distinctBy { it.host }, pages)
        }

        fun status(client: OkHttpClient, seed: KiwiSeed): Map<String, String>? {
            return try {
                val request = Request.Builder()
                    .url("http://${seed.host}:${seed.port}/status")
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
