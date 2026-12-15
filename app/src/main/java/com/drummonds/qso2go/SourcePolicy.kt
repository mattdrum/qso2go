// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

object SourcePolicy {
    const val MIC = "Mic"
    const val ONLINE_SDR = "Public SDR" // Stored key for the "Online SDR" label.
    const val USB_SDR = "USB SDR"
    const val USB = "USB audio (unavailable)"
    val all: List<String> = listOf(MIC, ONLINE_SDR, USB_SDR, USB)

    fun defaultSource(saved: String?, online: Boolean): String =
        if (saved != null && isSelectable(saved, online)) saved else MIC

    fun isSelectable(source: String, online: Boolean): Boolean =
        source == MIC || source == USB_SDR || (source == ONLINE_SDR && online)

    fun shouldOfferMicSwitch(source: String, running: Boolean, online: Boolean): Boolean =
        source == ONLINE_SDR && running && !online
}

internal fun shouldKeepScreenOn(receiving: Boolean, setting: Boolean): Boolean =
    receiving && setting

internal fun needsWifiLock(source: String, receiving: Boolean): Boolean =
    receiving && source == SourcePolicy.ONLINE_SDR
