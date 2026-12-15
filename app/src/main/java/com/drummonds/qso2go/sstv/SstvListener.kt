// SPDX-License-Identifier: GPL-3.0-or-later AND 0BSD
// Based on the design of Robot36 (https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl), 0BSD:
// FM demodulation, sync-pulse grouping, VIS detection and the mode tables follow Robot36.
// Copyright 2024 Ahmet Inan <xdsopl@gmail.com> (Robot36); Kotlin implementation (c) QSO2Go contributors.
package com.drummonds.qso2go.sstv

data class SstvModeInfo(val name: String, val visCode: Int?, val width: Int, val height: Int)

/** Calls are synchronous on the feeding thread. Each completed row belongs to the listener. */
interface SstvListener {
    fun onImageStart(mode: SstvModeInfo, viaVis: Boolean)
    fun onLine(mode: SstvModeInfo, line: Int, argb: IntArray)
    fun onImageEnd(mode: SstvModeInfo, completedLines: Int, complete: Boolean)
}

/** Retains the latest image. Unreceived pixels are opaque black. Copy pixels before
 * handing them to another thread if reception is still in progress. */
class SstvImageBuilder(var onChange: (() -> Unit)? = null) : SstvListener {
    var mode: SstvModeInfo? = null
        private set
    var viaVis = false
        private set
    var pixels = IntArray(0)
        private set
    var linesReceived = 0
        private set
    var ended = false
        private set
    val progress: Double get() = linesReceived.toDouble() / (mode?.height ?: 1)

    override fun onImageStart(mode: SstvModeInfo, viaVis: Boolean) {
        this.mode = mode
        this.viaVis = viaVis
        pixels = IntArray(mode.width * mode.height) { -0x1000000 }
        linesReceived = 0
        ended = false
        onChange?.invoke()
    }

    override fun onLine(mode: SstvModeInfo, line: Int, argb: IntArray) {
        argb.copyInto(pixels, line * mode.width)
        linesReceived = line + 1
        onChange?.invoke()
    }

    override fun onImageEnd(mode: SstvModeInfo, completedLines: Int, complete: Boolean) {
        ended = true
        onChange?.invoke()
    }
}
