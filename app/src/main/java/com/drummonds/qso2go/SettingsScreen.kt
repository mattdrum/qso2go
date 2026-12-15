// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class DiagnosticsActions(
    val ft4Visible: Boolean,
    val enabled: Boolean,
    val onSpeaker: () -> Unit,
    val onFt8Fixture: () -> Unit,
    val onJs8Fixture: () -> Unit,
    val onFt4Wav: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onUseLocation: () -> Unit,
    gpsNote: String,
    diagnostics: DiagnosticsActions?,
    onClose: () -> Unit,
    online: Boolean = true,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var gridDraft by rememberSaveable(settings.grid) { mutableStateOf(settings.grid) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        FormColumns(
            Modifier.statusBarsPadding().navigationBarsPadding().displayCutoutPadding().padding(horizontal = 16.dp),
            spacing = 8.dp, verticalPadding = 16.dp,
            first = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_title),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.settings_close))
                    }
                }
                SettingsHeading(stringResource(R.string.settings_station))
                CallsignField(settings.callsign) { onChange(settings.copy(callsign = it)) }
                GridWithGps(
                    grid = gridDraft,
                    onGridChange = {
                        gridDraft = it
                        if (it.isEmpty() || isValidGrid(it)) onChange(settings.copy(grid = it))
                    },
                    gpsNote = gpsNote,
                    onUpdateGps = onUseLocation,
                )
                SettingsSwitch(stringResource(R.string.settings_startup_gps), settings.gridFromLocation) {
                    onChange(settings.copy(gridFromLocation = it))
                }

                SettingsHeading(stringResource(R.string.settings_receive_defaults))
                val inputs = SourcePolicy.all.filter { SourcePolicy.isSelectable(it, online) }
                val labels = inputs.map { inputSourceLabel(it) }
                SettingsChoice(
                    stringResource(R.string.settings_default_input),
                    inputSourceLabel(settings.defaultInput),
                    labels,
                ) { onChange(settings.copy(defaultInput = inputs[labels.indexOf(it)])) }
                SettingsChoice(stringResource(R.string.settings_default_band), settings.defaultBand, bands()) { band ->
                    val modes = modesOn(band)
                    val mode = settings.defaultMode.takeIf { it in modes } ?: modes.firstOrNull() ?: settings.defaultMode
                    onChange(settings.copy(defaultBand = band, defaultMode = mode))
                }
                SettingsChoice(stringResource(R.string.settings_default_mode), settings.defaultMode, modesOn(settings.defaultBand)) {
                    onChange(settings.copy(defaultMode = it))
                }

                UsbSdrSettings(settings, onChange)

                SettingsHeading(stringResource(R.string.settings_display))
                SettingsSwitch(stringResource(R.string.settings_night_mode), settings.nightMode) {
                    onChange(settings.copy(nightMode = it))
                }
                SettingsSwitch(stringResource(R.string.settings_keep_screen_on), settings.keepScreenOnWhileReceiving) {
                    onChange(settings.copy(keepScreenOnWhileReceiving = it))
                }
                SettingsSwitch(stringResource(R.string.settings_tx_preview), settings.txPreviewVisible) {
                    onChange(settings.copy(showTxPreview = it))
                }
                SettingsSwitch(stringResource(R.string.settings_compact_history), settings.compactHistory) {
                    onChange(settings.copy(compactHistory = it))
                }
                SettingsSwitch(stringResource(R.string.settings_group_history), settings.groupByCallsign) {
                    onChange(settings.copy(groupByCallsign = it))
                }
            },
        ) {
            SettingsHeading(stringResource(R.string.settings_js8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (speed in allJs8Speeds) {
                    val selected = speed in settings.js8Speeds
                    FilterChip(
                        modifier = Modifier.heightIn(min = 48.dp),
                        selected = selected,
                        enabled = !selected || settings.js8Speeds.size > 1,
                        onClick = { onChange(settings.copy(js8Speeds = toggleJs8Speed(settings.js8Speeds, speed))) },
                        label = { Text(speed) },
                    )
                }
            }
            Text(stringResource(R.string.settings_js8_speeds_help))
            SettingsHeading(stringResource(R.string.settings_js8_filters))
            SettingsSwitch(stringResource(R.string.settings_hide_heartbeats), settings.js8HideHeartbeats) {
                onChange(settings.copy(js8HideHeartbeats = it))
            }
            SettingsSwitch(stringResource(R.string.settings_hide_auto_replies), settings.js8HideAutoReplies) {
                onChange(settings.copy(js8HideAutoReplies = it))
            }
            SettingsSwitch(stringResource(R.string.settings_hide_fragments), settings.js8HideFragments) {
                onChange(settings.copy(js8HideFragments = it))
            }

            SettingsHeading(stringResource(R.string.settings_to_me_alerts))
            SettingsSwitch(stringResource(R.string.settings_to_me_sound), settings.alertToMeSound) {
                onChange(settings.copy(alertToMeSound = it))
            }
            SettingsSwitch(stringResource(R.string.settings_to_me_vibrate), settings.alertToMeVibrate) {
                onChange(settings.copy(alertToMeVibrate = it))
            }

            SettingsHeading(stringResource(R.string.settings_session))
            SettingsSwitch(stringResource(R.string.settings_auto_reconnect), settings.autoReconnect) {
                onChange(settings.copy(autoReconnect = it))
            }
            SettingsSwitch(stringResource(R.string.settings_drop_sound), settings.dropAlertSound) {
                onChange(settings.copy(dropAlertSound = it))
            }
            SettingsSwitch(stringResource(R.string.settings_drop_vibrate), settings.dropAlertVibrate) {
                onChange(settings.copy(dropAlertVibrate = it))
            }

            SettingsHeading(stringResource(R.string.settings_history_limit))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (limit in listOf(100, 250, 500, 1000)) {
                    FilterChip(
                        modifier = Modifier.heightIn(min = 48.dp),
                        selected = limit == settings.historyLimit,
                        onClick = { onChange(settings.copy(historyLimit = limit)) },
                        label = { Text(stringResource(R.string.settings_limit_option, limit)) },
                    )
                }
            }

            if (diagnostics != null) DiagnosticsSection(diagnostics)
            SettingsHeading(stringResource(R.string.settings_about))
            Text(stringResource(R.string.settings_version, version))
            Text(stringResource(R.string.settings_licence))
        }
    }
}

