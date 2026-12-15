// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class UsbDemodMode(
    val nativeId: Int, val label: String, val defaultBandwidthHz: Int,
    val minBandwidthHz: Int, val maxBandwidthHz: Int,
) {
    USB(0, "USB", 2700, 500, 4000),
    LSB(1, "LSB", 2700, 500, 4000),
    AM(2, "AM", 8000, 2000, 12000),
    NFM(3, "NFM", 12500, 5000, 25000),
    WFM(4, "WFM", 180000, 50000, 220000),
    CW(5, "CW", 500, 50, 2000),
}

fun clampBandwidth(mode: UsbDemodMode, hz: Int): Int =
    if (hz <= 0) mode.defaultBandwidthHz else hz.coerceIn(mode.minBandwidthHz, mode.maxBandwidthHz)

const val DEFAULT_CW_PITCH_HZ = 600
