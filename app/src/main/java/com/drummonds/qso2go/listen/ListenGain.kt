// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import kotlin.math.roundToInt
import kotlin.math.tanh

class ListenGain(sampleRate: Int = 12000) {
    @Volatile var volume = 1.0
        set(value) {
            require(value.isFinite())
            field = value.coerceIn(0.0, 1.0)
        }
    @Volatile var mute = false
    private val ramp = (sampleRate / 100).coerceAtLeast(1)
    private var remaining = 0
    private var gain = 1.0
    private var target = gain
    private var step = 0.0

    fun apply(samples: FloatArray, n: Int) {
        require(n in 0..samples.size)
        val level = if (mute) 0.0 else volume
        if (target != level * level) {
            target = level * level
            remaining = ramp
            step = (target - gain) / ramp
        }
        for (k in 0 until n) {
            if (remaining > 0) {
                gain += step
                if (--remaining == 0) gain = target
            }
            samples[k] *= gain.toFloat()
        }
    }
}

fun toPcm16(samples: FloatArray, n: Int, out: ShortArray) {
    require(n in 0..minOf(samples.size, out.size))
    for (k in 0 until n) {
        out[k] = (32767 * tanh(samples[k].toDouble())).roundToInt().toShort()
    }
}
