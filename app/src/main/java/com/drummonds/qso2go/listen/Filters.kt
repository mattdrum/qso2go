// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.*

/** Unit phasor with phase-continuous frequency changes. */
internal class Oscillator {
    var re = 1.0
        private set
    var im = 0.0
        private set
    private var c = 1.0
    private var s = 0.0

    fun tune(hz: Double, rate: Double) {
        c = cos(2 * PI * hz / rate)
        s = sin(2 * PI * hz / rate)
    }

    fun advance() {
        val next = re * c - im * s
        im = re * s + im * c
        re = next
    }
}

/** Fourth-order maximally flat low-pass, bilinear transform with cutoff prewarping. */
internal class LowPass(adjacentRejection: Boolean = false) {
    // Normalized analog section d * (1 + z*s²) / (s² + c*s + d).
    private class Section(val c: Double, val d: Double = 1.0, val z: Double = 0.0) {
        var b1 = 0.0
        var b = 0.0
        var a1 = 0.0
        var a2 = 0.0
        var z1 = 0.0
        var z2 = 0.0

        fun tune(k: Double) {
            val scale = 1 / (1 + k * c + d * k * k)
            b = d * (k * k + z) * scale
            b1 = 2 * d * (k * k - z) * scale
            a1 = 2 * (d * k * k - 1) * scale
            a2 = (1 - k * c + d * k * k) * scale
        }

        fun filter(x: Double): Double {
            val bx = b * x
            val y = bx + z1
            z1 = b1 * x - a1 * y + z2
            z2 = bx - a2 * y
            return y
        }
    }

    // Standard Butterworth poles for IQ. For real CW audio use the stable
    // factors of (1 + 0.36*s²)² + 0.64²*s⁸. The finite zero at 5/3 of
    // cutoff improves adjacent rejection while retaining a flat center
    // (power error O(f⁸)) and half power at the requested cutoff.
    private val first = if (adjacentRejection) Section(2.15837454555, 1.46749006833)
        else Section(2 * cos(PI / 8))
    private val second = if (adjacentRejection) Section(0.63709164222, 1.06474315140, 0.36)
        else Section(2 * cos(3 * PI / 8))

    fun tune(hz: Double, rate: Double) {
        require(hz > 0 && hz < rate / 2)
        val k = tan(PI * hz / rate)
        first.tune(k)
        second.tune(k)
    }

    fun filter(x: Double) = second.filter(first.filter(x))
}
