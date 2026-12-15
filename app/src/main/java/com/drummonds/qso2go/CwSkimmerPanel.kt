// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun CwAutoManualToggle(auto: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().testTag("cw-mode-toggle").selectableGroup()
            .clip(RoundedCornerShape(12.dp)).background(colors.surfaceVariant),
    ) {
        for (isAuto in listOf(true, false)) {
            val selected = auto == isAuto
            Box(
                Modifier.weight(1f).heightIn(min = MinTouch)
                    .background(if (selected) colors.primary else Color.Transparent)
                    .selectable(selected, role = Role.RadioButton, onClick = { onChange(isAuto) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(if (isAuto) R.string.cw_auto else R.string.cw_manual),
                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
}

private fun SkimChannel.matches(target: ChannelTarget?) =
    target != null && mode == target.mode && pitchHz.roundToInt() == target.offsetHz.roundToInt()

internal fun SkimSnapshot.activeMarkers(target: ChannelTarget) = rows.mapNotNull { row ->
    val channel = row.channel
    if (channel.state == SkimChannelState.Active) {
        WaterfallMarker(channel.pitchHz.roundToInt(), "", channel.matches(target))
    } else null
}

@Composable
fun CwSkimmerPanel(
    snapshot: SkimSnapshot,
    selectedTarget: ChannelTarget?,
    onSelectRow: (SkimRow) -> Unit,
    maxHeightDp: Float,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().heightIn(max = maxHeightDp.dp).verticalScroll(rememberScrollState())) {
        if (snapshot.rows.isEmpty()) {
            Text(stringResource(R.string.cw_listening), Modifier.padding(8.dp))
        }
        for (row in snapshot.rows) key(row.channel.id) {
            val ch = row.channel
            val selected = ch.matches(selectedTarget)
            Column(
                Modifier.fillMaxWidth().heightIn(min = MinTouch).testTag("skim-row-${ch.id}")
                    .alpha(if (ch.state == SkimChannelState.Idle) 0.45f else 1f)
                    .background(if (selected) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelectRow(row) }.padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(stringResource(R.string.skim_status, ch.pitchHz, ch.rate, ch.mode.rateUnit, ch.snrDb),
                    color = colors.primary,
                    fontSize = 12.sp, lineHeight = 17.sp)
                // Zero scroll offset follows the tail immediately, including on the first frame.
                Text(row.text, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true),
                    color = colors.onSurface,
                    fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 1, softWrap = false)
            }
        }
    }
}
