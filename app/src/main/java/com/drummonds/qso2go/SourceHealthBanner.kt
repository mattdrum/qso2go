// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SourceHealthBanner(health: HealthState, mode: String, onPickSource: () -> Unit) {
    SourceHealthBanner(health, mode, onPickSource, onSwitchToMic = null)
}

@Composable
@Suppress("UNUSED_PARAMETER")
internal fun SourceHealthBanner(
    health: HealthState,
    mode: String,
    onPickSource: () -> Unit,
    onSwitchToMic: (() -> Unit)? = null,
    usbError: String? = null,
    onRetryUsb: (() -> Unit)? = null,
) {
    val message = when (health) {
        HealthState.Healthy, HealthState.Connecting -> return
        HealthState.NoSource -> R.string.source_health_no_source
        HealthState.NoInternet -> R.string.source_health_no_internet
        HealthState.Checking -> R.string.source_health_checking
        HealthState.NoReceiver -> R.string.source_health_no_receiver
        HealthState.UsbFailed -> R.string.source_health_usb_failed
        HealthState.Dropped -> R.string.source_health_dropped
        HealthState.NoAudio -> R.string.source_health_no_audio
        HealthState.NoDecodes -> R.string.source_health_no_decodes
    }
    val colors = MaterialTheme.colorScheme
    val usbFailed = health == HealthState.UsbFailed
    val error = usbFailed || health == HealthState.NoInternet || health == HealthState.NoReceiver || health == HealthState.NoAudio
    Row(
        Modifier.fillMaxWidth().testTag("source-health-banner")
            .background(if (error) colors.errorContainer else colors.secondaryContainer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (usbFailed && !usbError.isNullOrBlank()) usbError else stringResource(message),
            Modifier.weight(1f),
            color = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = if (usbFailed || health == HealthState.NoInternet) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (usbFailed && onRetryUsb != null) {
            TextButton(onClick = onRetryUsb, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.source_health_retry), fontSize = 12.sp, maxLines = 1)
            }
        } else if (health == HealthState.NoInternet && onSwitchToMic != null) {
            TextButton(onClick = onSwitchToMic, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.source_health_switch_mic), fontSize = 12.sp, maxLines = 1)
            }
        }
        TextButton(onClick = onPickSource, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.source_health_pick_source), fontSize = 12.sp, maxLines = 1)
        }
    }
}
