// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class SetupProblem { NoSource, UsbMissing, NoInternet, BadDial, BadBandMode, ReceiverUnavailable }

data class ReceiveSetupInput(
    val source: String,
    val online: Boolean,
    val dial: String,
    val band: String,
    val mode: String,
    val selectedHost: String, // Empty selects a receiver automatically.
    val listings: List<KiwiListing>,
    val usbStart: UsbStartState = UsbStartState.Missing,
)

object ReceiveSetup {
    fun problem(i: ReceiveSetupInput): SetupProblem? {
        val onlineSdr = i.source == SourcePolicy.ONLINE_SDR
        when (i.source) {
            SourcePolicy.USB_SDR -> if (!i.usbStart.enabled) return SetupProblem.UsbMissing
            SourcePolicy.MIC, SourcePolicy.ONLINE_SDR -> Unit
            else -> return SetupProblem.NoSource
        }
        if (onlineSdr && !i.online) return SetupProblem.NoInternet
        if (parseFrequency(i.dial) == null) return SetupProblem.BadDial
        if (i.band.isBlank() || i.band !in bands() || i.mode !in modesOn(i.band)) {
            return SetupProblem.BadBandMode
        }
        if (onlineSdr && i.selectedHost.isNotEmpty() && i.listings.isNotEmpty() &&
            i.listings.none { it.host == i.selectedHost && it.open }
        ) {
            return SetupProblem.ReceiverUnavailable
        }
        return null
    }
}
