// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Real-data check of IqDemod: raw KiwiSDR IQ captures (mode iq, 12 kHz stereo) are demodulated by our code and
 * compared with the audio the SAME KiwiSDR produced with its own server-side demodulator, captured at the same
 * time (two websocket connections). The audio is NOT in the repository; the test is skipped when absent.
 * Directory: env QSO2GO_LISTEN_REAL_DIR, default /workspace/listen-real-data. Sources: app/src/test/resources/listen/README.md.
 *
 * Method: both signals are reduced to AGC-independent, phase-independent features (log band energies per 40 ms
 * frame, mean removed), the capture lag is searched (the two connections start up to ~25 s apart), and the mean
 * cosine similarity at the best lag is compared with the best similarity at a lag far away (chance level).
 */
class ListenRealCaptureTest {
    private val dir = File(System.getenv("QSO2GO_LISTEN_REAL_DIR") ?: "/workspace/listen-real-data")

    private fun readWav(f: File): Triple<Int, Int, ShortArray> {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        var p = 12; var rate = 0; var ch = 0
        while (p + 8 <= b.limit()) {
            val id = String(ByteArray(4) { b.get(p + it) }); val len = b.getInt(p + 4)
            if (id == "fmt ") { ch = b.getShort(p + 10).toInt(); rate = b.getInt(p + 12) }
            if (id == "data") {
                val n = minOf(len, b.limit() - p - 8) / 2
                return Triple(rate, ch, ShortArray(n) { b.getShort(p + 8 + 2 * it) })
            }
            p += 8 + len + (len and 1)
        }
        error("no data in " + f)
    }

    private var bandHz = DoubleArray(16) { 350.0 + 150.0 * it }
    private val frame = 480

    private fun features(x: FloatArray): Array<DoubleArray> {
        val frames = x.size / frame
        return Array(frames) { fi ->
            val e = DoubleArray(bandHz.size) { bi ->
                val w = 2 * PI * bandHz[bi] / 12000.0; val c = 2 * cos(w)
                var s1 = 0.0; var s2 = 0.0
                for (k in 0 until frame) {
                    val win = 0.5 - 0.5 * cos(2 * PI * k / frame)
                    val s = x[fi * frame + k] * win + c * s1 - s2; s2 = s1; s1 = s
                }
                ln(s1 * s1 + s2 * s2 - c * s1 * s2 + 1e-9)
            }
            val m = e.average(); DoubleArray(e.size) { e[it] - m }
        }
    }

    private fun sim(a: Array<DoubleArray>, b: Array<DoubleArray>, lag: Int): Double {
        var tot = 0.0; var cnt = 0
        for (i in a.indices step 2) {
            val j = i + lag; if (j < 0 || j >= b.size) continue
            var d = 0.0; var na = 0.0; var nb = 0.0
            for (k in a[i].indices) { d += a[i][k] * b[j][k]; na += a[i][k] * a[i][k]; nb += b[j][k] * b[j][k] }
            tot += d / sqrt(na * nb + 1e-12); cnt++
        }
        return if (cnt < 100) -1.0 else tot / cnt
    }

    class Outcome(val score: Double, val lagFrames: Int, val chance: Double, val peakOursHz: Double, val peakRefHz: Double)

    private fun peakHz(x: FloatArray, lo: Int = 200, hi: Int = 3000): Double {
        var best = 0.0; var bf = 0.0
        for (f in lo..hi step 5) {
            val w = 2 * PI * f / 12000.0; val c = 2 * cos(w); var s1 = 0.0; var s2 = 0.0
            for (v in x) { val s = v + c * s1 - s2; s2 = s1; s1 = s }
            val p = s1 * s1 + s2 * s2 - c * s1 * s2
            if (p > best) { best = p; bf = f.toDouble() }
        }
        return bf
    }

