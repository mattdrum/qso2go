// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val decodeWords = Regex("[^A-Z0-9/@]+", RegexOption.IGNORE_CASE)

internal fun decodeAddressedToMe(item: HeardDecode, myCall: String): Boolean {
    if (isAddressedToStation(item, myCall)) return true
    if (myCall.isBlank() || item.mode != "JS8") return false
    val body = item.text.substringAfter(':', "")
    return body.split(decodeWords).any { it.removePrefix("@").equals(myCall, ignoreCase = true) } ||
        item.text.split(decodeWords).any { it.equals("@$myCall", ignoreCase = true) }
}

@Composable
internal fun decodeTint(item: HeardDecode, directed: Boolean): Color {
    val night = LocalNight.current
    return when {
        directed -> if (night) Color(0x66601010) else Color(0x55E5484D)
        item.text.startsWith("CQ ") || " CQ " in item.text ->
            if (night) Color(0x33401818) else Color(0x3332D74B)
        else -> MaterialTheme.colorScheme.surface
    }
}

@Composable
private fun compactTextColor(worked: Boolean = false): Color = when {
    LocalNight.current -> if (worked) Color(0xFFE58A8A) else Color(0xFFFFAAAA)
    worked -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
fun DecodeRowCompact(
    item: HeardDecode,
    myCall: String,
    workedCalls: Set<String>,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val directed = decodeAddressedToMe(item, myCall)
    Row(
        Modifier.fillMaxWidth().background(decodeTint(item, directed))
            .selectDecode(selected, onClick)
            .heightIn(min = 40.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DecodeCompactContent(item, directed, item.callsign?.uppercase() in workedCalls)
    }
}

@Composable
fun DecodeHeader() {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .semantics(mergeDescendants = true) { heading() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        DecodeColumns(
            stringResource(R.string.decode_rx), stringResource(R.string.decode_db),
            stringResource(R.string.decode_dt), stringResource(R.string.decode_hz),
            stringResource(R.string.decode_mode), stringResource(R.string.decode_message),
            color = compactTextColor(),
        )
    }
}

@Composable
internal fun RowScope.DecodeCompactContent(item: HeardDecode, directed: Boolean = false, worked: Boolean = false) {
    val missing = stringResource(R.string.decode_missing)
    val mode = when (item.mode) {
        "JS8" -> stringResource(R.string.decode_js8_mode, item.js8Speed?.firstOrNull()?.toString().orEmpty())
        null -> missing
        else -> item.mode
    }
    DecodeColumns(
        item.utc.replace(":", "").ifBlank { missing },
        item.snrDb?.takeIf { item.mode == "FT8" }?.let { String.format(Locale.ROOT, "%+d", it) } ?: missing,
        item.dtSec?.takeIf { item.mode == "FT8" }?.let { String.format(Locale.ROOT, "%+.1f", it) } ?: missing,
        item.audioHz?.takeIf { item.mode == "FT8" }?.toString() ?: missing,
        mode,
        item.text,
        directed = directed,
        worked = worked,
        color = compactTextColor(worked),
    )
}

@Composable
private fun RowScope.DecodeColumns(
    time: String, db: String, dt: String, hz: String, mode: String, message: String,
    color: Color, directed: Boolean = false, worked: Boolean = false,
) {
    val addressedDescription = if (directed) stringResource(R.string.decode_addressed) else ""
    val weight = if (directed) FontWeight.Bold else FontWeight.Normal
    DecodeCell(time, Modifier.width(56.dp), color, weight)
    DecodeCell(db, Modifier.width(36.dp), color, weight)
    DecodeCell(dt, Modifier.width(40.dp), color, weight)
    DecodeCell(hz, Modifier.width(44.dp), color, weight)
    DecodeCell(mode, Modifier.width(44.dp), color, weight)
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        if (directed) {
            Text(
                stringResource(R.string.decode_directed_marker),
                Modifier.padding(end = 2.dp).semantics { contentDescription = addressedDescription },
                color = color, fontSize = 12.sp, maxLines = 1,
            )
        }
        if (worked) {
            val workedDescription = stringResource(R.string.decode_worked_call)
            Text(
                stringResource(R.string.decode_worked_marker),
                Modifier.padding(end = 3.dp).semantics { contentDescription = workedDescription },
                color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 1,
            )
        }
        DecodeCell(message, Modifier.weight(1f), color, weight)
    }
}

@Composable
private fun DecodeCell(value: String, modifier: Modifier, color: Color, weight: FontWeight) {
    Text(
        value, modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = weight,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun DecodeRowDetailed(item: HeardDecode, myCall: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
            .selectDecode(selected, onClick).padding(12.dp),
    ) {
        Text(
            stringResource(R.string.decode_detailed_station, localClock(item.utc, item.utcDate),
                displayHeardCall(item.callsign, item.mode), item.grid ?: stringResource(R.string.decode_no_grid)),
            fontFamily = FontFamily.Monospace, fontSize = 13.sp,
        )
        val mode = item.mode ?: stringResource(R.string.decode_unknown_mode)
        val modeWithSpeed = item.js8Speed?.let { stringResource(R.string.decode_detailed_mode_speed, mode, it) } ?: mode
        Text(
            stringResource(R.string.decode_detailed_tuning, item.band ?: stringResource(R.string.decode_unknown_band),
                modeWithSpeed, item.dialMhz ?: stringResource(R.string.decode_unknown_dial)),
            fontSize = 12.sp,
        )
        Text(
            displayHeardText(item.text, item.mode), fontFamily = FontFamily.Monospace, fontSize = 13.sp,
            color = if (decodeAddressedToMe(item, myCall)) MaterialTheme.colorScheme.primary else Color.Unspecified,
        )
        if (item.report != null) {
            Text(
                stringResource(if (item.mode == "JS8") R.string.decode_js8_report else R.string.decode_report, item.report),
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun Modifier.selectDecode(isSelected: Boolean, onClick: () -> Unit): Modifier {
    val border = if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary) else Modifier
    return then(border)
        .semantics(mergeDescendants = true) { selected = isSelected }
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.decode_select), onClick = onClick)
}
