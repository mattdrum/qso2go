// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

private val words = Regex("\\s+")
private val freeTextWords = Regex("[A-Z0-9_@/<>]+", RegexOption.IGNORE_CASE)
private val nonAddressFields = setOf("CQ", "QRZ", "DE")

private fun callParts(token: String): List<String> =
    token.uppercase().trim('<', '>').split('/')

private fun stationBase(token: String): String? =
    callParts(token.trim()).filter { part ->
        looksLikeCallsign(part) && part.any(Char::isLetter)
    }.maxByOrNull { it.length }

private fun String.matchesStation(base: String?): Boolean =
    base != null && base in callParts(this)

private fun js8Fields(text: String): Pair<String, String>? {
    val sender = text.substringBefore(':')
    if (sender == text || stationBase(sender) == null || sender.any(Char::isWhitespace)) return null
    val recipient = text.substringAfter(':').trimStart().split(words, limit = 2).first()
    // Directed frames can use '>' after the recipient.
    val address = if (recipient.startsWith('<') || recipient.startsWith("@<")) recipient else recipient.substringBefore('>')
    return sender to address.removePrefix("@")
}

internal fun isDirectedToMe(item: HeardDecode, myCall: String): Boolean {
    val base = stationBase(myCall) ?: return false
    val text = item.text.trim()
    return when (item.mode) {
        "FT8", "FT4" -> text.split(words, limit = 2).first().matchesStation(base)
        "JS8" -> js8Fields(text)?.second?.matchesStation(base) == true
        "CW", "PSK31" -> {
            val tokens = freeTextWords.findAll(text).map { it.value }.toList()
            tokens.withIndex().any { (index, token) ->
                token.matchesStation(base) && !tokens.getOrNull(index - 1).equals("DE", ignoreCase = true)
            }
        }
        else -> false
    }
}

internal fun isSentByMe(item: HeardDecode, myCall: String): Boolean =
    senderField(item)?.matchesStation(stationBase(myCall)) == true

private fun senderField(item: HeardDecode): String? {
    val text = item.text.trim()
    return when (item.mode) {
        "FT8", "FT4" -> {
            val fields = text.split(words)
            if (fields.first().uppercase() in nonAddressFields) {
                fields.drop(1).firstOrNull { stationBase(it) != null }
            } else fields.getOrNull(1)
        }
        "JS8" -> js8Fields(text)?.first
        "CW", "PSK31" -> {
            val tokens = freeTextWords.findAll(text).map { it.value }.toList()
            val marker = tokens.indexOfFirst { it.equals("DE", ignoreCase = true) }
            if (marker >= 0) tokens.getOrNull(marker + 1) else null
        }
        else -> null
    }
}

private fun recipientField(item: HeardDecode): String? = when (item.mode) {
    "FT8", "FT4" -> item.text.trim().split(words, limit = 2).first()
    "JS8" -> js8Fields(item.text.trim())?.second
    else -> null
}

internal fun filterToMe(entries: List<HeardDecode>, myCall: String): List<HeardDecode> {
    val directed = entries.filter { isDirectedToMe(it, myCall) }.toSet()
    val correspondents = directed.mapNotNull { senderField(it)?.let(::stationBase) }.toSet()
    return entries.filter { item ->
        item in directed || (isSentByMe(item, myCall) &&
            recipientField(item)?.let { recipient -> callParts(recipient).any { it in correspondents } } == true)
    }
}
