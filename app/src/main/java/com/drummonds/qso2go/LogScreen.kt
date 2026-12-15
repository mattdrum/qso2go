// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val LogTouchSize = 48.dp

@Composable
fun LogScreen(
    stored: String,
    query: String,
    onQuery: (String) -> Unit,
    onSave: (String) -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    listState: LazyListState,
) {
    val records = remember(stored) { splitAdifRecords(stored) }
    val rows = remember(records, query) {
        records.withIndex().filter { query.isBlank() || it.value.contains(query, ignoreCase = true) }
    }
    val hasLegacy = remember(records) { records.any { !hasAdifManualUtcMarker(it) } }
    var rawAdif by rememberSaveable { mutableStateOf(false) }
    var editingIndex by remember(stored) { mutableStateOf<Int?>(null) }

    val wide = rememberLayoutMode() == LayoutMode.Wide
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.log_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                )
                val search: @Composable (Modifier) -> Unit = { bounds ->
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQuery,
                        label = { Text(stringResource(R.string.log_search)) },
                        modifier = bounds,
                        singleLine = true,
                    )
                }
                val rawToggle: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .heightIn(min = LogTouchSize)
                            .toggleable(value = rawAdif, role = Role.Checkbox) { rawAdif = it },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = rawAdif, onCheckedChange = null)
                        Text(stringResource(R.string.log_raw))
                    }
                }
                if (wide) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        search(Modifier.weight(1f))
                        rawToggle()
                    }
                } else search(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onShare, Modifier.weight(1f).heightIn(min = LogTouchSize)) {
                        Text(stringResource(R.string.log_share))
                    }
                    Button(onExport, Modifier.weight(1f).heightIn(min = LogTouchSize)) {
                        Text(stringResource(R.string.log_export))
                    }
                }
                Text(stringResource(R.string.log_counts, rows.size, records.size), style = MaterialTheme.typography.bodySmall)
                if (hasLegacy) {
                    Text(stringResource(R.string.log_legacy_warning), style = MaterialTheme.typography.bodySmall)
                }
                if (!wide) rawToggle()
                if (rows.isEmpty()) {
                    Text(stringResource(if (query.isBlank()) R.string.log_empty else R.string.log_no_matches))
                }
            }
        }
        items(rows, key = { it.index }) { (index, record) ->
            QsoLogRow(record, rawAdif) { editingIndex = index }
        }
    }

    editingIndex?.let { index ->
        EditQsoDialog(
            record = records[index],
            onDismiss = { editingIndex = null },
            onSave = { updated ->
                editingIndex = null
                onSave(replaceAdifRecord(stored, index, updated))
            },
            onDelete = {
                editingIndex = null
                onSave(deleteAdifRecord(stored, index))
            },
        )
    }
}

@Composable
private fun QsoLogRow(record: String, rawAdif: Boolean, onClick: () -> Unit) {
    val fields = remember(record) { parseAdifFields(record) }
    val manualUtc = remember(record) { hasAdifManualUtcMarker(record) }
    val separator = stringResource(R.string.log_separator)
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = LogTouchSize)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (rawAdif) {
            Text(record + "<EOR>", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        } else {
            val dateTime = listOfNotNull(fields["QSO_DATE"], fields["TIME_ON"])
                .filter { it.isNotBlank() }.joinToString(" ")
            val contactTime = when {
                dateTime.isEmpty() -> null
                manualUtc -> stringResource(R.string.log_entered_time, dateTime)
                else -> dateTime
            }
            val call = fields["CALL"]?.takeIf { it.isNotBlank() } ?: stringResource(R.string.log_missing_call)
            Text(
                listOfNotNull(call, contactTime).joinToString(separator),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            val frequency = fields["FREQ"]?.takeIf { it.isNotBlank() }
            val frequencyText = frequency?.let { stringResource(R.string.log_frequency, it) }
            val details = listOfNotNull(fields["BAND"], adifDisplayMode(fields), frequencyText, fields["GRIDSQUARE"])
                .filter { it.isNotBlank() }
            if (details.isNotEmpty()) Text(details.joinToString(separator))

            val sent = fields["RST_SENT"].orEmpty()
            val received = fields["RST_RCVD"].orEmpty()
            val reports = if (sent.isNotBlank() || received.isNotBlank()) {
                val missing = stringResource(R.string.log_missing_report)
                stringResource(R.string.log_reports, sent.ifBlank { missing }, received.ifBlank { missing })
            } else null
            val notes = listOfNotNull(reports, fields["COMMENT"]?.takeIf { it.isNotBlank() })
            if (notes.isNotEmpty()) Text(notes.joinToString(separator))
        }
        if (!manualUtc) {
            Text(stringResource(R.string.log_legacy_tag), style = MaterialTheme.typography.labelSmall)
        }
    }
}

