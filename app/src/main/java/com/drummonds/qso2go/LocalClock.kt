// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

fun localClock(utc: String, utcDate: String?, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = runCatching { LocalTime.parse(utc) }.getOrNull() ?: return utc
    val date = utcDate?.let { runCatching { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull() }
        ?: LocalDate.now(ZoneOffset.UTC)
    val shown = date.atTime(time).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
    val pattern = if (utcDate != null) "MMM d, h:mm:ss a" else "h:mm:ss a"
    return DateTimeFormatter.ofPattern(pattern, java.util.Locale.US).format(shown)
}

internal fun utcAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))
internal fun utcDateAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))
