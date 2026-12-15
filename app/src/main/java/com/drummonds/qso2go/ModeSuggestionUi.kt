// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun rememberDismissedSuggestions(): MutableState<Set<String>> =
    rememberSaveable(stateSaver = listSaver<Set<String>, String>(
        save = { it.toList() }, restore = { it.toSet() },
    )) { mutableStateOf(emptySet()) }

@Composable
internal fun ModeSuggestionChip(
    dial: String,
    mode: String,
    dismissed: MutableState<Set<String>> = rememberDismissedSuggestions(),
    onSwitch: (String) -> Unit,
) {
    val hz = remember(dial) { parseFrequency(dial) } ?: return
    val suggestion = remember(hz, mode) { suggestMode(hz, mode) } ?: return
    val target = suggestion.mode
    val key = "$hz/$target"
    if (key in dismissed.value) return
    val template = if (target in listOf("FT8", "FT4", "RTTY", "SSTV")) R.string.listen_slot_an else R.string.listen_slot
    val dismiss = stringResource(R.string.listen_dismiss)
    Row(Modifier.fillMaxWidth().testTag("mode-suggestion"), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(template, mhzText(hz), target), Modifier.weight(1f).padding(end = 6.dp),
            style = MaterialTheme.typography.bodySmall)
        FilledTonalButton(
            onClick = { onSwitch(target) },
            modifier = Modifier.heightIn(min = MinTouch).testTag("mode-suggestion-switch"),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { Text(stringResource(R.string.listen_switch_mode, target)) }
        IconButton(
            onClick = { dismissed.value = dismissed.value + key },
            modifier = Modifier.size(MinTouch).testTag("mode-suggestion-dismiss").semantics { contentDescription = dismiss },
        ) { Text(stringResource(R.string.listen_close), style = MaterialTheme.typography.titleLarge) }
    }
}
