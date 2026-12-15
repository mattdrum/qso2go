// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun inputSourceLabel(source: String): String = when (source) {
    SourcePolicy.MIC -> stringResource(R.string.settings_input_mic)
    SourcePolicy.ONLINE_SDR -> stringResource(R.string.settings_input_sdr)
    SourcePolicy.USB_SDR -> stringResource(R.string.settings_input_usb_sdr)
    SourcePolicy.USB -> stringResource(R.string.source_usb_unavailable)
    else -> source
}
