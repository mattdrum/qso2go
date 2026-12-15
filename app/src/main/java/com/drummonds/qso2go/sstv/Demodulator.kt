// SPDX-License-Identifier: GPL-3.0-or-later AND 0BSD
// Based on the design of Robot36 (https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl), 0BSD:
// FM demodulation, sync-pulse grouping, VIS detection and the mode tables follow Robot36.
// Copyright 2024 Ahmet Inan <xdsopl@gmail.com> (Robot36); Kotlin implementation (c) QSO2Go contributors.
package com.drummonds.qso2go.sstv

import kotlin.math.*

/** Mix to 1900 Hz baseband, Kaiser-windowed 900 Hz low pass, then FM phase difference.
 * Evaluate the FIR only at output instants. The retained rate is always >= 8 kHz. */
internal class Demodulator(inputRate: Int) {
    private val stride = inputRate / 8000
    val rate = inputRate.toDouble() / stride
    private val step = -2 * PI * SstvVis.LEADER_HZ / inputRate
    private val cosStep = cos(step)
    private val sinStep = sin(step)
    private var re = 1.0
    private var im = 0.0
    private var i = 0
    private var skip = 0
    private var phase = 0.0
    private val size = (inputRate * .002).roundToInt() or 1
    private val real = FloatArray(2 * size)
    private val imag = FloatArray(2 * size)
    private val taps = FloatArray(size) {
        val x = it - size / 2
        val u = x.toDouble() / (size / 2)
        val window = i0(2 * PI * sqrt(1 - u * u)) / i0(2 * PI)
        val f = 1800.0 / inputRate
        (window * if (x == 0) f else sin(PI * f * x) / (PI * x)).toFloat()
    }

    private fun i0(x: Double): Double {
        var sum = 1.0
        var term = 1.0
        for (n in 1..34) {
            term *= x / (2 * n)
            sum += term * term
        }
        return sum
    }

    // NaN marks a decimated sample. Zero marks absence of a carrier.
    fun push(sample: Short): Float {
        real[i] = (sample * re).toFloat()
        imag[i] = (sample * im).toFloat()
        real[i + size] = real[i]
        imag[i + size] = imag[i]
        if (++i == size) i = 0
        val next = re * cosStep - im * sinStep
        im = re * sinStep + im * cosStep
        re = next
        if (++skip < stride) return Float.NaN
        skip = 0
        var a = 0f
        var b = 0f
        for (k in taps.indices) {
            a += real[i + k] * taps[k]
            b += imag[i + k] * taps[k]
        }
        val angle = atan2(b.toDouble(), a.toDouble())
        var delta = angle - phase
        phase = angle
        if (delta > PI) delta -= 2 * PI
        if (delta < -PI) delta += 2 * PI
        if (a == 0f && b == 0f) return 0f
        return (SstvVis.LEADER_HZ + delta * rate / (2 * PI)).toFloat()
    }
}
