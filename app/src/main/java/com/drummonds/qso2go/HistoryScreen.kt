// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    entries: List<HeardDecode>,
    band: String,
    mode: String,
    query: String,
    onQuery: (String) -> Unit,
    settings: AppSettings,
    onSettings: (AppSettings) -> Unit,
    myCall: String,
    workedCalls: Set<String>,
    selected: HeardDecode?,
    onSelect: (HeardDecode) -> Unit,
    listState: LazyListState,
    footer: @Composable () -> Unit = {},
) {
    DecodeResults(entries, mode, query, onQuery, stringResource(R.string.history_search), settings, myCall,
        workedCalls, selected, onSelect, listState, groupByCall = settings.groupByCallsign,
        title = {
            Text(stringResource(R.string.history_title, band, mode), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp).semantics { heading() })
        },
        controls = { showAll ->
            val chipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                FilterChip(selected = settings.compactHistory,
                    onClick = { onSettings(settings.copy(compactHistory = !settings.compactHistory)) },
                    label = { Text(stringResource(R.string.history_compact)) },
                    leadingIcon = if (settings.compactHistory) ({ HistorySelectedCheck() }) else null,
                    colors = chipColors)
                FilterChip(selected = settings.groupByCallsign,
                    onClick = { onSettings(settings.copy(groupByCallsign = !settings.groupByCallsign)) },
                    label = { Text(stringResource(R.string.history_group_by_call)) },
                    leadingIcon = if (settings.groupByCallsign) ({ HistorySelectedCheck() }) else null,
                    colors = chipColors)
                if (mode == "JS8" && !showAll && (settings.js8HideHeartbeats || settings.js8HideAutoReplies || settings.js8HideFragments)) {
                    Text(stringResource(R.string.history_clean_view), Modifier.padding(vertical = 16.dp), fontSize = 12.sp)
                }
            }
        },
        footer = footer,
    )
}

@Composable
private fun HistorySelectedCheck() {
    Text(stringResource(R.string.history_selected_check), Modifier.clearAndSetSemantics {})
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DecodeResults(
    entries: List<HeardDecode>,
    mode: String,
    query: String,
    onQuery: (String) -> Unit,
    queryLabel: String,
    settings: AppSettings,
    myCall: String,
    workedCalls: Set<String>,
    selected: HeardDecode?,
    onSelect: (HeardDecode) -> Unit,
    listState: LazyListState,
    groupByCall: Boolean = false,
    title: @Composable () -> Unit = {},
    controls: @Composable (Boolean) -> Unit = {},
    footer: @Composable () -> Unit,
) {
    var showAll by rememberSaveable(mode) { mutableStateOf(false) }
    var expandedKeys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val matching = remember(entries, query) {
        entries.filter { item ->
            query.isBlank() || listOfNotNull(localClock(item.utc, item.utcDate), receiveClock(item.utc, item.utcDate), item.utc, item.band,
                item.mode, item.dialMhz, item.js8Speed, item.callsign, item.grid, item.report, item.text)
                .any { it.contains(query, ignoreCase = true) }
        }
    }
    val filter = HistoryFilter(settings.js8HideHeartbeats, settings.js8HideAutoReplies, settings.js8HideFragments)
    val (rows, hidden) = remember(matching, filter) { applyJs8Filter(matching, filter) }
    val visible = if (showAll) matching else rows
    val groups = remember(visible, groupByCall) { if (groupByCall) groupDecodes(visible) else emptyList() }
    val compact = settings.compactHistory
    val decodeRow: @Composable (HeardDecode) -> Unit = { item ->
        if (compact) DecodeRowCompact(item, myCall, workedCalls, selected == item) { onSelect(item) }
        else DecodeRowDetailed(item, myCall, selected == item) { onSelect(item) }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        title()
        OutlinedTextField(value = query, onValueChange = onQuery, label = { Text(queryLabel) },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        controls(showAll)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hidden > 0 && !showAll) stringResource(R.string.decode_filtered_matches, visible.size, hidden)
                else stringResource(R.string.decode_matches, visible.size),
                Modifier.weight(1f), fontSize = 12.sp,
            )
            if (hidden > 0) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(stringResource(if (showAll) R.string.decode_restore_filters else R.string.decode_show_hidden))
                }
            }
        }
        if (compact) {
            Text(stringResource(R.string.decode_rx_legend), fontSize = 11.sp)
            if (mode == "JS8") Text(stringResource(R.string.decode_js8_legend), fontSize = 11.sp)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val tableWidth = maxOf(maxWidth, 280.dp, with(LocalDensity.current) { 12.sp.toDp() } * 24)
            val listModifier = if (compact && tableWidth > maxWidth) {
                Modifier.horizontalScroll(rememberScrollState()).width(tableWidth).fillMaxHeight()
            } else Modifier.fillMaxSize()
            LazyColumn(listModifier, state = listState, verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 6.dp)) {
                if (compact) stickyHeader { DecodeHeader() }
                if (visible.isEmpty()) {
                    item {
                        Text(stringResource(if (query.isBlank() && matching.isEmpty()) R.string.decode_empty else R.string.decode_no_matches),
                            fontSize = 13.sp)
                    }
                }
                if (groupByCall) {
                    for (group in groups) {
                        val expanded = group.key in expandedKeys
                        item(key = group.key) {
                            DecodeGroupRow(group, compact, expanded, myCall, workedCalls) {
                                expandedKeys = ArrayList(if (expanded) expandedKeys - group.key else expandedKeys + group.key)
                            }
                        }
                        if (expanded) {
                            items(group.thread) { item ->
                                Box(Modifier.padding(start = if (compact) 0.dp else 12.dp)) { decodeRow(item) }
                            }
                        }
                    }
                } else {
                    items(visible) { decodeRow(it) }
                }
            }
        }
        footer()
    }
}

@Composable
private fun DecodeGroupRow(
    group: DecodeGroup, compact: Boolean, expanded: Boolean, myCall: String, workedCalls: Set<String>, onExpand: () -> Unit,
) {
    val latest = group.latest
    val lastHeard = receiveClock(group.lastHeard, latest.utcDate) ?: stringResource(R.string.decode_missing)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 40.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(
                if (expanded) R.string.history_collapse_thread else R.string.history_expand_thread), onClick = onExpand)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val title = if (latest.callsign == null) displayHeardCall(null, latest.mode) else group.title
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.history_group_count, group.count), fontSize = 12.sp)
            if (!compact) Text(lastHeard, Modifier.padding(start = 8.dp), fontSize = 12.sp)
            Text(stringResource(if (expanded) R.string.history_expanded else R.string.history_collapsed),
                Modifier.padding(start = 8.dp), fontSize = 12.sp)
        }
        if (compact) {
            val directed = decodeAddressedToMe(latest, myCall)
            Row(Modifier.fillMaxWidth().background(decodeTint(latest, directed))) {
                DecodeCompactContent(latest, directed, latest.callsign?.uppercase() in workedCalls)
            }
        } else {
            Text(displayHeardText(latest.text, latest.mode), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
    }
}
