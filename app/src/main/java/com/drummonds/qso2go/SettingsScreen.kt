// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onUseLocation: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var gridDraft by rememberSaveable(settings.grid) { mutableStateOf(settings.grid) }
    val gridError = gridDraft.isNotEmpty() && !isValidGrid(gridDraft)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.statusBarsPadding().navigationBarsPadding().displayCutoutPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
            OutlinedTextField(
                value = gridDraft,
                onValueChange = {
                    gridDraft = it.trim().uppercase().take(6)
                    if (gridDraft.isEmpty() || isValidGrid(gridDraft)) onChange(settings.copy(grid = gridDraft))
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_grid)) },
                singleLine = true,
                isError = gridError,
                supportingText = if (gridError) {
                    { Text(stringResource(R.string.settings_grid_invalid)) }
                } else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            Button(onClick = onUseLocation, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.settings_location_once))
            }
            SettingsSwitch(stringResource(R.string.settings_location_startup), settings.gridFromLocation) {
                onChange(settings.copy(gridFromLocation = it))
            }

            SettingsHeading(stringResource(R.string.settings_receive_defaults))
            val mic = stringResource(R.string.settings_input_mic)
            val sdr = stringResource(R.string.settings_input_sdr)
            SettingsChoice(
                stringResource(R.string.settings_default_input),
                if (settings.defaultInput == "Mic") mic else sdr,
                listOf(mic, sdr),
            ) { onChange(settings.copy(defaultInput = if (it == mic) "Mic" else "Public SDR")) }
            SettingsChoice(stringResource(R.string.settings_default_band), settings.defaultBand, bands()) { band ->
                val modes = modesOn(band)
                val mode = settings.defaultMode.takeIf { it in modes } ?: modes.firstOrNull() ?: settings.defaultMode
                onChange(settings.copy(defaultBand = band, defaultMode = mode))
            }
            SettingsChoice(stringResource(R.string.settings_default_mode), settings.defaultMode, modesOn(settings.defaultBand)) {
                onChange(settings.copy(defaultMode = it))
            }

            SettingsHeading(stringResource(R.string.settings_display))
            SettingsSwitch(stringResource(R.string.settings_night_mode), settings.nightMode) {
                onChange(settings.copy(nightMode = it))
            }
            SettingsSwitch(stringResource(R.string.settings_keep_screen_on), settings.keepScreenOn) {
                onChange(settings.copy(keepScreenOn = it))
            }
            SettingsSwitch(stringResource(R.string.settings_compact_history), settings.compactHistory) {
                onChange(settings.copy(compactHistory = it))
            }
            SettingsSwitch(stringResource(R.string.settings_group_history), settings.groupByCallsign) {
                onChange(settings.copy(groupByCallsign = it))
            }

            SettingsHeading(stringResource(R.string.settings_js8))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (speed in allJs8Speeds) {
                    val selected = speed in settings.js8Speeds
                    FilterChip(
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (limit in listOf(100, 250, 500, 1000)) {
                    FilterChip(
                        selected = limit == settings.historyLimit,
                        onClick = { onChange(settings.copy(historyLimit = limit)) },
                        label = { Text(stringResource(R.string.settings_limit_option, limit)) },
                    )
                }
            }

            SettingsHeading(stringResource(R.string.settings_about))
            Text(stringResource(R.string.settings_version, version))
            Text(stringResource(R.string.settings_licence))
        }
    }
}

@Composable
internal fun CallsignField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(normalizeCallsign(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.settings_callsign)) },
        singleLine = true,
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
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp), enabled = choices.isNotEmpty()) {
            Text(stringResource(R.string.settings_choice, label, value))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (choice in choices) {
                DropdownMenuItem(text = { Text(choice) }, onClick = {
                    expanded = false
                    onChange(choice)
                })
            }
        }
    }
}
