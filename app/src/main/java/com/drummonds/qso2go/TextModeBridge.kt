// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

object TextModeBridge {
    const val MODE_CW = 0
    const val MODE_BPSK31 = 1
    const val MODE_QPSK31 = 2
    const val MODE_BPSK63 = 3

    init {
        System.loadLibrary("qso2goft8")
    }

    external fun create(mode: Int, sampleRate: Int, carrierHz: Double): Long
    external fun destroy(handle: Long)
    external fun setCarrier(handle: Long, hz: Double)
    external fun setAfc(handle: Long, on: Boolean)
    external fun setPassband(handle: Long, lo: Double, hi: Double)
    external fun setSquelch(handle: Long, on: Boolean)
    external fun process(handle: Long, pcm: ShortArray, n: Int): String
    external fun carrier(handle: Long): Double
    external fun wpm(handle: Long): Double
    external fun snrDb(handle: Long): Double
    external fun dcd(handle: Long): Boolean
    external fun peakPick(pcm: ShortArray, n: Int, sampleRate: Int, lo: Double, hi: Double): Double
}
