// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

data class DxccEntity(
    val name: String,
    val cqZone: Int,
    val ituZone: Int,
    val continent: String,
    val lat: Double,
    val lon: Double,
    val primaryPrefix: String,
)

data class PrefixMatch(val entity: DxccEntity, val lat: Double, val lon: Double, val matched: String)

private val aliasPattern = Regex("^([=]?[A-Z0-9/]+)")
private val coordinatesPattern = Regex("<([^/<>]+)/([^/<>]+)>")
private val portableSuffixes = setOf("P", "M", "MM", "AM", "QRP", "A", "R", "T")

class CtyDat private constructor(
    val entities: List<DxccEntity>,
    private val prefixes: Map<String, PrefixMatch>,
    private val exactCalls: Map<String, PrefixMatch>,
) {
    companion object {
        fun parse(text: String): CtyDat {
            val entities = mutableListOf<DxccEntity>()
            val prefixes = mutableMapOf<String, Pair<PrefixMatch, Boolean>>()
            val exactCalls = mutableMapOf<String, Pair<PrefixMatch, Boolean>>()
            var entity: DxccEntity? = null
            var wae = false
            for (line in text.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val header = trimmed.split(':').map(String::trim)
                if (header.size == 9 && header.last().isEmpty()) {
                    wae = header[7].startsWith('*')
                    entity = DxccEntity(
                        header[0], header[1].toInt(), header[2].toInt(), header[3],
                        header[4].toDouble(), -header[5].toDouble(), header[7].removePrefix("*"),
                    )
                    entities += entity
                    continue
                }
                val current = entity ?: continue
                for (token in trimmed.substringBefore(';').split(',')) {
                    val alias = token.trim().uppercase()
                    val key = aliasPattern.find(alias)?.value ?: continue
                    val coordinates = coordinatesPattern.find(alias)?.groupValues
                    val matched = key.removePrefix("=")
                    val matches = if (key.startsWith('=')) exactCalls else prefixes
                    val existing = matches[matched]
                    if (existing != null && (wae || !existing.second)) continue
                    val lat = coordinates?.get(1)?.trim()?.toDoubleOrNull() ?: current.lat
                    val lon = coordinates?.get(2)?.trim()?.toDoubleOrNull()?.let { -it } ?: current.lon
                    matches[matched] = PrefixMatch(current, lat, lon, matched) to wae
                }
                if (trimmed.endsWith(';')) entity = null
            }
            return CtyDat(entities, prefixes.mapValues { it.value.first }, exactCalls.mapValues { it.value.first })
        }
    }

    fun lookup(call: String): PrefixMatch? {
        val normalized = call.trim().removeSurrounding("<", ">").uppercase()
        exactCalls[normalized]?.let { return it }
        val parts = normalized.split('/').filter(String::isNotEmpty)
        val designators = parts.filterNot { it in portableSuffixes || it.isAreaDigit() }
        val base = designators.maxByOrNull(String::length) ?: return null
        val area = parts.lastOrNull()?.takeIf { it.isAreaDigit() }
        val digit = base.indexOfLast { it in '0'..'9' }
        val candidate = when {
            designators.size > 1 -> designators.minBy { it.length }
            area != null && digit >= 0 -> base.replaceRange(digit, digit + 1, area)
            else -> base
        }
        if (candidate == base) exactCalls[base]?.let { return it }
        for (length in candidate.length downTo 1) {
            prefixes[candidate.take(length)]?.let { return it }
        }
        return null
    }

    private fun String.isAreaDigit() = length == 1 && first() in '0'..'9'
}
