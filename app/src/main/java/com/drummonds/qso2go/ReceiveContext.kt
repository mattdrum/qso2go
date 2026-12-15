// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** Immutable tuning snapshot saved when an audio slot starts, not on completion. */
data class ReceiveContext(
    val band: String,
    val mode: String,
    val dialMhz: String,
    val utc: String,
    val js8Speed: String = "Normal",
) {
    fun parse(text: String): List<HeardDecode> = text.lineSequence().mapNotNull {
        parseHeardDecode(it, utc, band, mode, dialMhz)
    }.toList()
}

/** Returns the waterfall height in dp, or 0 to fill the available height. */
fun waterfallHeightDp(expanded: Boolean, landscape: Boolean): Int = when {
    landscape -> 0
    !expanded -> 56
    else -> 160
}

internal fun isFtMode(mode: String?): Boolean = mode == "FT8" || mode == "FT4"

fun supportsWidebandReceive(mode: String): Boolean = isFtMode(mode) || mode == "JS8"

fun supportsTextReceive(mode: String): Boolean = mode == "CW" || mode == "PSK31"

fun supportsSstvReceive(mode: String) = mode == "SSTV"

fun modeFamily(mode: String): String = when {
    supportsSstvReceive(mode) -> "Image"
    isFtMode(mode) -> "WSJT-X"
    mode == "PSK31" -> "PSK/keyboard"
    else -> mode
}

fun micDecodes(mode: String?): Boolean =
    mode != null && (supportsWidebandReceive(mode) || supportsTextReceive(mode) || supportsSstvReceive(mode))

fun js8SpeedCode(name: String): Int = when (name) {
    "Fast" -> 1
    "Turbo" -> 2
    "Slow" -> 4
    "Ultra" -> 8
    else -> 0
}

fun js8PeriodMs(name: String): Long = when (js8SpeedCode(name)) {
    1 -> 10_000
    2 -> 6_000
    4 -> 30_000
    8 -> 4_000
    else -> 15_000
}

fun js8SlotSamples(name: String): Int = (js8PeriodMs(name) / 1000L * 12_000L).toInt()

fun decodeReceivedWav(path: String, context: ReceiveContext): String = when (context.mode) {
    "FT8" -> Ft8Bridge.decodeWav(path)
    "FT4" -> Ft4Bridge.decodeWav(path)
    "JS8" -> Js8Bridge.decodeWav(path, js8SpeedCode(context.js8Speed))
    else -> "no decode"
}
