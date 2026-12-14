// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.delay

@Composable
fun DialField(value: String, onApply: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(value) { mutableStateOf(value) }
    var lastApplied by remember(value) { mutableStateOf(value) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(text, value) {
        delay(900)
        if (text != value && text != lastApplied) {
            lastApplied = text
            onApply(text)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier,
        label = { Text(stringResource(R.string.dial_manual)) },
        supportingText = { Text(stringResource(R.string.dial_apply_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            if (text != value && text != lastApplied) {
                lastApplied = text
                onApply(text)
            }
            keyboard?.hide()
        }),
    )
}
