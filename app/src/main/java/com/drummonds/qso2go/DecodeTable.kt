// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.res.Configuration
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal fun decodeAddressedToMe(item: HeardDecode, myCall: String): Boolean =
    isDirectedToMe(item, myCall)

@Composable
internal fun decodeTint(item: HeardDecode, directed: Boolean): Color {
    val night = LocalNight.current
    return when {
        directed -> if (night) Color(0xFF422207) else Color(0xFF22435B)
        item.text.startsWith("CQ ") || " CQ " in item.text ->
            if (night) Color(0x33401818) else Color(0x3332D74B)
        else -> MaterialTheme.colorScheme.surface
    }
}

@Composable
internal fun decodeTextColor(worked: Boolean = false): Color = when {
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
    DecodeCompactContent(
        item, decodeAddressedToMe(item, myCall), item.callsign?.uppercase() in workedCalls,
        modifier = Modifier.selectDecode(selected, onClick), showDetails = selected,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DecodeCompactContent(
    item: HeardDecode,
    directed: Boolean,
    worked: Boolean,
    modifier: Modifier = Modifier,
    showDetails: Boolean = false,
    showAge: Boolean = true,
) {
    val time = decodeClock(item.utc, item.utcDate, LocalUseLocalTime.current).ifBlank { stringResource(R.string.decode_missing) }
    val age = if (showAge) decodeAgeLabel(item.utc, item.utcDate, LocalNowMs.current) else ""
    val call = item.callsign ?: displayHeardCall(null, item.mode)
    val snr = item.snrDb?.let { String.format(Locale.ROOT, "%+03d", it) }
    val mode = if (item.mode == "JS8") {
        stringResource(R.string.decode_js8_mode, item.js8Speed?.firstOrNull()?.toString().orEmpty())
    } else item.mode
    val bandMode = listOfNotNull(item.band, mode).joinToString(" ")
    val description = listOfNotNull(
        if (directed) stringResource(R.string.decode_to_you) else null, time, call, snr, item.text,
        if (worked) stringResource(R.string.decode_worked_call) else null,
        if (age.isNotEmpty()) stringResource(R.string.age_ago, age) else null,
    ).joinToString(", ")
    val color = decodeTextColor(worked)
    val header: @Composable (Modifier) -> Unit = { headerModifier ->
        Row(headerModifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(time, color = color, fontSize = 11.sp, lineHeight = 13.sp)
                val station = listOfNotNull(
                    call,
                    if (directed) stringResource(R.string.decode_directed_marker) else null,
                    if (worked) stringResource(R.string.decode_worked_marker) else null,
                ).joinToString(" ")
                Text(station, color = color, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
                if (snr != null) Text(snr, color = color, fontSize = 11.sp, lineHeight = 13.sp)
                if (bandMode.isNotEmpty()) Text(bandMode, color = color, fontSize = 11.sp, lineHeight = 13.sp)
            }
            if (age.isNotEmpty()) {
                Text(age, color = color.copy(alpha = 0.7f), fontSize = 11.sp, lineHeight = 13.sp,
                    maxLines = 1, softWrap = false)
            }
        }
    }
    val message: @Composable (Modifier) -> Unit = { messageModifier ->
        Text(item.text, messageModifier, color = color, fontFamily = FontFamily.Monospace,
            fontSize = 14.sp, lineHeight = 17.sp, softWrap = true, overflow = TextOverflow.Clip)
    }

    Column(
        Modifier.fillMaxWidth().background(decodeTint(item, directed)).then(modifier)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                header(Modifier.width(170.dp))
                message(Modifier.weight(1f))
            }
        } else {
            header(Modifier.fillMaxWidth())
            message(Modifier.fillMaxWidth())
        }
        if (showDetails) DecodeCompactDetails(item, color)
    }
}

@Composable
private fun DecodeCompactDetails(item: HeardDecode, color: Color) {
    val mode = item.mode?.let { mode ->
        item.js8Speed?.let { stringResource(R.string.decode_detailed_mode_speed, mode, it) } ?: mode
    }
    val details = listOfNotNull(
        item.snrDb?.let { "${stringResource(R.string.decode_db)} $it" },
        item.dtSec?.let { "${stringResource(R.string.decode_dt)} ${String.format(Locale.ROOT, "%+.1f", it)} s" },
        item.audioHz?.let { "$it ${stringResource(R.string.decode_hz)}" },
        item.grid?.let { "${stringResource(R.string.settings_grid)} $it" },
        item.report?.let { stringResource(R.string.decode_report, it) },
        item.dialMhz?.let { stringResource(R.string.decode_detail_dial, it) },
        item.band?.let { stringResource(R.string.tune_band_current, it) },
        mode?.let { "${stringResource(R.string.decode_mode)} $it" },
        item.utcDate?.let { stringResource(R.string.utc_clock, it) },
    )
    if (details.isNotEmpty()) {
        Text(details.joinToString(" · "), color = color, fontSize = 11.sp, lineHeight = 13.sp)
    }
}

@Composable
fun DecodeRowDetailed(item: HeardDecode, myCall: String, selected: Boolean, onClick: () -> Unit) {
    val directed = decodeAddressedToMe(item, myCall)
    val toYou = stringResource(R.string.decode_to_you)
    val color = if (directed) decodeTextColor() else Color.Unspecified
    Column(
        Modifier.fillMaxWidth()
            .background(when {
                directed -> decodeTint(item, true)
                selected -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            })
            .selectDecode(selected, onClick)
            .then(if (directed) Modifier.semantics { contentDescription = toYou } else Modifier)
            .padding(12.dp),
    ) {
        Text(
            stringResource(R.string.decode_detailed_station, decodeClock(item.utc, item.utcDate, LocalUseLocalTime.current),
                displayHeardCall(item.callsign, item.mode), item.grid ?: stringResource(R.string.decode_no_grid)),
            fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = color,
        )
        val mode = item.mode ?: stringResource(R.string.decode_unknown_mode)
        val modeWithSpeed = item.js8Speed?.let { stringResource(R.string.decode_detailed_mode_speed, mode, it) } ?: mode
        Text(
            stringResource(R.string.decode_detailed_tuning, item.band ?: stringResource(R.string.decode_unknown_band),
                modeWithSpeed, item.dialMhz ?: stringResource(R.string.decode_unknown_dial)),
            fontSize = 12.sp, color = color,
        )
        Text(
            displayHeardText(item.text, item.mode), fontFamily = FontFamily.Monospace, fontSize = 13.sp,
            color = color, softWrap = true, overflow = TextOverflow.Clip,
        )
        if (item.report != null) {
            Text(
                stringResource(if (item.mode == "JS8") R.string.decode_js8_report else R.string.decode_report, item.report),
                fontSize = 12.sp, color = color,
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
