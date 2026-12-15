// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class SetupProblem { NoSource, NoInternet, BadDial, BadBandMode, ReceiverUnavailable }

data class ReceiveSetupInput(
    val source: String,
    val online: Boolean,
    val dial: String,
    val band: String,
    val mode: String,
    val selectedHost: String, // Empty selects a receiver automatically.
    val listings: List<KiwiListing>,
)

object ReceiveSetup {
    fun problem(i: ReceiveSetupInput): SetupProblem? {
        val isSdr = i.source == SourcePolicy.ONLINE_SDR
        if (!isSdr && i.source != SourcePolicy.MIC) return SetupProblem.NoSource
        if (isSdr && !i.online) return SetupProblem.NoInternet
        if (parseFrequency(i.dial) == null) return SetupProblem.BadDial
        if (i.band.isBlank() || i.band !in bands() || i.mode !in modesOn(i.band)) {
            return SetupProblem.BadBandMode
        }
        if (isSdr && i.selectedHost.isNotEmpty() && i.listings.isNotEmpty() &&
            i.listings.none { it.host == i.selectedHost && it.open }
        ) {
            return SetupProblem.ReceiverUnavailable
        }
        return null
    }
}
