// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import java.util.Base64

private val historyBase64 = Base64.getUrlEncoder().withoutPadding()
private val historyDecoder = Base64.getUrlDecoder()

private fun historyField(value: String?): String = historyBase64.encodeToString((value ?: "").toByteArray())
private fun readHistoryField(value: String): String? {
    val text = try {
        String(historyDecoder.decode(value))
    } catch (_: IllegalArgumentException) {
        return null
    }
    return text.ifBlank { null }
}

fun encodeHeardHistory(entries: List<HeardDecode>, limit: Int = 500): String =
    entries.take(limit).joinToString("\n") { entry ->
        listOf(entry.utc, entry.text, entry.callsign, entry.grid, entry.report)
            .joinToString("\t") { historyField(it) }
    }

fun decodeHeardHistory(stored: String): List<HeardDecode> = stored.lineSequence().mapNotNull { line ->
    val fields = line.split('\t')
    if (fields.size != 5) return@mapNotNull null
    val utc = readHistoryField(fields[0]) ?: return@mapNotNull null
    val text = readHistoryField(fields[1]) ?: return@mapNotNull null
    HeardDecode(utc, text, readHistoryField(fields[2]), readHistoryField(fields[3]), readHistoryField(fields[4]))
}.toList()