    private fun run(tag: String, mode: ListenMode, kiwiMode: String, bw: Double = mode.defaultBandwidthHz.toDouble(), tune: Double = 0.0): Outcome {
        val (r1, c1, iq) = readWav(File(dir, tag + "_iq.wav")); val (r2, c2, ref) = readWav(File(dir, tag + "_" + kiwiMode + ".wav"))
        assertEquals(2, c1); assertEquals(1, c2); assertTrue(r1 in 11990..12010 && r2 == r1)
        val n = iq.size / 2
        val demod = IqDemod(r1.toDouble(), 12000)
        demod.configure(mode, bw, tune)
        val outs = ArrayList<FloatArray>()
        var p = 0
        while (p < n) {
            val m = minOf(997, n - p)
            val i = FloatArray(m) { iq[2 * (p + it)] / 32768f }; val q = FloatArray(m) { iq[2 * (p + it) + 1] / 32768f }
            outs += demod.process(i, q, m); p += m
        }
        val ours = FloatArray(outs.sumOf { it.size }); var o = 0
        for (a in outs) { a.copyInto(ours, o); o += a.size }
        System.getenv("QSO2GO_DUMP")?.let { d -> File(d, tag + "_ours.raw").writeBytes(ByteBuffer.allocate(ours.size * 2).order(ByteOrder.LITTLE_ENDIAN).also { bb -> ours.forEach { v -> bb.putShort((v * 32767).toInt().toShort()) } }.array()) }
        val refF = FloatArray(ref.size) { ref[it] / 32768f }
        val fa = features(ours); val fb = features(refF)
        var best = -2.0; var bl = 0; val scores = HashMap<Int, Double>()
        for (lag in -900..900) { val s = sim(fa, fb, lag); scores[lag] = s; if (s > best) { best = s; bl = lag } }
        val far = scores.filter { abs(it.key - bl) > 40 }.values
        val chance = far.maxOrNull() ?: 0.0
        // Refine to ~3 ms: shift 'ours' by whole samples around the coarse frame lag (capture starts are not frame-aligned).
        var refined = best
        for (off in -frame..frame step 30) {
            val shift = bl * frame + off // sample j of ours pairs with sample j + shift of the reference
            val a0 = max(0, -shift); val b0 = max(0, shift); val len = min(ours.size - a0, refF.size - b0)
            if (len < 200 * frame) continue
            val s = sim(features(ours.copyOfRange(a0, a0 + len)), features(refF.copyOfRange(b0, b0 + len)), 0)
            if (s > refined) refined = s
        }
        return Outcome(refined, bl, chance, peakHz(ours), peakHz(refF))
    }

    private fun toneEnv(x: FloatArray, hz: Double): DoubleArray {
        val w = 2 * PI * hz / 12000.0; val c = 2 * cos(w)
        return DoubleArray(x.size / frame) { fi ->
            var s1 = 0.0; var s2 = 0.0
            for (k in 0 until frame) { val s = x[fi * frame + k] + c * s1 - s2; s2 = s1; s1 = s }
            sqrt(s1 * s1 + s2 * s2 - c * s1 * s2)
        }
    }

    private fun pearson(a: DoubleArray, b: DoubleArray, lag: Int): Double {
        var n = 0; var sa = 0.0; var sb = 0.0; var saa = 0.0; var sbb = 0.0; var sab = 0.0
        for (i in a.indices) { val j = i + lag; if (j < 0 || j >= b.size) continue
            n++; sa += a[i]; sb += b[j]; saa += a[i] * a[i]; sbb += b[j] * b[j]; sab += a[i] * b[j] }
        if (n < 100) return -1.0
        val cov = sab - sa * sb / n; val va = saa - sa * sa / n; val vb = sbb - sb * sb / n
        return cov / sqrt(va * vb + 1e-12)
    }

    private fun have(vararg names: String) = names.all { File(dir, it).exists() }
    private fun show(tag: String, r: Outcome) =
        println("REAL " + tag + " score=" + "%.3f".format(r.score) + " lag=" + r.lagFrames + " frames chance=" + "%.3f".format(r.chance) +
            " peaks ours " + r.peakOursHz + " ref " + r.peakRefHz)

    @Test fun lsbMatchesKiwiLsb() {
        for (tag in listOf("lsb3600", "lsb3650")) {
            assumeTrue(have(tag + "_iq.wav", tag + "_lsb.wav"))
            val r = run(tag, ListenMode.LSB, "lsb"); show(tag, r)
            assertTrue(tag + " score " + r.score, r.score > 0.85)
            assertTrue(r.score - r.chance > 0.3)
        }
    }

    @Test fun usbMatchesKiwiUsb() {
        assumeTrue(have("usb7130_iq.wav", "usb7130_usb.wav"))
        val r = run("usb7130", ListenMode.USB, "usb"); show("usb7130", r)
        assertTrue(r.score > 0.85); assertTrue(r.score - r.chance > 0.3)
    }

    @Test fun amMatchesKiwiAm() {
        for (tag in listOf("am1296")) {
            assumeTrue(have(tag + "_iq.wav", tag + "_am.wav"))
            val r = run(tag, ListenMode.AM, "am"); show(tag, r)
            assertTrue(tag + " " + r.score, r.score > 0.8); assertTrue(r.score - r.chance > 0.25)
        }
    }

    /**
     * Kiwi's cw mode is a 350..850 Hz USB passband (audio tone = RF offset from the dial). Our CW demod with the
     * listening carrier tuned +600 Hz above the capture centre and 500 Hz width must reproduce the same band,
     * so any real signal or noise in that band must agree in time and spectral shape (the pitch placement test).
     */
    @Test fun cwBandMatchesKiwiCw() {
        for (tag in listOf("cw3530", "cw7030", "cwibD14100")) {
            assumeTrue(have(tag + "_iq.wav", tag + "_cw.wav"))
            bandHz = DoubleArray(17) { 370.0 + 28.0 * it }
            try {
                val r = run(tag, ListenMode.CW, "cw", 500.0, 600.0); show(tag, r)
                assertTrue(tag + " " + r.score, r.score > 0.8); assertTrue(r.score - r.chance > 0.25)
            } finally { bandHz = DoubleArray(16) { 350.0 + 150.0 * it } }
        }
    }
}
