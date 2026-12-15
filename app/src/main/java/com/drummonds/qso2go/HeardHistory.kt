// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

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
        listOf(
            entry.utc, entry.text, entry.callsign, entry.grid, entry.report,
            entry.band, entry.mode, entry.dialMhz, entry.js8Speed, entry.utcDate,
            entry.snrDb?.toString(), entry.dtSec?.toString(), entry.audioHz?.toString(),
        ).joinToString("\t") { historyField(it) }
    }

fun decodeHeardHistory(stored: String): List<HeardDecode> = stored.lineSequence().mapNotNull { line ->
    val fields = line.split('\t')
    if (fields.size !in listOf(5, 8, 9, 10, 13)) return@mapNotNull null
    val utc = readHistoryField(fields[0]) ?: return@mapNotNull null
    val text = readHistoryField(fields[1]) ?: return@mapNotNull null
    HeardDecode(
        utc, text, readHistoryField(fields[2]),
        readHistoryField(fields[3])?.takeUnless { it.equals("RR73", ignoreCase = true) },
        readHistoryField(fields[4]),
        fields.getOrNull(5)?.let(::readHistoryField),
        fields.getOrNull(6)?.let(::readHistoryField),
        fields.getOrNull(7)?.let(::readHistoryField),
        fields.getOrNull(8)?.let(::readHistoryField),
        fields.getOrNull(9)?.let(::readHistoryField),
        fields.getOrNull(10)?.let(::readHistoryField)?.toIntOrNull(),
        fields.getOrNull(11)?.let(::readHistoryField)?.toDoubleOrNull()?.takeIf(Double::isFinite),
        fields.getOrNull(12)?.let(::readHistoryField)?.toIntOrNull(),
    )
}.toList()
