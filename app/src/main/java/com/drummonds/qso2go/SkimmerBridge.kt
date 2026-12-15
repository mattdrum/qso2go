// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

object SkimmerBridge {
    const val MODE_CW = 0

    init {
        System.loadLibrary("qso2goft8")
    }

    external fun create(mode: Int, sampleRate: Int, maxChannels: Int, silenceTimeoutS: Double): Long
    external fun destroy(handle: Long)
    external fun setMaxChannels(handle: Long, n: Int)
    external fun setSilenceTimeout(handle: Long, seconds: Double)
    external fun process(handle: Long, pcm: ShortArray, n: Int): Int
    external fun snapshot(handle: Long): DoubleArray
    external fun drain(handle: Long, id: Int): String
}
