// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

/** Immutable tuning snapshot saved when an audio slot starts, not on completion. */
data class ReceiveContext(val band: String, val mode: String, val dialMhz: String, val utc: String) {
    fun parse(text: String): List<HeardDecode> = text.lineSequence().mapNotNull {
        parseHeardDecode(it, utc, band, mode, dialMhz)
    }.toList()
}

fun supportsWidebandReceive(mode: String): Boolean = mode == "FT8" || mode == "JS8"

fun decodeReceivedWav(path: String, context: ReceiveContext): String = when (context.mode) {
    "FT8" -> Ft8Bridge.decodeWav(path)
    "JS8" -> Js8Bridge.decodeWav(path)
    else -> "no decode"
}
