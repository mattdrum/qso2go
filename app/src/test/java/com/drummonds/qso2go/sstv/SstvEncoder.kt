// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

import kotlin.math.*

// JL Barber, Proposal for SSTV Mode Specifications, pp. on Scottie/Martin/Robot/PD
// https://www.classicsstv.com/downloads/daytonpaper.pdf
// Scan times (ms) agree with Robot36. Barber numbers PD rows from 1, so his
// first "odd" Y is array row 0 (PaulDon's even Y).
// Share the timing table but keep the line layout independent of ScanLine.
internal enum class Format(val title: String) {
    R36("Robot 36"), R72("Robot 72"),
    M1("Martin 1"), M2("Martin 2"),
    S1("Scottie 1"), S2("Scottie 2"), SDX("Scottie DX"),
    PD50("PD 50"), PD90("PD 90"), PD120("PD 120"), PD160("PD 160"),
    PD180("PD 180"), PD240("PD 240"), PD290("PD 290"),
    WRAASE("Wraase SC2-180");

    val spec = checkNotNull(SstvModes.byName(title))
    val info = spec.info
    val vis = checkNotNull(info.visCode)
    val w = info.width
    val h = info.height
    val scan = spec.channelMs
    val lineMs = spec.periodMs
}

internal class SstvEncoder(private val mode: Format, private val sampleRate: Int = 12000,
                           private val clockSkew: Double = 1.0) {
    private val spec = mode.spec
    private var phase = 0.0
    private var position = 0.0
    private var index = 0
    private lateinit var pcm: ShortArray

    // Round cumulative boundaries, never individual pixels.
    private fun tone(ms: Double, hz: Double = SstvVis.BLACK_HZ) {
        position += ms * sampleRate * clockSkew / 1000
        val end = position.roundToInt()
        val step = 2 * PI * hz / sampleRate
        while (index < end) {
            pcm[index++] = (20000 * sin(phase)).roundToInt().toShort()
            phase += step
            if (phase >= 2 * PI) phase -= 2 * PI
        }
    }

    private fun header() = with(SstvVis) {
        tone(LEADER_MS, LEADER_HZ)
        tone(BREAK_MS, SYNC_HZ)
        tone(LEADER_MS, LEADER_HZ)
        for (hz in bits(mode.vis)) tone(BIT_MS, hz)
    }

    fun encode(image: IntArray = SstvTestImage.pixels, w: Int = SstvTestImage.width,
               h: Int = SstvTestImage.height, leadingMs: Double = 0.0, trailingMs: Double = 0.0,
               vis: Boolean = true, headerOnly: Boolean = false): ShortArray {
        val pd = spec.family == SstvFamily.PD
        val rows = if (headerOnly) 0 else mode.h / if (pd) 2 else 1
        val headerMs = 2 * SstvVis.LEADER_MS + SstvVis.BREAK_MS + SstvVis.FRAME_MS
        val duration = leadingMs + trailingMs + headerMs + spec.syncMs + mode.lineMs * rows
        pcm = ShortArray(ceil(duration * clockSkew * sampleRate / 1000).toInt())
        phase = 0.0
        position = leadingMs * sampleRate * clockSkew / 1000
        index = position.roundToInt()
        if (vis) header()
        if (headerOnly) return pcm.copyOf(index)
        if (spec.family == SstvFamily.SCOTTIE) tone(spec.syncMs, SstvVis.SYNC_HZ)
        fun component(x: Int, y: Int, ch: Char): Double {
            val p = image[y * h / mode.h * w + x * w / mode.w]
            val r = p shr 16 and 255
            val g = p shr 8 and 255
            val b = p and 255
            return when (ch) {
                'R' -> r.toDouble()
                'G' -> g.toDouble()
                'B' -> b.toDouble()
                'Y' -> 16 + .257 * r + .504 * g + .098 * b
                'V' -> 128 + .439 * r - .368 * g - .071 * b
                else -> 128 - .148 * r - .291 * g + .439 * b
            }
        }
        fun scan(y: Int, ch: Char, ms: Double = mode.scan) {
            for (x in 0 until mode.w) {
                var value = component(x, y, ch)
                if (pd && ch != 'Y') value = (value + component(x, y + 1, ch)) / 2
                tone(ms / mode.w, SstvVis.levelToFrequency(value))
            }
        }
        for (y in 0 until mode.h step if (pd) 2 else 1) {
            when (mode) {
                Format.R36, Format.R72 -> {
                    tone(spec.syncMs, SstvVis.SYNC_HZ)
                    tone(spec.porchMs)
                    scan(y, 'Y')
                    val even = mode == Format.R72 || y % 2 == 0
                    tone(spec.separatorMs, if (even) SstvVis.BLACK_HZ else SstvVis.WHITE_HZ)
                    tone(spec.gapMs, SstvVis.LEADER_HZ)
                    scan(y, if (even) 'V' else 'U', spec.chromaMs)
                    if (mode == Format.R72) {
                        tone(spec.separatorMs, SstvVis.WHITE_HZ)
                        tone(spec.gapMs)
                        scan(y, 'U', spec.chromaMs)
                    }
                }
                Format.M1, Format.M2 -> {
                    tone(spec.syncMs, SstvVis.SYNC_HZ)
                    tone(spec.porchMs)
                    for (ch in "GBR") {
                        scan(y, ch)
                        tone(spec.separatorMs)
                    }
                }
                Format.S1, Format.S2, Format.SDX -> {
                    tone(spec.separatorMs)
                    scan(y, 'G')
                    tone(spec.separatorMs)
                    scan(y, 'B')
                    tone(spec.syncMs, SstvVis.SYNC_HZ)
                    tone(spec.porchMs)
                    scan(y, 'R')
                }
                Format.WRAASE -> {
                    tone(spec.syncMs, SstvVis.SYNC_HZ)
                    tone(spec.porchMs)
                    for (ch in "RGB") scan(y, ch)
                }
                else -> {
                    tone(spec.syncMs, SstvVis.SYNC_HZ)
                    tone(spec.porchMs)
                    for (ch in "YVU") scan(y, ch)
                    scan(y + 1, 'Y')
                }
            }
        }
        return pcm.copyOf(index + (trailingMs * sampleRate * clockSkew / 1000).roundToInt())
    }
}
