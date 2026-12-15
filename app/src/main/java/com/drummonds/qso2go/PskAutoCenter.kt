// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min

interface CarrierTracker {
    val centerHz: Double
    fun reset(centerHz: Double)
    fun feed(pcm: ShortArray, n: Int): Double?
}

class PskAutoCenter(
    private val sampleRate: Int,
    private val baud: Double = 31.25,
    private val searchHz: Double = 50.0,
) : CarrierTracker {
    init {
        require(sampleRate > 200 && baud > 0 && searchHz >= 0)
    }

    override var centerHz = 0.0
        private set
    var locked = false
        private set

    private val frame = (sampleRate * 0.3413).toInt()
    private val ring = ShortArray(frame)
    private val hann = FloatArray(frame) { (0.5 - 0.5 * cos(2 * PI * it / (frame - 1))).toFloat() }
    private val samples = FloatArray(frame)
    private val power = DoubleArray(ceil(2 * (searchHz + baud)).toInt() + 3)
    private val sorted = DoubleArray(power.size)
    private var write = 0
    private var remaining = frame
    private var candidate = Double.NaN
    private var estimate = 0.0
    private var misses = 0

    override fun reset(centerHz: Double) {
        this.centerHz = centerHz
        locked = false
        candidate = Double.NaN
        estimate = centerHz
        misses = 0
        write = 0
        remaining = frame // Overwrite the entire ring before the next search.
    }

    override fun feed(pcm: ShortArray, n: Int): Double? {
        require(n in 0..pcm.size)
        var published: Double? = null
        for (i in 0 until n) {
            ring[write++] = pcm[i]
            if (write == frame) write = 0
            if (--remaining == 0) {
                remaining = frame / 2
                if (track(findPeak())) published = centerHz
            }
        }
        return published
    }

    private fun track(peak: Double): Boolean {
        if (peak.isNaN()) {
            candidate = Double.NaN
            if (locked && ++misses >= 8) locked = false
            return false
        }
        misses = 0
        if (!locked) {
            val previous = candidate
            candidate = peak
            if (previous.isNaN() || abs(peak - previous) > 3.0) return false
            estimate = (previous + peak) / 2
            locked = true
        } else {
            estimate = 0.6 * estimate + 0.4 * peak
            if (abs(estimate - centerHz) < 1.0) return false
        }
        centerHz = estimate
        return true
    }

    private fun findPeak(): Double {
        val low = maxOf(50, ceil(centerHz - searchHz - baud).toInt())
        val high = minOf(sampleRate / 2 - 50, floor(centerHz + searchHz + baud).toInt())
        val first = ceil(maxOf(centerHz - searchHz, low + baud / 2)).toInt()
        val last = floor(minOf(centerHz + searchHz, high - baud / 2)).toInt()
        if (first > last) return Double.NaN

        var pos = write
        for (i in samples.indices) {
            samples[i] = ring[pos++].toFloat() * hann[i]
            if (pos == frame) pos = 0
        }
        val count = high - low + 1
        for (i in 0 until count) power[i] = goertzel(low + i)
        power.copyInto(sorted, endIndex = count)
        sorted.sort(0, count)
        val median = (sorted[(count - 1) / 2] + sorted[count / 2]) / 2

        var best = first
        var score = scoreAt(first - low)
        for (hz in first + 1..last) {
            val s = scoreAt(hz - low)
            if (s > score) {
                best = hz
                score = s
            }
        }
        if (score <= 0 || score < 8 * median) return Double.NaN
        if (best == first || best == last) return best.toDouble()
        val left = scoreAt(best - low - 1)
        val right = scoreAt(best - low + 1)
        val curvature = 2 * score - left - right
        if (curvature <= 0) return best.toDouble()
        return best + (0.5 * (right - left) / curvature).coerceIn(-0.5, 0.5)
    }

    // Idle BPSK31 splits its power into two lines separated by one baud.
    private fun scoreAt(index: Int) = min(interpolate(index - baud / 2), interpolate(index + baud / 2))

    private fun interpolate(index: Double): Double {
        val i = index.toInt()
        val fraction = index - i
        return power[i] + fraction * (power[i + 1] - power[i])
    }

    private fun goertzel(hz: Int): Double {
        val coefficient = 2 * cos(2 * PI * hz / sampleRate)
        var prev = 0.0
        var older = 0.0
        for (sample in samples) {
            val next = sample + coefficient * prev - older
            older = prev
            prev = next
        }
        return prev * prev + older * older - coefficient * prev * older
    }
}
