// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.abs

data class ModeSuggestion(val mode: String, val label: String, val dialHz: Long)

fun suggestMode(dialHz: Long, currentMode: String): ModeSuggestion? {
    // On a shared dial keep the current mode if it is already a match.
    val nearest = spotsNear(dialHz).minWithOrNull(compareBy<DecodeTune>(
        { minOf(abs(it.dialHz - dialHz), abs((it.signalHz ?: it.dialHz) - dialHz)) },
        { !it.mode.equals(currentMode, ignoreCase = true) },
    )) ?: return null
    if (nearest.mode.equals(currentMode, ignoreCase = true)) return null
    return ModeSuggestion(nearest.mode, nearest.label, nearest.dialHz)
}
