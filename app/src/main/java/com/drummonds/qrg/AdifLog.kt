// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

data class QsoLogEntry(
    val dateUtc: String,
    val timeUtc: String,
    val callsign: String,
    val band: String,
    val freqMhz: String,
    val mode: String,
    val grid: String?,
    val rstRcvd: String?,
    val decodedText: String,
)

private fun adifField(name: String, value: String?): String =
    value?.takeIf { it.isNotBlank() }?.let { "<$name:${it.length}>$it" }.orEmpty()

fun QsoLogEntry.toAdif(): String = buildString {
    append(adifField("QSO_DATE", dateUtc))
    append(adifField("TIME_ON", timeUtc.replace(":", "")))
    append(adifField("CALL", callsign))
    append(adifField("BAND", band))
    append(adifField("FREQ", freqMhz))
    append(adifField("MODE", mode))
    append(adifField("GRIDSQUARE", grid))
    append(adifField("RST_RCVD", rstRcvd))
    append(adifField("COMMENT", decodedText))
    append("<EOR>")
}

fun qsoFromHeard(heard: HeardDecode, band: String, dialMhz: String, dateUtc: String, mode: String = "FT8"): QsoLogEntry? {
    val callsign = heard.callsign ?: return null
    return QsoLogEntry(
        dateUtc = dateUtc,
        timeUtc = heard.utc,
        callsign = callsign,
        band = band,
        freqMhz = dialMhz,
        mode = mode,
        grid = heard.grid,
        // A message report describes someone else's reception, not ours.
        rstRcvd = null,
        decodedText = heard.text,
    )
}
