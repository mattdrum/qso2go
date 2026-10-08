// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

data class KiwiCandidate(val host: String, val port: Int = 8073)

val kiwiCandidates = listOf(
    KiwiCandidate("dab956kiwi.proxy.kiwisdr.com"),
    KiwiCandidate("df3af.ddns.net"),
    KiwiCandidate("hnswerkstatt.dyndns.org"),
    KiwiCandidate("dl0dtm.ddns.net"),
)

fun parseKiwiStatus(text: String): Map<String, String> {
    val fields = mutableMapOf<String, String>()
    for (line in text.split('\n')) {
        val cut = line.indexOf('=')
        if (cut > 0) fields[line.substring(0, cut).trim()] = line.substring(cut + 1).trim()
    }
    return fields
}

fun kiwiSlotOpen(fields: Map<String, String>): Boolean {
    val ext = fields["ext_api"]?.toIntOrNull() ?: 0
    val users = fields["users"]?.toIntOrNull() ?: 99
    val max = fields["users_max"]?.toIntOrNull() ?: 0
    return ext > 0 && max > 1 && users < max - 1
}

fun dialKhz(hz: Long): Double = hz / 1_000.0

/** Kiwi SND payload, including the 3-byte SND tag. Big-endian samples. Null if compressed. */
fun parseKiwiSnd(message: ByteArray): ShortArray? {
    if (message.size < 10) return null
    if (message[0] != 'S'.code.toByte() || message[1] != 'N'.code.toByte() || message[2] != 'D'.code.toByte()) {
        return null
    }
    val flags = message[3].toInt() and 0xFF
    if (flags and 0x10 != 0) return null
    val n = (message.size - 10) / 2
    val out = ShortArray(n)
    var p = 10
    for (i in 0 until n) {
        val hi = message[p].toInt() and 0xFF
        val lo = message[p + 1].toInt() and 0xFF
        out[i] = ((hi shl 8) or lo).toShort()
        p += 2
    }
    return out
}

fun resampleShorts(input: ShortArray, inRate: Int, outRate: Int): ShortArray {
    if (input.isEmpty() || inRate <= 0 || outRate <= 0) return ShortArray(0)
    if (inRate == outRate) return input.copyOf()
    val n = (input.size.toLong() * outRate / inRate).toInt()
    if (n <= 0) return ShortArray(0)
    val out = ShortArray(n)
    for (i in 0 until n) {
        val pos = i.toDouble() * inRate / outRate
        val j = pos.toInt().coerceAtMost(input.size - 1)
        val frac = (pos - j).toFloat()
        val a = input[j].toInt()
        val b = input[(j + 1).coerceAtMost(input.size - 1)].toInt()
        out[i] = (a + (b - a) * frac).toInt().toShort()
    }
    return out
}

fun shortsToFloat(input: ShortArray): FloatArray = FloatArray(input.size) { input[it] / 32768f }

fun writePcmWav(path: String, pcm: ShortArray, rate: Int) {
    val dataBytes = pcm.size * 2
    val header = ByteArray(44)
    fun put(at: Int, text: String) {
        text.toByteArray().copyInto(header, at)
    }
    fun putInt(at: Int, value: Int) {
        header[at] = (value and 0xFF).toByte()
        header[at + 1] = ((value shr 8) and 0xFF).toByte()
        header[at + 2] = ((value shr 16) and 0xFF).toByte()
        header[at + 3] = ((value shr 24) and 0xFF).toByte()
    }
    fun putShort(at: Int, value: Int) {
        header[at] = (value and 0xFF).toByte()
        header[at + 1] = ((value shr 8) and 0xFF).toByte()
    }
    put(0, "RIFF")
    putInt(4, 36 + dataBytes)
    put(8, "WAVE")
    put(12, "fmt ")
    putInt(16, 16)
    putShort(20, 1)
    putShort(22, 1)
    putInt(24, rate)
    putInt(28, rate * 2)
    putShort(32, 2)
    putShort(34, 16)
    put(36, "data")
    putInt(40, dataBytes)
    java.io.File(path).outputStream().use { out ->
        out.write(header)
        val raw = ByteArray(dataBytes)
        var p = 0
        for (s in pcm) {
            val v = s.toInt()
            raw[p++] = (v and 0xFF).toByte()
            raw[p++] = ((v shr 8) and 0xFF).toByte()
        }
        out.write(raw)
    }
}
