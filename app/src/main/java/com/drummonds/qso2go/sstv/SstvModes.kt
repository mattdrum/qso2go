// SPDX-License-Identifier: GPL-3.0-or-later AND 0BSD
// Based on the design of Robot36 (https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl), 0BSD:
// FM demodulation, sync-pulse grouping, VIS detection and the mode tables follow Robot36.
// Copyright 2024 Ahmet Inan <xdsopl@gmail.com> (Robot36); Kotlin implementation (c) QSO2Go contributors.
package com.drummonds.qso2go.sstv

import kotlin.math.abs
import kotlin.math.roundToInt

/** Shared line conventions for the decoder and a future encoder.
 * [pulse] groups similar sync widths for detection. Use [syncMs] for the actual duration.
 * [separatorMs] separates channels, [gapMs] follows a Robot chroma separator.
 */
enum class SstvFamily(
    val pulse: Int, val syncMs: Double, val porchMs: Double,
    val separatorMs: Double = 0.0, val gapMs: Double = 0.0,
) {
    ROBOT(9, 9.0, 3.0, 4.5, 1.5),
    MARTIN(5, 4.862, .572, .572),
    SCOTTIE(9, 9.0, 1.5, 1.5),
    PD(20, 20.0, 2.08),
    WRAASE(5, 5.5225, .5)
}

/** A line (a row pair for PD) shared by the decoder and any future encoder.
 * [colourOrder] uses Y for luma, V for Cr and U for Cb. Robot 36 alternates
 * YV and YU starting with YV. Robot uses black before V and white before U
 * for the separator, then a 1900 Hz gap (black for Robot 72's second gap).
 * PD shares chroma between its two Y scans.
 * Martin ends with a separator. Scottie starts with a separator, places sync
 * and porch before red, and sends an extra sync before the very first line.
 */
class SstvModeSpec internal constructor(
    val info: SstvModeInfo, val family: SstvFamily, val channelMs: Double,
    val alternatingChroma: Boolean = false,
) {
    val syncMs = family.syncMs
    val porchMs = family.porchMs
    val separatorMs = family.separatorMs
    val gapMs = family.gapMs
    val colourOrder = when (family) {
        SstvFamily.ROBOT -> if (alternatingChroma) "YV" else "YVU"
        SstvFamily.MARTIN, SstvFamily.SCOTTIE -> "GBR"
        SstvFamily.PD -> "YVUY"
        SstvFamily.WRAASE -> "RGB"
    }
    val oddColourOrder = if (alternatingChroma) "YU" else colourOrder
    val chromaMs = if (family == SstvFamily.ROBOT) channelMs / 2 else channelMs
    val periodMs = when (family) {
        SstvFamily.ROBOT -> syncMs + porchMs + channelMs +
            (colourOrder.length - 1) * (separatorMs + gapMs + chromaMs)
        SstvFamily.MARTIN -> syncMs + porchMs + 3 * separatorMs + 3 * channelMs
        SstvFamily.SCOTTIE -> syncMs + 3 * (separatorMs + channelMs)
        SstvFamily.PD -> syncMs + porchMs + 4 * channelMs
        SstvFamily.WRAASE -> syncMs + porchMs + 3 * channelMs
    }

    /** Scan starts in [colourOrder], in ms relative to the trailing edge of regular sync. */
    val scanStartsMs: List<Double> = List(colourOrder.length) { i ->
        when (family) {
            SstvFamily.ROBOT -> if (i == 0) porchMs else
                porchMs + channelMs + i * (separatorMs + gapMs) + (i - 1) * chromaMs
            SstvFamily.SCOTTIE -> when (i) {
                0 -> -syncMs - separatorMs - 2 * channelMs
                1 -> -syncMs - channelMs
                else -> porchMs
            }
            else -> porchMs + i * separatorMs + i * channelMs
        }
    }

    /** From the end of the initial sync to the end of the first regular sync. */
    val firstOffsetMs = if (family == SstvFamily.SCOTTIE) syncMs + 2 * (separatorMs + channelMs) else 0.0
    /** End of the line relative to the trailing edge of its regular sync. */
    val endMs = if (family == SstvFamily.SCOTTIE) channelMs + porchMs else periodMs - syncMs
}

