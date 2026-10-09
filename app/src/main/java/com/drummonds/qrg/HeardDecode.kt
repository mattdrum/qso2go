// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

data class HeardDecode(
    val utc: String,
    val text: String,
    val callsign: String?,
    val grid: String?,
    val report: String?,
    val band: String? = null,
    val mode: String? = null,
    val dialMhz: String? = null,
    val js8Speed: String? = null,
)

private val gridPattern = Regex("""^[A-R]{2}\d{2}(?:[A-X]{2})?$""")
private val reportPattern = Regex("""^(?:R?[+-]\d{1,2}|R(?:R)?73|73)$""")
private val callsignPattern = Regex("""^[A-Z0-9/]{3,11}$""")

fun parseHeardDecode(raw: String, utc: String, band: String? = null, mode: String? = null, dialMhz: String? = null): HeardDecode? {
    val text = raw.trim().uppercase()
    if (text.isBlank() || text == "NO DECODE" || text.startsWith("WAV ERROR")) return null
    val words = text.split(Regex("\\s+"))
    val callWords = words.filter { word ->
        callsignPattern.matches(word) && word.any(Char::isDigit) && !gridPattern.matches(word) && !reportPattern.matches(word)
    }
    val callsign = if (mode == "JS8") {
        words.firstOrNull()?.removeSuffix(":")?.takeIf { sender ->
            words.first().endsWith(":") && callsignPattern.matches(sender) && sender.any(Char::isDigit)
        }
    } else if (words.firstOrNull() == "CQ") callWords.firstOrNull() else callWords.getOrNull(1) ?: callWords.firstOrNull()
    val grid = words.firstOrNull { gridPattern.matches(it) }
    val report = words.firstOrNull { reportPattern.matches(it) }
    return HeardDecode(utc, text, callsign, grid, report, band, mode, dialMhz)
}

fun parseJs8AllSpeeds(raw: String, utc: String, band: String, dialMhz: String): List<HeardDecode> =
    raw.lineSequence().mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) return@mapNotNull null
        val speed = line.substring(0, tab)
        if (speed !in listOf("Normal", "Fast", "Turbo", "Slow", "Ultra")) return@mapNotNull null
        parseHeardDecode(line.substring(tab + 1), utc, band, "JS8", dialMhz)?.copy(js8Speed = speed)
    }.toList()

fun historyForContext(entries: List<HeardDecode>, band: String, mode: String): List<HeardDecode> =
    entries.filter { it.band == band && it.mode == mode }

fun decodesForContext(entries: List<HeardDecode>, band: String, mode: String, dialMhz: String): List<HeardDecode> =
    entries.filter { it.band == band && it.mode == mode && it.dialMhz == dialMhz }

fun mergeHeardDecodes(
    existing: List<HeardDecode>,
    incoming: List<HeardDecode>,
    limit: Int = 100,
): List<HeardDecode> =
    (incoming.asReversed() + existing).distinctBy { it.text to it.js8Speed }.take(limit)
