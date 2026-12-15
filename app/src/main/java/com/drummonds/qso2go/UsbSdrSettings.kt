// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt

@Composable
internal fun UsbSdrSettings(profile: UsbProfile?, name: String?, change: (UsbDeviceSettings) -> Unit) {
    if (profile == null) {
        Text(listOfNotNull(name, stringResource(R.string.usb_hint)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall)
        return
    }
    key(profile.key) {
        SettingsHeading(name ?: profile.info.model)
        val info = profile.info
        val controls = visibleControls(info)
        val s = profile.settings
        if (Control.tunerGain in controls) {
            val auto = s.gainTenthsDb == -1
            SettingsSwitch(stringResource(R.string.settings_usb_auto), auto) {
                change(s.copy(gainTenthsDb = if (it) -1 else info.gains[info.gains.size / 2]))
            }
            if (!auto) {
                Text(stringResource(R.string.usb_gain, (s.gainTenthsDb / 10.0).toString()))
                Slider(
                    value = info.gains.indexOf(s.gainTenthsDb).coerceAtLeast(0).toFloat(),
                    onValueChange = { change(s.copy(gainTenthsDb = info.gains[it.roundToInt()], lnaState = -1, ifGain = -1)) },
                    valueRange = 0f..info.gains.lastIndex.toFloat(), steps = info.gains.size - 2,
                    modifier = Modifier.heightIn(min = MinTouch),
                )
            }
        }
        if (Control.biasTee in controls) SettingsSwitch(stringResource(R.string.settings_usb_bias), s.biasTee) {
            change(s.copy(biasTee = it))
        }
        if (Control.upconverter in controls) Converter(s, change)
        if (Control.antenna in controls) {
            val port = if (s.hiZ) "Hi-Z" else info.antennas.getOrNull(s.antenna - 1) ?: info.antennas.first()
            SettingsChoice(stringResource(R.string.settings_usb_antenna), port, info.antennas) {
                change(s.copy(antenna = info.antennas.indexOf(it) + 1, hiZ = it == "Hi-Z"))
            }
        }
        var expanded by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = MinTouch)) {
            Text(stringResource(if (expanded) R.string.usb_hide else R.string.usb_advanced))
        }
        Text(stringResource(R.string.usb_restart), style = MaterialTheme.typography.bodySmall)
        if (expanded) AdvancedUsb(info, controls, s, change)
    }
}

@Composable
private fun Converter(s: UsbDeviceSettings, change: (UsbDeviceSettings) -> Unit) {
    val options = listOf(stringResource(R.string.settings_usb_none), stringResource(R.string.settings_usb_ham_it_up),
        stringResource(R.string.usb_custom))
    var custom by rememberSaveable { mutableStateOf(s.upconverterMHz !in listOf(0.0, HAM_IT_UP_OFFSET_MHZ)) }
    val index = if (custom) 2 else if (s.upconverterMHz == 0.0) 0 else 1
    SettingsChoice(stringResource(R.string.usb_converter), options[index], options) {
        custom = it == options[2]
        if (!custom) change(s.copy(upconverterMHz = if (it == options[0]) 0.0 else HAM_IT_UP_OFFSET_MHZ))
    }
    if (custom) {
        var text by rememberSaveable { mutableStateOf(s.upconverterMHz.toString()) }
        OutlinedTextField(text, {
            text = it
            parseUpconverterMHz(it)?.let { value -> change(s.copy(upconverterMHz = value)) }
        }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.settings_usb_offset)) },
            isError = parseUpconverterMHz(text) == null, singleLine = true)
    }
}

