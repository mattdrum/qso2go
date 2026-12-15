// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Regression test over REAL off-air / third-party SSTV recordings. The audio is NOT in the repository
 * (licensing is unclear for the ISS recordings), so the test is skipped when the files are absent.
 * Directory: env QSO2GO_SSTV_REAL_DIR, default /workspace/sstv-real-data.
 * Sources and sha256 of the originals: app/src/test/resources/sstv/README.md.
 * The 12 kHz mono 16-bit files are the originals converted with: sox in.wav -r 12000 -b 16 out.wav.
 *
 * Reference: block means (20x16 px) of the image Robot36 v2.18 itself decodes from the same file.
 */
class SstvRealRecordingTest {
    private class Rec(val name: String, val expected: SstvModeInfo, val viaVis: Boolean)

    private val dir = File(System.getenv("QSO2GO_SSTV_REAL_DIR") ?: "/workspace/sstv-real-data")

    private fun readWav(file: File): Pair<Int, ShortArray> {
        val b = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        var p = 12
        var rate = 0
        while (p + 8 <= b.limit()) {
            val id = String(ByteArray(4) { b.get(p + it) })
            val len = b.getInt(p + 4)
            if (id == "fmt ") rate = b.getInt(p + 12)
            if (id == "data") {
                val n = minOf(len, b.limit() - p - 8) / 2
                return rate to ShortArray(n) { b.getShort(p + 8 + 2 * it) }
            }
            p += 8 + len + (len and 1)
        }
        error("no data chunk in $file")
    }

    private class Result(val starts: List<Pair<SstvModeInfo, Boolean>>, val ends: List<Pair<Int, Boolean>>, val pixels: IntArray)

    private fun decode(file: File): Result {
        val (rate, pcm) = readWav(file)
        assertEquals(12000, rate)
        val builder = SstvImageBuilder()
        val starts = mutableListOf<Pair<SstvModeInfo, Boolean>>()
        val ends = mutableListOf<Pair<Int, Boolean>>()
        val decoder = SstvDecoder(rate, object : SstvListener {
            override fun onImageStart(mode: SstvModeInfo, viaVis: Boolean) { starts += mode to viaVis; builder.onImageStart(mode, viaVis) }
            override fun onLine(mode: SstvModeInfo, line: Int, argb: IntArray) = builder.onLine(mode, line, argb)
            override fun onImageEnd(mode: SstvModeInfo, completedLines: Int, complete: Boolean) {
                ends += completedLines to complete; builder.onImageEnd(mode, completedLines, complete)
            }
        })
        var i = 0
        while (i < pcm.size) { val n = minOf(997, pcm.size - i); decoder.feed(pcm.copyOfRange(i, i + n)); i += n }
        decoder.flush()
        return Result(starts, ends, builder.pixels)
    }

    private fun blockMeans(px: IntArray, w: Int, h: Int, bw: Int, bh: Int): List<DoubleArray> {
        val out = ArrayList<DoubleArray>()
        for (by in 0 until h / bh) for (bx in 0 until w / bw) {
            val s = DoubleArray(3)
            for (y in 0 until bh) for (x in 0 until bw) {
                val c = px[(by * bh + y) * w + bx * bw + x]
                s[0] += (c shr 16 and 255).toDouble(); s[1] += (c shr 8 and 255).toDouble(); s[2] += (c and 255).toDouble()
            }
            out += DoubleArray(3) { s[it] / (bw * bh) }
        }
        return out
    }

    private fun reference(name: String): List<DoubleArray> {
        val text = javaClass.getResourceAsStream("/sstv/robot36_ref_$name.txt")!!.bufferedReader().readText()
        return text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.flatMap { line ->
            line.trim().split(' ').map { it.toDouble() }.chunked(3).map { it.toDoubleArray() }
        }.toList()
    }

    private fun stddev(px: IntArray): Double {
        val v = px.map { ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) / 3.0 }
        val m = v.average()
        return sqrt(v.sumOf { (it - m) * (it - m) } / v.size)
    }

    private fun check(rec: Rec): Pair<Result, Double?> {
        val file = File(dir, rec.name + ".wav")
        assumeTrue("real recording ${file.path} not present; test skipped", file.exists())
        val r = decode(file)
        assertEquals(rec.name, listOf(rec.expected to rec.viaVis), r.starts)
        assertEquals(rec.name, listOf(rec.expected.height to true), r.ends)
        assertTrue("${rec.name} is a flat image", stddev(r.pixels) > 30)
        if (javaClass.getResource("/sstv/robot36_ref_${rec.name}.txt") == null) return r to null
        val a = blockMeans(r.pixels, rec.expected.width, rec.expected.height, 20, 16)
        val b = reference(rec.name)
        assertEquals(b.size, a.size)
        var err = 0.0
        for (i in a.indices) for (c in 0..2) err += abs(a[i][c] - b[i][c])
        val mae = err / (3.0 * a.size)
        println("REAL ${rec.name}: ${rec.expected.name} viaVis=${rec.viaVis} lines=${r.ends.single().first} block-mean MAE vs Robot36 %.2f stddev %.1f".format(mae, stddev(r.pixels)))
        return r to mae
    }

    @Test fun issPd180Gagarin() {
        val (_, mae) = check(Rec("iss_pd180_gagarin_12k", SstvModes.byName("PD 180")!!.info, true))
        assertTrue("block MAE $mae", mae!! < 4.0)
    }

    /** Real ISS pass with a 2.2 kHz interference carrier and a timing slip around line 300; Robot36 completes it, so must we. */
    @Test fun issPd180WithInterference() {
        val (_, mae) = check(Rec("iss_pd180_astros_qrm_12k", SstvModes.byName("PD 180")!!.info, true))
        assertTrue("block MAE $mae", mae!! < 5.0)
    }

    @Test fun issPd120() {
        val (_, mae) = check(Rec("iss_pd120_ariss20_12k", SstvModes.byName("PD 120")!!.info, true))
        assertTrue("block MAE $mae", mae!! < 4.0)
    }

    /** QSSTV-generated Martin 1 recording from Wikimedia Commons; its header is truncated, so mode comes from sync timing. */
    @Test fun martin1SunsetFromCommons() {
        val (r, _) = check(Rec("qsstv_martin1_sunset_12k", SstvModes.byName("Martin 1")!!.info, false))
        // Sky (top) is brighter than the dark foreground (bottom).
        val w = 320
        fun mean(rows: IntRange) = rows.flatMap { y -> (0 until w).map { x -> r.pixels[y * w + x] } }
            .map { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) }.average()
        assertTrue(mean(10..70) > mean(200..250) * 1.3)
    }
}
