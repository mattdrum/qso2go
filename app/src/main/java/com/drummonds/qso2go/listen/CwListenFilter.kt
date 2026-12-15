// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

val CW_WIDTHS = listOf(100, 250, 500)
const val DEFAULT_CW_WIDTH = 250

/**
 * Real audio to complex baseband and back. Each arm has two biquads
 * with a maximally flat passband and a zero at 5/3 of the half-width.
 * Center group delay is approximately 2.069 / (pi * widthHz) seconds,
 * i.e. 6.6, 2.6 and 1.3 ms for widths 100, 250 and 500 Hz respectively.
 */
class CwListenFilter(sampleRate: Int) {
    private val rate = sampleRate.toDouble()
    private val down = Oscillator()
    private val up = Oscillator()
    private val filters = Array(2) { LowPass(adjacentRejection = true) }
    private var carrier = 700.0
    private var width = DEFAULT_CW_WIDTH.toDouble()
    private var pitch = CW_PITCH_HZ.toDouble()
    private var targetCarrier = carrier
    private var targetWidth = width
    private var targetPitch = pitch
    private var steps = 0
    private var started = false

    init { configure(carrier) }

    fun configure(carrierHz: Double, widthHz: Double = DEFAULT_CW_WIDTH.toDouble(),
                  pitchHz: Double = CW_PITCH_HZ.toDouble()) {
        require(widthHz > 0 && widthHz < rate && carrierHz.isFinite() && pitchHz.isFinite())
        targetCarrier = carrierHz
        targetWidth = widthHz
        targetPitch = pitchHz
        // Slew in small increments over 30 ms without clearing histories or phase.
        steps = if (started) (rate * 0.03 / 4).toInt().coerceAtLeast(1) else 1
        if (!started) update()
    }

    private fun update() {
        carrier += (targetCarrier - carrier) / steps
        width += (targetWidth - width) / steps
        pitch += (targetPitch - pitch) / steps
        down.tune(-carrier, rate)
        up.tune(pitch, rate)
        for (filter in filters) filter.tune(width / 2, rate)
        steps--
    }

    private var tick = 0
    fun process(pcm: ShortArray, n: Int): FloatArray {
        require(n in 0..pcm.size)
        val out = FloatArray(n)
        if (n > 0) started = true
        for (k in 0 until n) {
            if (steps > 0 && tick++ % 4 == 0) update()
            val x = pcm[k] / 16384.0 // restore the positive-frequency half of real PCM
            val i = filters[0].filter(x * down.re)
            val q = filters[1].filter(x * down.im)
            out[k] = (i * up.re - q * up.im).coerceIn(-1.0, 1.0).toFloat()
            down.advance()
            up.advance()
        }
        return out
    }
}