@Composable
internal fun CallsignField(value: String, error: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(normalizeCallsign(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.settings_callsign)) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) { { Text(error) } } else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
    )
}

@Composable
private fun SettingsHeading(title: String) {
    Text(title, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SettingsSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsChoice(label: String, value: String, choices: List<String>, onChange: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp), enabled = choices.isNotEmpty()) {
        Text(stringResource(R.string.settings_choice, label, value))
    }
    if (expanded) {
        PickerList(
            title = label,
            items = choices,
            selected = value,
            label = { it },
            onPick = {
                expanded = false
                onChange(it)
            },
            onDismiss = { expanded = false },
        )
    }
}

@Composable
internal fun GridWithGps(
    grid: String,
    onGridChange: (String) -> Unit,
    gpsNote: String,
    onUpdateGps: () -> Unit,
    hint: String? = null,
) {
    val invalid = grid.isNotEmpty() && !isValidGrid(grid)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = grid,
            onValueChange = { onGridChange(it.trim().uppercase().take(6)) },
            modifier = Modifier.width(132.dp),
            label = { Text(stringResource(R.string.settings_grid)) },
            singleLine = true,
            isError = invalid,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        )
        Button(onClick = onUpdateGps, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.setup_update_gps))
        }
    }
    if (gpsNote.isNotBlank()) Text(gpsNote, fontSize = 12.sp)
    if (invalid || hint != null) {
        Text(
            hint ?: stringResource(R.string.settings_grid_invalid),
            style = MaterialTheme.typography.bodySmall,
            color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DiagnosticsSection(actions: DiagnosticsActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button) { expanded = !expanded }
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(if (expanded) R.string.settings_diag_expanded else R.string.settings_diag_collapsed))
        Text(stringResource(R.string.diag_show), style = MaterialTheme.typography.titleMedium)
    }
    if (expanded) {
        val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        Button(onClick = actions.onSpeaker, modifier = button, enabled = actions.enabled) {
            Text(stringResource(R.string.settings_diag_tone, stringResource(R.string.diag_speaker)))
        }
        Button(onClick = actions.onFt8Fixture, modifier = button, enabled = actions.enabled) {
            Text(stringResource(R.string.settings_diag_decode, stringResource(R.string.diag_ft8_fixture)))
        }
        Button(onClick = actions.onJs8Fixture, modifier = button, enabled = actions.enabled) {
            Text(stringResource(R.string.settings_diag_decode, stringResource(R.string.diag_js8_fixture)))
        }
        if (actions.ft4Visible) {
            Button(onClick = actions.onFt4Wav, modifier = button, enabled = actions.enabled) {
                Text(stringResource(R.string.settings_diag_file, stringResource(R.string.diag_ft4_wav)))
            }
        }
        Text(stringResource(R.string.diag_fixture_notice), style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UsbSdrSettings(settings: AppSettings, onChange: (AppSettings) -> Unit) {
    SettingsHeading(stringResource(R.string.settings_input_usb_sdr))
    val auto = settings.usbGainTenthsDb < 0
    SettingsSwitch(stringResource(R.string.settings_usb_auto), auto) {
        onChange(settings.copy(usbGainTenthsDb = if (it) -1 else 0))
    }
    if (!auto) {
        var gain by rememberSaveable { mutableStateOf((settings.usbGainTenthsDb / 10.0).toString()) }
        fun tenths(text: String): Int? = text.toBigDecimalOrNull()?.takeIf { it.scale() in 0..1 }
            ?.movePointRight(1)?.takeIf { it.signum() >= 0 && it <= 500.toBigDecimal() }?.toInt()
        OutlinedTextField(
            value = gain,
            onValueChange = { text ->
                gain = text
                tenths(text)?.let { onChange(settings.copy(usbGainTenthsDb = it)) }
            },
            label = { Text(stringResource(R.string.settings_usb_gain)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = tenths(gain) == null,
        )
    }
    var ppm by rememberSaveable { mutableStateOf(settings.usbPpm.toString()) }
    OutlinedTextField(
        value = ppm,
        onValueChange = { text ->
            ppm = text
            text.toIntOrNull()?.let { onChange(settings.copy(usbPpm = it)) }
        },
        label = { Text(stringResource(R.string.settings_usb_ppm)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = ppm.toIntOrNull() == null,
    )
    SettingsSwitch(stringResource(R.string.settings_usb_bias), settings.usbBiasTee) {
        onChange(settings.copy(usbBiasTee = it))
    }
    val ports = listOf(stringResource(R.string.settings_usb_default_port), "A", "B", "C")
    SettingsChoice(
        stringResource(R.string.settings_usb_antenna),
        ports[settings.usbAntenna],
        ports,
    ) { onChange(settings.copy(usbAntenna = ports.indexOf(it))) }
    val off = stringResource(R.string.settings_usb_off)
    val q = stringResource(R.string.settings_usb_q)
    SettingsChoice(
        stringResource(R.string.settings_usb_direct),
        if (settings.usbDirectSampling == 2) q else off,
        listOf(off, q),
    ) { onChange(settings.copy(usbDirectSampling = if (it == q) 2 else 0)) }

    var offset by rememberSaveable { mutableStateOf(settings.usbUpconverterMHz.toString()) }
    fun setOffset(text: String) {
        offset = text
        parseUpconverterMHz(text)?.let { onChange(settings.copy(usbUpconverterMHz = it)) }
    }
    OutlinedTextField(
        value = offset,
        onValueChange = ::setOffset,
        label = { Text(stringResource(R.string.settings_usb_offset)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = parseUpconverterMHz(offset) == null,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = { setOffset(HAM_IT_UP_OFFSET_MHZ.toInt().toString()) }, modifier = Modifier.heightIn(min = MinTouch)) {
            Text(stringResource(R.string.settings_usb_ham_it_up))
        }
        TextButton(onClick = { setOffset("0") }, modifier = Modifier.heightIn(min = MinTouch).widthIn(min = MinTouch)) { Text(stringResource(R.string.settings_usb_none)) }
    }
}
