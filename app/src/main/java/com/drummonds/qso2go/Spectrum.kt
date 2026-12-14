// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** 48 kHz / 16384 = 2.9297 Hz. Same bin width as the WSJT-X and JS8Call wide waterfall (12 kHz / 4096). */
const val FFT_N = 16384
/** 1024 bins × 48000 / 16384 = 3000 Hz. The waterfall and the strip share this width. */
const val WATERFALL_HZ = 3_000L
const val WATERFALL_BINS = 1024
const val WATERFALL_HOP = 2048

/** 0–3000 Hz magnitudes, log-scaled to 0..1. Input length must be [FFT_N]. */
fun waterfallRow(samples: FloatArray): FloatArray {
    require(samples.size == FFT_N)
    val re = FloatArray(FFT_N)
    val im = FloatArray(FFT_N)
    var mean = 0f
    for (s in samples) mean += s
    mean /= samples.size
    for (i in samples.indices) {
        val w = 0.5f * (1f - cos(2.0 * PI * i / (FFT_N - 1)).toFloat())
        re[i] = (samples[i] - mean) * w
    }
    fft(re, im)
    val db = FloatArray(WATERFALL_BINS) { bin ->
        val m = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
        (20.0 * kotlin.math.log10(1e-12 + m)).toFloat()
    }
    val floor = db.copyOf().apply { sort() }[db.size / 2]
    return FloatArray(WATERFALL_BINS) { ((db[it] - floor) / 22f).coerceIn(0f, 1f) }
}

/** Index of the strongest bin in 0..n/2. */
fun peakBin(samples: FloatArray): Int {
    val re = samples.copyOf()
    val im = FloatArray(samples.size)
    fft(re, im)
    var best = 0
    var bestM = 0f
    for (i in 0 until samples.size / 2) {
        val m = re[i] * re[i] + im[i] * im[i]
        if (m > bestM) {
            bestM = m
            best = i
        }
    }
    return best
}

private fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            val tr = re[i]
            re[i] = re[j]
            re[j] = tr
            val ti = im[i]
            im[i] = im[j]
            im[j] = ti
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wlenRe = cos(ang).toFloat()
        val wlenIm = sin(ang).toFloat()
        var i = 0
        while (i < n) {
            var wRe = 1f
            var wIm = 0f
            for (k in 0 until len / 2) {
                val uRe = re[i + k]
                val uIm = im[i + k]
                val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                re[i + k] = uRe + vRe
                im[i + k] = uIm + vIm
                re[i + k + len / 2] = uRe - vRe
                im[i + k + len / 2] = uIm - vIm
                val nextRe = wRe * wlenRe - wIm * wlenIm
                wIm = wRe * wlenIm + wIm * wlenRe
                wRe = nextRe
            }
            i += len
        }
        len = len shl 1
    }
}
