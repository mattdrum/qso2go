// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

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
    append(adifField("MODE", if (mode == "FT4") "MFSK" else mode))
    if (mode == "FT4") append(adifField("SUBMODE", "FT4"))
    append(adifField("GRIDSQUARE", grid))
    append(adifField("RST_RCVD", rstRcvd))
    append(adifField("COMMENT", decodedText))
    // Present only for entries whose UTC contact date/time and optional grid
    // were entered by the operator rather than copied from a decode.
    append(adifField("APP_QSO2GO_MANUAL_UTC", "Y"))
    append("<EOR>")
}

fun splitAdifRecords(stored: String): List<String> {
    val records = mutableListOf<String>()
    var start = 0
    var at = 0
    while (at < stored.length) {
        while (at < stored.length && stored[at].isWhitespace()) at++
        if (at == stored.length) break
        if (stored[at] != '<') break
        val end = stored.indexOf('>', at + 1)
        if (end < 0) break
        val header = stored.substring(at + 1, end)
        if (header.equals("EOR", ignoreCase = true)) {
            stored.substring(start, at).takeIf { it.isNotBlank() }?.let(records::add)
            at = end + 1
            start = at
            continue
        }
        val fields = header.split(':')
        if (fields.size !in 2..3) break
        val length = fields[1].toIntOrNull() ?: break
        if (length < 0 || length > stored.length - end - 1) break
        at = end + 1 + length
    }
    stored.substring(start).takeIf { it.isNotBlank() }?.let(records::add)
    return records
}

fun parseAdifFields(record: String): LinkedHashMap<String, String> {
    val fields = linkedMapOf<String, String>()
    var at = 0
    while (at < record.length) {
        while (at < record.length && record[at].isWhitespace()) at++
        if (at == record.length || record[at] != '<') break
        val end = record.indexOf('>', at + 1)
        if (end < 0) break
        val header = record.substring(at + 1, end).split(':')
        if (header.size !in 2..3) break
        val length = header[1].toIntOrNull() ?: break
        val valueStart = end + 1
        if (length < 0 || length > record.length - valueStart) break
        at = valueStart + length
        fields[header[0].uppercase()] = record.substring(valueStart, at)
    }
    return fields
}

internal fun adifDisplayMode(fields: Map<String, String>): String? {
    val mode = fields["MODE"]?.trim()
    return if (mode.equals("MFSK", ignoreCase = true) &&
        fields["SUBMODE"]?.trim().equals("FT4", ignoreCase = true)
    ) "FT4" else mode
}

fun buildAdifRecord(fields: Map<String, String>): String = buildString {
    fields.forEach { (name, value) -> append(adifField(name, value)) }
    append("<EOR>")
}

fun adifExportFile(records: List<String>, programVersion: String, nowUtc: String): String = buildString {
    appendLine("QSO2Go ADIF export")
    appendLine(adifField("ADIF_VER", "3.1.4"))
    appendLine(adifField("PROGRAMID", "QSO2Go"))
    val version = adifField("PROGRAMVERSION", programVersion)
    if (version.isNotEmpty()) appendLine(version)
    appendLine(adifField("CREATED_TIMESTAMP", nowUtc))
    appendLine("<EOH>")
    records.forEach { record ->
        splitAdifRecords(record).forEach { appendLine(it.trimStart() + "<EOR>") }
    }
}

fun replaceAdifRecord(stored: String, index: Int, newRecord: String): String {
    val records = splitAdifRecords(stored).toMutableList()
    if (index !in records.indices) return stored
    records[index] = splitAdifRecords(newRecord).singleOrNull() ?: return stored
    return records.joinToString(separator = "") { it + "<EOR>" }
}

fun deleteAdifRecord(stored: String, index: Int): String {
    val records = splitAdifRecords(stored).toMutableList()
    if (index !in records.indices) return stored
    records.removeAt(index)
    return records.joinToString(separator = "") { it + "<EOR>" }
}

fun hasAdifManualUtcMarker(record: String): Boolean {
    var at = 0
    var found = false
    while (at < record.length) {
        while (at < record.length && record[at].isWhitespace()) at++
        if (at == record.length) break
        if (record[at] != '<') return false
        val end = record.indexOf('>', at + 1)
        if (end < 0) return false
        val header = record.substring(at + 1, end).split(':')
        if (header.size !in 2..3) return false
        val length = header[1].toIntOrNull() ?: return false
        if (length < 0 || length > record.length - end - 1) return false
        val valueStart = end + 1
        val valueEnd = valueStart + length
        if (header[0].equals("APP_QSO2GO_MANUAL_UTC", ignoreCase = true) &&
            record.substring(valueStart, valueEnd) == "Y") found = true
        at = valueEnd
    }
    return found
}

fun qsoFromHeard(
    heard: HeardDecode, band: String, dialMhz: String, dateUtc: String,
    mode: String = "FT8", timeUtc: String, gridConfirmed: String? = null,
): QsoLogEntry? {
    val callsign = heard.callsign ?: return null
    if (dateUtc.length != 8 || runCatching { java.time.LocalDate.parse(dateUtc, java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }.isFailure) return null
    if (!Regex("\\d{2}:\\d{2}:\\d{2}").matches(timeUtc) || runCatching { java.time.LocalTime.parse(timeUtc) }.isFailure) return null
    val grid = gridConfirmed?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
    if (grid != null && !Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?").matches(grid)) return null
    return QsoLogEntry(
        dateUtc = dateUtc,
        timeUtc = timeUtc,
        callsign = callsign,
        band = band,
        freqMhz = dialMhz,
        mode = mode,
        grid = grid,
        // A message report describes someone else's reception, not ours.
        rstRcvd = null,
        decodedText = if (mode == "JS8") displayHeardText(heard.text, mode) else heard.text,
    )
}