@Composable
private fun AdvancedUsb(info: UsbSdrInfo, controls: Set<Control>, s: UsbDeviceSettings, change: (UsbDeviceSettings) -> Unit) {
    if (Control.digitalAgc in controls) SettingsSwitch(stringResource(R.string.usb_agc), s.digitalAgc) {
        change(s.copy(digitalAgc = it))
    }
    if (Control.ppm in controls) {
        var text by rememberSaveable { mutableStateOf(s.ppm.toString()) }
        OutlinedTextField(text, {
            text = it
            it.toIntOrNull()?.let { value -> change(s.copy(ppm = value)) }
        }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.settings_usb_ppm)) },
            singleLine = true, isError = text.toIntOrNull() == null)
    }
    if (Control.directSampling in controls) {
        val choices = listOf(stringResource(R.string.usb_auto_hf), stringResource(R.string.usb_i), stringResource(R.string.settings_usb_q))
        SettingsChoice(stringResource(R.string.settings_usb_direct), choices[s.directSampling], choices) {
            change(s.copy(directSampling = choices.indexOf(it)))
        }
    }
    if (Control.offsetTuning in controls) SettingsSwitch(stringResource(R.string.usb_offset_tuning), s.offsetTuning) {
        change(s.copy(offsetTuning = it))
    }
    if (Control.sampleRate in controls) {
        val rates = info.sampleRates.map { "${it / 1e6} MS/s" }
        SettingsChoice(stringResource(R.string.usb_rate), "${s.sampleRate / 1e6} MS/s", rates) {
            change(s.copy(sampleRate = info.sampleRates[rates.indexOf(it)]))
        }
    }
    val follow = stringResource(R.string.usb_follow)
    if (s.gainTenthsDb != -1 && Control.lnaState in controls) {
        val choices = listOf(follow, stringResource(R.string.settings_usb_off), stringResource(R.string.usb_on))
        SettingsChoice(stringResource(R.string.usb_lna), choices[s.lnaState + 1], choices) {
            change(s.copy(lnaState = choices.indexOf(it) - 1))
        }
    }
    if (s.gainTenthsDb != -1 && Control.ifGain in controls) {
        val choices = listOf(follow) + (0..59).map { "$it dB" }
        SettingsChoice(stringResource(R.string.usb_if_gain), choices[s.ifGain + 1], choices) {
            change(s.copy(ifGain = choices.indexOf(it) - 1))
        }
    }
    if (Control.ifMode in controls) {
        val modes = listOf(0, 450000, 1620000, 2048000)
        val choices = modes.map { "${it / 1000} kHz" }
        SettingsChoice(stringResource(R.string.usb_mode), "${s.ifMode / 1000} kHz", choices) {
            val mode = modes[choices.indexOf(it)]
            change(s.copy(ifMode = mode, ifBandwidth = if (mode == 450000) 600000 else 1536000))
        }
    }
    if (Control.ifBandwidth in controls) {
        val values = usbBandwidths(s.ifMode)
        val choices = values.map { "${it / 1000} kHz" }
        SettingsChoice(stringResource(R.string.usb_bandwidth), "${s.ifBandwidth / 1000} kHz", choices) {
            change(s.copy(ifBandwidth = values[choices.indexOf(it)]))
        }
    }
    if (Control.notchBroadcast in controls) SettingsSwitch(stringResource(R.string.usb_broadcast), s.notchBroadcast) {
        change(s.copy(notchBroadcast = it))
    }
    if (Control.notchDab in controls) SettingsSwitch(stringResource(R.string.usb_dab), s.notchDab) {
        change(s.copy(notchDab = it))
    }
    if (Control.hiZ in controls) SettingsSwitch(stringResource(R.string.usb_hiz), s.hiZ) {
        change(s.copy(hiZ = it, antenna = if (it) info.antennas.indexOf("Hi-Z") + 1 else 1))
    }
    if (Control.dcRemoval in controls) SettingsSwitch(stringResource(R.string.usb_dc), s.dcRemoval) {
        change(s.copy(dcRemoval = it))
    }
    if (Control.iqBalance in controls) SettingsSwitch(stringResource(R.string.usb_iq), s.iqBalance) {
        change(s.copy(iqBalance = it))
    }
}
