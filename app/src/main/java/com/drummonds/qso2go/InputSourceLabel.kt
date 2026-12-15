// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun inputSourceLabel(source: String): String = when (source) {
    "Mic" -> stringResource(R.string.settings_input_mic)
    "USB SDR" -> stringResource(R.string.settings_input_usb_sdr)
    "Public SDR" -> stringResource(R.string.settings_input_sdr)
    "USB audio (unavailable)" -> stringResource(R.string.source_usb_unavailable)
    else -> source
}
