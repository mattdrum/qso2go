// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** JS8 receive. Speed selects the physical waveform; it is not an FT8 relabel. */
object Js8Bridge {
    init { System.loadLibrary("qso2goft8") }
    private external fun decodeWavNative(path: String, speed: Int): String
    private external fun decodeWavAllNative(path: String): String
    private external fun lastStatsNative(): String
    fun decodeWav(path: String, speed: Int = 0): String = decodeWavNative(path, speed)
    fun decodeAll(path: String): String = decodeWavAllNative(path)
    fun lastStats(): String = lastStatsNative()
}
