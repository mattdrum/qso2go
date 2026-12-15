// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(
    callsign: String,
    onCallsignChange: (String) -> Unit,
    grid: String,
    onGridChange: (String) -> Unit,
    gpsNote: String,
    onUpdateGps: () -> Unit,
    onDone: () -> Unit,
    onSkip: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.statusBarsPadding().navigationBarsPadding().displayCutoutPadding().imePadding()
                .then(if (rememberLayoutMode() == LayoutMode.Wide) Modifier.wrapContentWidth().widthIn(max = 520.dp) else Modifier)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.welcome_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(stringResource(R.string.welcome_receive_only))
            CallsignField(
                value = callsign,
                error = if (callsign.isNotEmpty() && !SetupValidation.isPlausibleCallsign(callsign)) {
                    stringResource(R.string.setup_callsign_invalid)
                } else null,
                onChange = onCallsignChange,
            )
            GridWithGps(grid, onGridChange, gpsNote, onUpdateGps, hint = stringResource(R.string.setup_grid_hint))
            val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            Button(onClick = onDone, modifier = button, enabled = SetupValidation.canFinish(callsign, grid)) {
                Text(stringResource(R.string.setup_done))
            }
            TextButton(onClick = onSkip, modifier = button) {
                Text(stringResource(R.string.setup_skip))
            }
        }
    }
}
