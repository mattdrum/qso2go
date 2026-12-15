// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drummonds.qso2go.listen.*

@Composable
fun ListenChip(controller: ListenController, onClick: () -> Unit) {
    val label = if (controller.enabled) stringResource(R.string.listen_active, controller.mode.label)
        else stringResource(R.string.listen_title)
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = MinTouch).testTag("listen-chip").semantics { contentDescription = label },
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) { Text(label, maxLines = 1) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListenSheet(controller: ListenController, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().testTag("listen-sheet").verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = MinTouch).testTag("listen-switch")
                    .toggleable(controller.enabled, role = Role.Switch) { controller.enabled = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.listen_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = controller.enabled, onCheckedChange = null)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (mode in ListenMode.entries) {
                    FilterChip(
                        selected = controller.mode == mode,
                        enabled = availableOn(controller.source, mode),
                        onClick = { controller.mode = mode },
                        modifier = Modifier.testTag("listen-mode-${mode.label}"),
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
            val reason = when (controller.source) {
                ListenSourceKind.MIC -> R.string.listen_mic_modes
                ListenSourceKind.KIWI -> R.string.listen_kiwi_modes
                ListenSourceKind.USB_IQ -> null
            }
            if (reason != null) Text(stringResource(reason), style = MaterialTheme.typography.bodySmall)
            if (controller.mode == ListenMode.CW) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (width in CW_WIDTHS) {
                        FilterChip(
                            selected = controller.cwWidth == width,
                            onClick = { controller.cwWidth = width },
                            modifier = Modifier.testTag("listen-cw-$width"),
                            label = { Text(stringResource(R.string.listen_width, width)) },
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val volume = stringResource(R.string.listen_volume)
                Text(volume)
                Slider(controller.volume, { controller.volume = it },
                    Modifier.weight(1f).testTag("listen-volume").semantics { contentDescription = volume })
                FilterChip(controller.mute, { controller.mute = !controller.mute },
                    label = { Text(stringResource(R.string.listen_mute)) }, modifier = Modifier.testTag("listen-mute"))
            }
            if (controller.source == ListenSourceKind.MIC) {
                Text(stringResource(R.string.listen_mic_hint), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
