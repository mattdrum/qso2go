// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import java.util.Locale

const val CW_PITCH_HZ = 600
const val SSB_LOW_HZ = 300

/** Width is the selected sideband for SSB, full channel width otherwise. */
enum class ListenMode(
    val label: String,
    val defaultBandwidthHz: Int,
    val deviationHz: Int = 0,
    val audioLimitHz: Int = 0,
) {
    USB("USB", 2700),
    LSB("LSB", 2700),
    AM("AM", 9000),
    NFM("NFM", 12500, 5000, 3000),
    WFM("WFM", 180000, 75000, 15000),
    CW("CW", 500),
}

enum class ListenSourceKind { MIC, KIWI, USB_IQ }

data class KiwiTune(val mod: String, val lowCut: Int, val highCut: Int) {
    fun command(freqKhz: Double): String =
        String.format(Locale.US, "SET mod=%s low_cut=%d high_cut=%d freq=%.3f", mod, lowCut, highCut, freqKhz)
}

fun kiwiTune(mode: ListenMode, widthHz: Int = mode.defaultBandwidthHz): KiwiTune? = when (mode) {
    ListenMode.USB -> KiwiTune("usb", SSB_LOW_HZ, SSB_LOW_HZ + widthHz)
    ListenMode.LSB -> KiwiTune("lsb", -SSB_LOW_HZ - widthHz, -SSB_LOW_HZ)
    ListenMode.AM -> KiwiTune("am", -widthHz / 2, widthHz / 2)
    ListenMode.NFM -> KiwiTune("nbfm", -4000, 4000)
    ListenMode.WFM -> null
    ListenMode.CW -> KiwiTune("cw", CW_PITCH_HZ - widthHz / 2, CW_PITCH_HZ + widthHz / 2)
}

fun requiresDecodersPaused(mode: ListenMode) = mode != ListenMode.USB

fun availableOn(source: ListenSourceKind, mode: ListenMode): Boolean = when (source) {
    ListenSourceKind.MIC -> mode == ListenMode.USB || mode == ListenMode.CW
    ListenSourceKind.KIWI -> kiwiTune(mode) != null
    ListenSourceKind.USB_IQ -> true
}
