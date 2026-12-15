// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

internal fun effectiveShowTxPreview(stored: Boolean?, debug: Boolean): Boolean = stored ?: debug

internal val AppSettings.txPreviewVisible: Boolean
    get() = effectiveShowTxPreview(showTxPreview, BuildConfig.DEBUG)

internal fun txPhrases(mode: String): List<String> = when (mode) {
    "FT8", "FT4" -> listOf("CQ", "Reply", "Report", "RR73", "73")
    "JS8" -> listOf("CQ", "HB", "SNR?", "GRID?", "INFO?", "73")
    "CW", "PSK31" -> listOf("CQ", "Call", "RST", "73", "SK")
    else -> emptyList()
}

internal fun replyActions(mode: String?): List<Int> = when (mode) {
    "FT8", "FT4" -> listOf(R.string.decode_reply, R.string.decode_start_qso)
    "JS8" -> listOf(R.string.decode_reply_directed, R.string.decode_snr_query,
        R.string.decode_grid_query, R.string.decode_info_query, R.string.decode_conversation)
    "CW", "PSK31" -> listOf(R.string.decode_use_call)
    else -> emptyList()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TxPreviewButton(mode: String, offsetHz: Int) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.sizeIn(minWidth = MinTouch, minHeight = MinTouch)) {
        Text("TX", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
    }
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.tx_preview_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.tx_preview_note))
            OutlinedTextField(value = "", onValueChange = {}, enabled = false,
                label = { Text(stringResource(R.string.decode_message)) }, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (phrase in txPhrases(mode)) {
                    AssistChip(onClick = {}, enabled = false, label = { Text(phrase) })
                }
            }
            OutlinedTextField(value = stringResource(R.string.tx_offset_hz, offsetHz), onValueChange = {},
                enabled = false, readOnly = true, label = { Text(stringResource(R.string.tx_offset)) },
                modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {}, enabled = false) { Text(stringResource(R.string.tx_enable)) }
                Button(onClick = {}, enabled = false) { Text(stringResource(R.string.tx_halt)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DecodeActionsSheet(item: HeardDecode, showPreview: Boolean, dismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (showPreview) {
                for (label in replyActions(item.mode)) {
                    DropdownMenuItem(text = { Text(stringResource(label)) }, enabled = false, onClick = {})
                }
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.decode_copy)) }, onClick = {
                clipboard.setText(AnnotatedString(item.text))
                dismiss()
            })
        }
    }
}
