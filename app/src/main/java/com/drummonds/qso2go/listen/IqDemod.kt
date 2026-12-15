// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*

/**
 * Streaming complex IQ (positive frequency rotates counterclockwise).
 * WFM needs at least 240 ksample/s IQ and normally uses 48 kHz audio.
 * Configure at a stream boundary. Positive tune offsets select higher RF.
 */
class IqDemod(val sampleRate: Double, val audioRate: Int = if (sampleRate <= 48000) 12000 else 48000) {
    private val down = Oscillator()
    private val up = Oscillator()
    private var mode = ListenMode.USB
    private lateinit var real: Resampler
    private var imaginary: Resampler? = null
    private var channelI: LowPass? = null
    private var channelQ: LowPass? = null
    private var prevI = 0.0
    private var prevQ = 0.0
    private var envelope = 0.0
    private var deemphasis = 0.0
    private val agcAlpha = 1 - exp(-1 / (0.08 * sampleRate))
    private val deemphasisAlpha = 1 - exp(-1 / (75e-6 * sampleRate))
    private var inI = FloatArray(0)
    private var inQ = FloatArray(0)
    private var outI = FloatArray(0)
    private var outQ = FloatArray(0)

    init { require(sampleRate.isFinite() && sampleRate > 0 && audioRate > 0) }

    fun configure(
        mode: ListenMode,
        bandwidthHz: Double = mode.defaultBandwidthHz.toDouble(),
        tuneOffsetHz: Double = 0.0,
        cwPitchHz: Double = CW_PITCH_HZ.toDouble(),
    ) {
        require(bandwidthHz.isFinite() && bandwidthHz > 0)
        require(tuneOffsetHz.isFinite() && cwPitchHz.isFinite())
        require(mode != ListenMode.WFM || sampleRate >= 240000)
        this.mode = mode
        val half = bandwidthHz / 2
        val sideband = when (mode) {
            ListenMode.USB -> SSB_LOW_HZ + half
            ListenMode.LSB -> -SSB_LOW_HZ - half
            else -> 0.0
        }
        down.tune(-tuneOffsetHz - sideband, sampleRate)
        up.tune(if (mode == ListenMode.CW) cwPitchHz else sideband, audioRate.toDouble())
        prevI = 0.0
        prevQ = 0.0
        envelope = 0.0
        deemphasis = 0.0

        // SSB uses the decimator itself as a complex channel filter around
        // the translated sideband center. Other modes filter before detection.
        fun channel() = if (sideband == 0.0 && half < sampleRate / 2)
            LowPass().apply { tune(half, sampleRate) } else null
        channelI = channel()
        channelQ = channel()
        fun converter(): Resampler {
            val rate = min(sampleRate, audioRate.toDouble())
            val limit = mode.audioLimitHz
            // NFM starts rolling off at 3 kHz. Keep WFM flat through 15 kHz
            // so the single pole alone sets the in-band de-emphasis.
            val cutoff = limit * if (mode == ListenMode.NFM) 1.04 else 1.15
            return when {
                sideband != 0.0 -> Resampler(sampleRate, audioRate, min(half, rate * 0.45),
                    ceil(sampleRate / min(200.0, rate / 32)).toInt())
                limit > 0 && cutoff < rate * 0.45 ->
                    Resampler(sampleRate, audioRate, cutoff, ceil(sampleRate * 10 / limit).toInt())
                else -> Resampler(sampleRate, audioRate)
            }
        }
        real = converter()
        imaginary = if (sideband != 0.0 || mode == ListenMode.CW) converter() else null
    }

    fun process(i: FloatArray, q: FloatArray, n: Int): FloatArray {
        require(n in 0..min(i.size, q.size))
        if (!::real.isInitialized) configure(mode)
        if (inI.size < n) {
            inI = FloatArray(n)
            inQ = FloatArray(n)
        }
        val fmScale = if (mode.deviationHz == 0) 0.0 else sampleRate / (2 * PI * mode.deviationHz)
        val filterI = channelI
        val filterQ = channelQ
        for (k in 0 until n) {
            val x = i[k] * down.re - q[k] * down.im
            val y = i[k] * down.im + q[k] * down.re
            down.advance()
            val a = if (filterI == null) x else filterI.filter(x)
            val b = if (filterQ == null) y else filterQ.filter(y)
            val sample = when (mode) {
                ListenMode.AM -> {
                    val magnitude = sqrt(a * a + b * b)
                    envelope += agcAlpha * (magnitude - envelope)
                    (magnitude - envelope) / max(envelope, 1e-4)
                }
                ListenMode.NFM, ListenMode.WFM -> {
                    val angle = atan2(b * prevI - a * prevQ, a * prevI + b * prevQ)
                    prevI = a
                    prevQ = b
                    val audio = angle * fmScale
                    if (mode == ListenMode.WFM) {
                        deemphasis += deemphasisAlpha * (audio - deemphasis)
                        deemphasis
                    } else audio
                }
                else -> {
                    inQ[k] = b.toFloat()
                    a
                }
            }
            inI[k] = sample.toFloat()
        }

        val capacity = real.capacity(n)
        if (outI.size < capacity) {
            outI = FloatArray(capacity)
            outQ = FloatArray(capacity)
        }
        val count = real.processInto(inI, n, outI)
        val quadrature = imaginary
        if (quadrature != null) {
            quadrature.processInto(inQ, n, outQ)
            for (k in 0 until count) {
                outI[k] = (outI[k] * up.re - outQ[k] * up.im).toFloat()
                up.advance()
            }
        }
        return FloatArray(count) { outI[it].coerceIn(-1f, 1f) }
    }
}
