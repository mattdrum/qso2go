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
@Suppress("UNUSED_PARAMETER")
internal fun SourceHealthBanner(health: HealthState, mode: String, onPickSource: () -> Unit) {
    val message = when (health) {
        HealthState.Healthy, HealthState.Connecting -> return
        HealthState.NoSource -> R.string.source_health_no_source
        HealthState.Checking -> R.string.source_health_checking
        HealthState.NoReceiver -> R.string.source_health_no_receiver
        HealthState.Dropped -> R.string.source_health_dropped
        HealthState.NoAudio -> R.string.source_health_no_audio
        HealthState.NoDecodes -> R.string.source_health_no_decodes
    }
    val colors = MaterialTheme.colorScheme
    val error = health == HealthState.NoReceiver || health == HealthState.NoAudio
    Row(
        Modifier.fillMaxWidth().testTag("source-health-banner")
            .background(if (error) colors.errorContainer else colors.secondaryContainer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(message),
            Modifier.weight(1f),
            color = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onPickSource, modifier = Modifier.heightIn(min = 40.dp)) {
            Text(stringResource(R.string.source_health_pick_source), fontSize = 12.sp, maxLines = 1)
        }
    }
}
