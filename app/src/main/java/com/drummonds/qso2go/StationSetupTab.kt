// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class StationSetupModel(
    val sourceKey: String,
    val onlineAvailable: Boolean,
    val receiverLabel: String,
    val band: String,
    val family: ModeFamily,
    val mode: String,
    val js8Choice: String,
    val dial: String,
    val dialBanner: String,
    val problem: SetupProblem?,
    val needsUsbPermission: Boolean,
    val listening: Boolean,
    val status: String,
)

class StationSetupActions(
    val onSource: () -> Unit,
    val onReceiver: () -> Unit,
    val onBand: () -> Unit,
    val onFamily: () -> Unit,
    val onMode: () -> Unit,
    val onDialApply: (String) -> Unit,
    val onDials: () -> Unit,
    val onStart: () -> Unit,
)

@Composable
fun StationSetupTab(model: StationSetupModel, actions: StationSetupActions, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val wide = rememberLayoutMode() == LayoutMode.Wide
        FormColumns(
            if (wide) Modifier else Modifier.widthIn(max = 720.dp),
            spacing = if (wide) 5.dp else 10.dp,
            verticalPadding = if (wide) 6.dp else 12.dp,
            first = {
                Text(
                    stringResource(R.string.main_station_setup),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                SetupSection(stringResource(R.string.main_input_source))
                val onlineSdr = model.sourceKey == SourcePolicy.ONLINE_SDR
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetupSelect(
                        label = stringResource(R.string.source_button),
                        value = stringResource(when (model.sourceKey) {
                            SourcePolicy.MIC -> R.string.setup_tab_mic
                            SourcePolicy.ONLINE_SDR -> R.string.setup_tab_online
                            SourcePolicy.USB_SDR -> R.string.settings_input_usb_sdr
                            SourcePolicy.USB -> R.string.source_usb_unavailable
                            else -> R.string.setup_tab_empty
                        }),
                        description = stringResource(R.string.source_choose),
                        onClick = actions.onSource,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    SetupSelect(
                        label = stringResource(R.string.listening_receiver),
                        value = when {
                            !onlineSdr && model.sourceKey != SourcePolicy.USB_SDR -> stringResource(R.string.setup_tab_empty)
                            model.receiverLabel.isBlank() -> stringResource(R.string.setup_tab_automatic)
                            else -> model.receiverLabel
                        },
                        description = stringResource(R.string.receiver_choose),
                        onClick = actions.onReceiver.takeIf { onlineSdr } ?: actions.onSource,
                        enabled = onlineSdr || model.sourceKey == SourcePolicy.USB_SDR,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                SetupCaption(
                    stringResource(if (model.onlineAvailable) R.string.setup_tab_source_hint else R.string.setup_tab_offline),
                    error = !model.onlineAvailable,
                )
                SetupSection(stringResource(R.string.setup_tab_band_mode))
                SetupSelect(
                    label = stringResource(R.string.tune_band),
                    value = model.band,
                    description = stringResource(R.string.tune_choose_band, model.band),
                    onClick = actions.onBand,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SetupSelect(
                        label = stringResource(R.string.setup_tab_family),
                        value = model.family.label,
                        description = stringResource(R.string.setup_tab_choose_family),
                        onClick = actions.onFamily,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    val js8 = model.family.id == "JS8"
                    val canPick = js8 || ModeFamilies.showsModePicker(model.family, model.band)
                    SetupSelect(
                        label = stringResource(if (js8) R.string.setup_tab_speed else R.string.decode_mode),
                        value = when {
                            js8 -> model.js8Choice
                            canPick -> model.mode
                            else -> ModeFamilies.defaultModeFor(model.family, model.band)
                        },
                        description = stringResource(if (js8) R.string.setup_tab_choose_speed else R.string.setup_tab_choose_mode),
                        onClick = actions.onMode,
                        enabled = canPick,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            },
        ) {
            if (wide) SetupSection(stringResource(R.string.tune_dial))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SetupDial(model.dial, actions.onDialApply, Modifier.weight(1f))
                val description = stringResource(R.string.tune_choose_dial)
                Button(
                    onClick = { focus.clearFocus(); actions.onDials() },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
                ) { Text(stringResource(R.string.tune_dials)) }
            }
            val tune = if (wide) tuneFor(model.mode, model.band) else null
            val explanation = if (tune != null && tune.banner == model.dialBanner) {
                tune.shortBanner
            } else model.dialBanner
            SetupCaption(explanation)
            Button(
                onClick = { focus.clearFocus(); actions.onStart() },
                enabled = model.problem == null && !model.listening,
                modifier = Modifier.fillMaxWidth().heightIn(min = if (wide) 64.dp else 52.dp),
            ) { Text(stringResource(R.string.main_start_receive), style = MaterialTheme.typography.titleMedium) }
            val hint = when (model.problem) {
                SetupProblem.UsbMissing -> R.string.setup_usb_missing
                SetupProblem.NoSource -> R.string.setup_tab_no_source
                SetupProblem.NoInternet -> R.string.setup_tab_no_internet
                SetupProblem.BadDial -> R.string.setup_tab_bad_dial
                SetupProblem.BadBandMode -> R.string.setup_tab_bad_band_mode
                SetupProblem.ReceiverUnavailable -> R.string.setup_tab_receiver_unavailable
                null -> if (model.needsUsbPermission) R.string.setup_usb_permission else R.string.setup_tab_opens_receive
            }
            SetupCaption(stringResource(hint), Modifier.align(Alignment.CenterHorizontally), error = model.problem != null)
            if (model.status.isNotBlank()) {
                SetupCaption(model.status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}

@Composable
private fun SetupSection(title: String) {
    Text(
        title, Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SetupCaption(text: String, modifier: Modifier = Modifier, error: Boolean = false) {
    Text(
        text, modifier.horizontalScroll(rememberScrollState()),
        style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, maxLines = 1,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SetupSelect(
    label: String,
    value: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean = true,
) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val tint = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f)
    Row(
        modifier.heightIn(min = 56.dp).clip(shape)
            .border(1.dp, if (enabled) colors.outline else tint, shape)
            .clickable(enabled = enabled, role = Role.Button) {
                focus.clearFocus()
                onClick()
            }
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, color = tint)
            Text(
                value, fontWeight = FontWeight.Bold, color = if (enabled) colors.onSurface else tint,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(stringResource(R.string.setup_tab_caret), Modifier.clearAndSetSemantics {}, color = tint)
    }
}

@Composable
private fun SetupDial(value: String, onApply: (String) -> Unit, modifier: Modifier) {
    var text by remember(value) { mutableStateOf(value) }
    var lastApplied by remember(value) { mutableStateOf(value) }
    val focus = LocalFocusManager.current

    fun applyEdit() {
        if (text != lastApplied) {
            lastApplied = text
            onApply(text)
        }
    }

    // Keep DialField's idle apply, and flush pending edits before opening a picker.
    LaunchedEffect(text, value) {
        delay(900)
        applyEdit()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier.onFocusChanged { if (!it.isFocused) applyEdit() },
        label = { Text(stringResource(R.string.dial_manual)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            applyEdit()
            focus.clearFocus()
        }),
    )
}
