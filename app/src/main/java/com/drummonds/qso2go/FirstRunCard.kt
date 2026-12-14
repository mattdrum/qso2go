// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun FirstRunCard(callsign: String, onUseLocation: () -> Unit, onDone: (String) -> Unit) {
    var draft by rememberSaveable(callsign) { mutableStateOf(callsign) }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.welcome_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.welcome_receive_only))
            Text(stringResource(R.string.welcome_inputs))
            Text(stringResource(R.string.welcome_callsign))
            CallsignField(draft) { draft = it }
            TextButton(onClick = onUseLocation, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.welcome_location))
            }
            Button(onClick = { onDone(draft) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.welcome_done))
            }
        }
    }
}
