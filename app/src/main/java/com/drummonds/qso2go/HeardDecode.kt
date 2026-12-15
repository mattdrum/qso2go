// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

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
    val utcDate: String? = null,
    val snrDb: Int? = null,
    val dtSec: Double? = null,
    val audioHz: Int? = null,
)

private val gridPattern = Regex("""^[A-R]{2}\d{2}(?:[A-X]{2})?$""")
private val reportPattern = Regex("""^(?:R?[+-]\d{1,2}|R(?:R)?73|73)$""")
private val callsignPattern = Regex("""^[A-Z0-9/]{3,11}$""")

internal fun looksLikeCallsign(word: String): Boolean =
    callsignPattern.matches(word) && word.any(Char::isDigit) && !gridPattern.matches(word) && !reportPattern.matches(word)

fun parseHeardDecode(raw: String, utc: String, band: String? = null, mode: String? = null, dialMhz: String? = null): HeardDecode? {
    val text = raw.trim().uppercase()
    if (text.isBlank() || text == "NO DECODE" || text.startsWith("WAV ERROR")) return null
    val words = text.split(Regex("\\s+"))
    val callWords = words.filter(::looksLikeCallsign)
    val callsign = if (mode == "JS8") {
        words.firstOrNull()?.removeSuffix(":")?.takeIf { sender ->
            words.first().endsWith(":") && callsignPattern.matches(sender) && sender.any(Char::isDigit)
        }
    } else if (words.firstOrNull() == "CQ") callWords.firstOrNull() else callWords.getOrNull(1) ?: callWords.firstOrNull()
    val grid = words.firstOrNull { it != "RR73" && gridPattern.matches(it) }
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

internal data class HeardLists(
    val history: List<HeardDecode>,
    val session: List<HeardDecode> = emptyList(),
) {
    fun receive(incoming: List<HeardDecode>, limit: Int) = HeardLists(
        history = mergeHeardDecodes(history, incoming, limit),
        session = mergeHeardDecodes(session, incoming, limit),
    )
}

fun mergeHeardDecodes(
    existing: List<HeardDecode>,
    incoming: List<HeardDecode>,
    limit: Int = 100,
): List<HeardDecode> {
    val combined = incoming.asReversed() + existing
    val result = mutableListOf<HeardDecode>()
    for (row in combined) {
        val duplicateIndex = result.indexOfFirst { isMergeDuplicate(row, it) }
        if (duplicateIndex < 0) {
            result += row
        } else if (row.mode == "JS8" && row.utcDate != null &&
            utcSecondsApart(row.utc, result[duplicateIndex].utc) > 0 &&
            row.utc < result[duplicateIndex].utc) {
            result[duplicateIndex] = result[duplicateIndex].copy(utc = row.utc)
        }
    }
    return result.sortedWith(compareByDescending<HeardDecode> { it.utcDate ?: "" }.thenByDescending { it.utc }).take(limit)
}

internal fun isMergeDuplicate(row: HeardDecode, prior: HeardDecode): Boolean =
    row.mode?.let(::supportsTextReceive) != true && prior.text == row.text && prior.js8Speed == row.js8Speed &&
        prior.band == row.band && prior.mode == row.mode && prior.dialMhz == row.dialMhz &&
        (row.mode != "JS8" || (row.utcDate != null && prior.utcDate == row.utcDate &&
            utcSecondsApart(prior.utc, row.utc) < when (row.js8Speed) {
                "Slow" -> 60
                "Normal" -> 30
                "Fast" -> 20
                "Turbo" -> 12
                "Ultra" -> 8
                else -> 0
            }))

private fun utcSecondsApart(a: String, b: String): Int {
    val first = runCatching { java.time.LocalTime.parse(a) }.getOrNull() ?: return Int.MAX_VALUE
    val second = runCatching { java.time.LocalTime.parse(b) }.getOrNull() ?: return Int.MAX_VALUE
    return kotlin.math.abs(first.toSecondOfDay() - second.toSecondOfDay())
}
