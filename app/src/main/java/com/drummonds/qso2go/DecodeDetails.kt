// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

fun attachFt8Details(decodes: List<HeardDecode>, rawText: String, details: String): List<HeardDecode> {
    if (decodes.isEmpty() || details.isBlank()) return decodes
    val messages = rawText.lineSequence().filter(String::isNotBlank).map { it.trim().uppercase() }.toList()
    val measurements = details.trimEnd('\r', '\n').lines()
    if (messages.size != measurements.size) return decodes

    val byMessage = messages.zip(measurements).groupBy({ it.first }, { it.second })
        .mapValues { (_, lines) -> ArrayDeque(lines) }
    return decodes.map { decode ->
        if (!isFtMode(decode.mode)) return@map decode
        val fields = byMessage[decode.text]?.removeFirstOrNull()?.split('\t')
        if (fields?.size != 3) return@map decode
        decode.copy(
            snrDb = fields[0].toIntOrNull(),
            dtSec = fields[1].toDoubleOrNull()?.takeIf(Double::isFinite),
            audioHz = fields[2].toIntOrNull(),
        )
    }
}