/** Mode registry shared by the decoder and any future encoder. */
object SstvModes {
    val all: List<SstvModeSpec> = listOf(
        SstvModeSpec(SstvModeInfo("Robot 36", 8, 320, 240), SstvFamily.ROBOT, 88.0, alternatingChroma = true),
        SstvModeSpec(SstvModeInfo("Robot 72", 12, 320, 240), SstvFamily.ROBOT, 138.0),
        SstvModeSpec(SstvModeInfo("Martin 1", 44, 320, 256), SstvFamily.MARTIN, 146.432),
        SstvModeSpec(SstvModeInfo("Martin 2", 40, 320, 256), SstvFamily.MARTIN, 73.216),
        SstvModeSpec(SstvModeInfo("Scottie 1", 60, 320, 256), SstvFamily.SCOTTIE, 138.240),
        SstvModeSpec(SstvModeInfo("Scottie 2", 56, 320, 256), SstvFamily.SCOTTIE, 88.064),
        SstvModeSpec(SstvModeInfo("Scottie DX", 76, 320, 256), SstvFamily.SCOTTIE, 345.6),
        SstvModeSpec(SstvModeInfo("PD 50", 93, 320, 256), SstvFamily.PD, 91.52),
        SstvModeSpec(SstvModeInfo("PD 90", 99, 320, 256), SstvFamily.PD, 170.24),
        SstvModeSpec(SstvModeInfo("PD 120", 95, 640, 496), SstvFamily.PD, 121.6),
        SstvModeSpec(SstvModeInfo("PD 160", 98, 512, 400), SstvFamily.PD, 195.584),
        SstvModeSpec(SstvModeInfo("PD 180", 96, 640, 496), SstvFamily.PD, 183.04),
        SstvModeSpec(SstvModeInfo("PD 240", 97, 640, 496), SstvFamily.PD, 244.48),
        SstvModeSpec(SstvModeInfo("PD 290", 94, 800, 616), SstvFamily.PD, 228.8),
        SstvModeSpec(SstvModeInfo("Wraase SC2-180", 55, 320, 256), SstvFamily.WRAASE, 235.0)
    )

    fun byVis(code: Int): SstvModeSpec? = all.firstOrNull { it.info.visCode == code }
    fun byName(name: String): SstvModeSpec? = all.firstOrNull { it.info.name == name }
}

/** Tone frequencies in Hz and VIS framing shared by the decoder and any future encoder. */
object SstvVis {
    const val SYNC_HZ = 1200.0
    const val BLACK_HZ = 1500.0
    const val WHITE_HZ = 2300.0
    const val LEADER_HZ = 1900.0
    const val ONE_HZ = 1100.0
    const val ZERO_HZ = 1300.0
    const val LEADER_MS = 300.0
    const val BREAK_MS = 10.0
    const val BIT_MS = 30.0
    const val BIT_COUNT = 10
    const val FRAME_MS = BIT_COUNT * BIT_MS

    fun parityBit(code: Int): Int {
        require(code in 0..127)
        return code.countOneBits() % 2
    }

    /** Start, seven data bits (least significant first), even parity and stop, in Hz. */
    fun bits(code: Int): DoubleArray {
        val data = code or (parityBit(code) shl 7)
        return DoubleArray(BIT_COUNT) { i ->
            when {
                i == 0 || i == BIT_COUNT - 1 -> SYNC_HZ
                data and (1 shl (i - 1)) != 0 -> ONE_HZ
                else -> ZERO_HZ
            }
        }
    }

    /** Accept bias-corrected tones within 50 Hz. Return null for invalid framing or parity. */
    fun decode(frequencies: DoubleArray): Int? {
        if (frequencies.size != BIT_COUNT) return null
        var data = 0
        for ((i, hz) in frequencies.withIndex()) {
            if (!hz.isFinite()) return null
            if (i == 0 || i == BIT_COUNT - 1) {
                if (abs(hz - SYNC_HZ) > 50) return null
            } else if (abs(hz - ONE_HZ) <= 50) {
                data = data or (1 shl (i - 1))
            } else if (abs(hz - ZERO_HZ) > 50) return null
        }
        val code = data and 127
        return code.takeIf { parityBit(it) == data shr 7 }
    }

    fun frequencyToLevel(hz: Double): Int =
        ((hz - BLACK_HZ) * (255.0 / (WHITE_HZ - BLACK_HZ))).roundToInt().coerceIn(0, 255)

    fun levelToFrequency(level: Double): Double =
        BLACK_HZ + (WHITE_HZ - BLACK_HZ) * level.coerceIn(0.0, 255.0) / 255

    fun levelToFrequency(level: Int): Double = levelToFrequency(level.toDouble())
}