private enum class QsoField(@StringRes val label: Int, val keyboard: KeyboardType = KeyboardType.Text) {
    CALL(R.string.log_call),
    QSO_DATE(R.string.log_date, KeyboardType.Number),
    TIME_ON(R.string.log_time, KeyboardType.Number),
    BAND(R.string.log_band),
    MODE(R.string.log_mode),
    FREQ(R.string.log_freq, KeyboardType.Decimal),
    GRIDSQUARE(R.string.log_grid),
    RST_SENT(R.string.log_rst_sent),
    RST_RCVD(R.string.log_rst_rcvd),
    COMMENT(R.string.log_comment),
}

@Composable
private fun EditQsoDialog(
    record: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var fields by remember(record) { mutableStateOf(parseAdifFields(record)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val date = fields["QSO_DATE"].orEmpty()
    val time = fields["TIME_ON"].orEmpty()
    val call = fields["CALL"].orEmpty()
    val grid = fields["GRIDSQUARE"].orEmpty().trim().uppercase()
    val validDate = date.length == 8 &&
        runCatching { LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE) }.isSuccess
    val validTime = Regex("[0-9]{6}").matches(time) &&
        runCatching { LocalTime.of(time.take(2).toInt(), time.substring(2, 4).toInt(), time.takeLast(2).toInt()) }.isSuccess
    val validGrid = grid.isEmpty() || Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?").matches(grid)

    if (confirmDelete) {
        AlertDialog(
            modifier = pickerBounds(),
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.log_delete_confirm)) },
            confirmButton = {
                Button(onDelete, Modifier.heightIn(min = LogTouchSize)) { Text(stringResource(R.string.log_delete)) }
            },
            dismissButton = {
                TextButton({ confirmDelete = false }, Modifier.heightIn(min = LogTouchSize)) {
                    Text(stringResource(R.string.log_cancel))
                }
            },
        )
    } else {
        AlertDialog(
            modifier = pickerBounds(),
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.log_edit)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!hasAdifManualUtcMarker(record)) {
                        Text(stringResource(R.string.log_legacy_tag), style = MaterialTheme.typography.labelSmall)
                    }
                    for (field in QsoField.entries) {
                        val error = when (field) {
                            QsoField.QSO_DATE -> !validDate
                            QsoField.TIME_ON -> !validTime
                            QsoField.GRIDSQUARE -> !validGrid
                            QsoField.CALL -> call.isBlank()
                            else -> false
                        }
                        OutlinedTextField(
                            value = fields[field.name].orEmpty(),
                            onValueChange = { value ->
                                fields = LinkedHashMap(fields).apply { put(field.name, value) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(field.label)) },
                            isError = error,
                            singleLine = field != QsoField.COMMENT,
                            keyboardOptions = KeyboardOptions(keyboardType = field.keyboard),
                        )
                    }
                    TextButton({ confirmDelete = true }, Modifier.heightIn(min = LogTouchSize)) {
                        Text(stringResource(R.string.log_delete))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = LinkedHashMap(fields).apply {
                            put("CALL", call.trim())
                            if (containsKey("GRIDSQUARE")) put("GRIDSQUARE", grid)
                        }
                        onSave(buildAdifRecord(updated))
                    },
                    modifier = Modifier.heightIn(min = LogTouchSize),
                    enabled = call.isNotBlank() && validDate && validTime && validGrid,
                ) { Text(stringResource(R.string.log_save)) }
            },
            dismissButton = {
                TextButton(onDismiss, Modifier.heightIn(min = LogTouchSize)) {
                    Text(stringResource(R.string.log_cancel))
                }
            },
        )
    }
}
