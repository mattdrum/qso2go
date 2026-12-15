// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*

/**
 * Causal Blackman-windowed sinc. The clock counts in output-rate units so
 * integer rates repeat exactly. Fractional positions interpolate adjacent
 * FIR phases. Integer decimation only needs one kernel and skips unused dots.
 * The symmetric kernel delays the stream by [radius] input samples.
 */
class Resampler(
    private val inputRate: Double,
    private val outputRate: Int,
    cutoffHz: Double = 0.45 * min(inputRate, outputRate.toDouble()),
    private val radius: Int = ceil(32 * max(1.0, inputRate / outputRate)).toInt(),
) {
    init {
        require(inputRate.isFinite() && inputRate > 0 && outputRate > 0)
        require(radius > 0 && cutoffHz > 0 && cutoffHz <= min(inputRate, outputRate.toDouble()) / 2)
    }

    private val phases = if (inputRate % outputRate == 0.0) 1 else 128
    private val taps = 2 * radius + 1
    private val kernels = Array(phases + 1) { p ->
        val kernel = DoubleArray(taps) { k ->
            val x = k - radius + p.toDouble() / phases
            val w = PI * x / radius
            val sinc = if (x == 0.0) 2 * cutoffHz / inputRate else
                sin(2 * PI * cutoffHz * x / inputRate) / (PI * x)
            if (abs(x) > radius) 0.0 else sinc * (0.42 + 0.5 * cos(w) + 0.08 * cos(2 * w))
        }
        val sum = kernel.sum()
        FloatArray(taps) { (kernel[it] / sum).toFloat() }
    }
    private val history = FloatArray(2 * taps)
    private var scratch = FloatArray(0)
    private var head = 0
    private var clock = 0.0

    internal fun capacity(n: Int) = ceil(n.toDouble() * outputRate / inputRate).toInt() + 1

    fun process(samples: FloatArray, n: Int = samples.size): FloatArray {
        require(n in 0..samples.size)
        if (scratch.size < capacity(n)) scratch = FloatArray(capacity(n))
        val count = processInto(samples, n, scratch)
        return scratch.copyOf(count)
    }

    internal fun processInto(samples: FloatArray, n: Int, out: FloatArray): Int {
        var count = 0
        for (k in 0 until n) {
            if (--head < 0) head = taps - 1
            history[head] = samples[k]
            history[head + taps] = samples[k]
            while (clock < outputRate) {
                val phase = clock * phases / outputRate
                val p = phase.toInt().coerceAtMost(phases - 1)
                val a = kernels[p]
                val fraction = phase - p
                var sum = 0.0
                if (fraction == 0.0) {
                    for (j in 0 until taps) sum += history[head + j] * a[j]
                } else {
                    val b = kernels[p + 1]
                    for (j in 0 until taps) {
                        sum += history[head + j] * (a[j] + fraction * (b[j] - a[j]))
                    }
                }
                out[count++] = sum.toFloat()
                clock += inputRate
            }
            clock -= outputRate
        }
        return count
    }
}
