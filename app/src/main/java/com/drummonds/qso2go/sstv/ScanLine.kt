// SPDX-License-Identifier: GPL-3.0-or-later AND 0BSD
// Based on the design of Robot36 (https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl), 0BSD:
// FM demodulation, sync-pulse grouping, VIS detection and the mode tables follow Robot36.
// Copyright 2024 Ahmet Inan <xdsopl@gmail.com> (Robot36); Kotlin implementation (c) QSO2Go contributors.
package com.drummonds.qso2go.sstv

import kotlin.math.*

internal class ScanLine(private val mode: SstvModeSpec, private val history: FloatArray) {
    private val width = mode.info.width
    private val y = IntArray(width)
    private val odd = IntArray(width)
    private val v = IntArray(width)
    private val u = IntArray(width)
    private val scratch = FloatArray(history.size / 10)
    private var pending = false
    val rowsOnNextScan: Int get() = when {
        mode.family == SstvFamily.PD || pending -> 2
        mode.alternatingChroma -> 0
        else -> 1
    }
    private var origin = 0.0
    private var scale = 0.0
    private var offset = 0.0

    private fun at(index: Long) = history[Math.floorMod(index, history.size.toLong()).toInt()]

    // Zero-phase exponential smoothing within each component, then sample pixel centres.
    private fun read(dest: IntArray, start: Double, duration: Double = mode.channelMs) {
        val begin = origin + start * scale
        val length = duration * scale
        val base = begin.roundToLong()
        val n = length.roundToInt()
        val c = cos(PI * min(1.0, width / length))
        val alpha = sqrt(c - 1 + sqrt(c * (c - 4) + 3)).toFloat()
        var avg = at(base)
        for (i in 0 until n) {
            avg += alpha * (at(base + i) - avg)
            scratch[i] = avg
        }
        for (i in n - 1 downTo 0) {
            avg += alpha * (scratch[i] - avg)
            scratch[i] = avg
        }
        for (x in dest.indices) {
            val pos = (begin - base + (x + .5) * length / width).coerceIn(0.0, n - 1.0)
            val i = pos.toInt()
            val hz = scratch[i] + (pos - i) * (scratch[min(i + 1, n - 1)] - scratch[i])
            dest[x] = SstvVis.frequencyToLevel(hz - offset)
        }
    }

    private fun rgb(r: Int, g: Int, b: Int) =
        -0x1000000 or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun convert(luma: IntArray) = IntArray(width) {
        val a = 298 * (luma[it] - 16) + 128
        val b = u[it] - 128
        val r = v[it] - 128
        rgb((a + 409 * r) shr 8, (a - 100 * b - 208 * r) shr 8, (a + 516 * b) shr 8)
    }

    fun decode(syncEnd: Double, period: Double, frequencyOffset: Double, emit: (IntArray) -> Unit) {
        origin = syncEnd
        scale = period / mode.periodMs
        offset = frequencyOffset
        val starts = mode.scanStartsMs
        when (mode.family) {
            SstvFamily.ROBOT -> {
                if (mode.alternatingChroma) {
                    // Sample inside the separator, avoiding transitions at either end.
                    val separatorStart = starts[0] + mode.channelMs
                    var sum = 0.0
                    for (i in 0..9) sum += at((origin + (separatorStart + 1 + i * .25) * scale).roundToLong())
                    val level = sum / 10 - offset
                    val even = if (abs(level - SstvVis.LEADER_HZ) < 250) !pending else level < SstvVis.LEADER_HZ
                    if (even) {
                        read(y, starts[0])
                        read(v, starts[1], mode.chromaMs)
                        pending = true
                    } else if (pending) {
                        read(odd, starts[0])
                        read(u, starts[1], mode.chromaMs)
                        emit(convert(y))
                        emit(convert(odd))
                        pending = false
                    }
                } else {
                    read(y, starts[0])
                    read(v, starts[1], mode.chromaMs)
                    read(u, starts[2], mode.chromaMs)
                    emit(convert(y))
                }
            }
            SstvFamily.PD -> {
                read(y, starts[0])
                read(v, starts[1])
                read(u, starts[2])
                read(odd, starts[3])
                emit(convert(y))
                emit(convert(odd))
            }
            else -> {
                // Reuse the three planes as R, G, B. Scottie's G and B precede sync.
                for ((i, colour) in mode.colourOrder.withIndex()) {
                    val plane = when (colour) {
                        'R' -> y
                        'G' -> u
                        else -> v
                    }
                    read(plane, starts[i])
                }
                emit(IntArray(width) { rgb(y[it], u[it], v[it]) })
            }
        }
    }
}
