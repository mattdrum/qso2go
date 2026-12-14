// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

fun localClock(utc: String, utcDate: String?, zone: ZoneId = ZoneId.systemDefault()): String {
    val shown = localArrival(utc, utcDate, zone) ?: return utc
    val pattern = if (utcDate != null) "MMM d, h:mm:ss a" else "h:mm:ss a"
    return DateTimeFormatter.ofPattern(pattern, java.util.Locale.US).format(shown)
}

private val arrivalClockFormat = DateTimeFormatter.ofPattern("HHmmss", java.util.Locale.ROOT)

internal fun receiveClock(utc: String, utcDate: String?, zone: ZoneId = ZoneId.systemDefault()): String? =
    localArrival(utc, utcDate, zone)?.format(arrivalClockFormat)

private fun localArrival(utc: String, utcDate: String?, zone: ZoneId): java.time.ZonedDateTime? {
    val time = runCatching { LocalTime.parse(utc) }.getOrNull() ?: return null
    val date = utcDate?.let { runCatching { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull() }
        ?: LocalDate.now(ZoneOffset.UTC)
    return date.atTime(time).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
}

internal fun utcAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))
internal fun utcDateAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))

private val localStatusClockFormat = DateTimeFormatter.ofPattern("HH:mm:ss zzz", Locale.US)
private val utcStatusClockFormat = DateTimeFormatter.ofPattern("HH:mm:ss 'UTC'", Locale.US)
    .withZone(ZoneOffset.UTC)

internal fun clockLabel(epochMs: Long, local: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    val formatter = if (local) localStatusClockFormat.withZone(zone) else utcStatusClockFormat
    return formatter.format(Instant.ofEpochMilli(epochMs))
}

internal fun decodeClock(utc: String, utcDate: String?, local: Boolean, zone: ZoneId = ZoneId.systemDefault()): String =
    (if (local) receiveClock(utc, utcDate, zone) else null) ?: utc.replace(":", "")
