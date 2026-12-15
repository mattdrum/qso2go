// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

interface UsbSdrSink {
    fun onAudio(pcm: ShortArray)
    fun onStopped(reason: String)
}

object UsbSdrNative {
    val available: Boolean = runCatching { System.loadLibrary("qso2gosdr") }.isSuccess

    const val KIND_RTLSDR = 0
    const val KIND_SDRPLAY = 1
    const val OPEN_REOPEN = -2L
    const val SAMPLE_RATE_RTLSDR = 1_536_000

    external fun open(kind: Int, fd: Int): Long
    external fun lastError(): String
    external fun deviceName(handle: Long): String
    external fun tunerGains(handle: Long): IntArray
    external fun configure(
        handle: Long, gainTenthsDb: Int, ppm: Int, biasTee: Boolean, directSampling: Int, antenna: Int,
    ): Int
    external fun tune(handle: Long, hardwareCenterHz: Long, shiftHz: Double): Int
    external fun start(handle: Long, sink: UsbSdrSink): Int
    external fun stop(handle: Long)
    external fun close(handle: Long)
}
