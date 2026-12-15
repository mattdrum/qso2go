// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
    onOpenSettings: () -> Unit,
    footer: @Composable () -> Unit = {},
) {
    DecodeResults(entries, mode, query, onQuery, settings, myCall,
        workedCalls, selected, onSelect, listState, groupByCall = settings.groupByCallsign,
        onOpenSettings = onOpenSettings,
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
                FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = settings.compactHistory,
                    onClick = { onSettings(settings.copy(compactHistory = !settings.compactHistory)) },
                    label = { Text(stringResource(R.string.history_compact)) },
                    leadingIcon = if (settings.compactHistory) ({ HistorySelectedCheck() }) else null,
                    colors = chipColors)
                FilterChip(modifier = Modifier.heightIn(min = 48.dp), selected = settings.groupByCallsign,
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

@Composable
private fun DecodeSearchRow(
    query: String,
    onQuery: (String) -> Unit,
    matches: Int,
    hidden: Int,
    showToMe: Boolean,
    toMe: Boolean,
    onToggleToMe: () -> Unit,
    previewButton: (@Composable () -> Unit)?,
    extraControls: (@Composable () -> Unit)?,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val active = query.isNotEmpty()
    val searchLabel = stringResource(R.string.decode_search)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = { expanded = !expanded }, modifier = Modifier.sizeIn(minWidth = MinTouch, minHeight = MinTouch)) {
            Icon(Icons.Default.Search, contentDescription = searchLabel,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (expanded) {
            val focus = remember { FocusRequester() }
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(focus),
                label = { Text(searchLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = {
                    IconButton(onClick = { onQuery(""); expanded = false }, modifier = Modifier.sizeIn(minWidth = MinTouch, minHeight = MinTouch)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.decode_clear_search))
                    }
                },
            )
            LaunchedEffect(focus) { focus.requestFocus() }
        }
        if (showToMe) {
            FilterChip(modifier = Modifier.heightIn(min = MinTouch), selected = toMe, onClick = onToggleToMe,
                label = { Text(stringResource(R.string.decode_to_me)) })
        }
        if (active) {
            Text(
                if (hidden > 0) stringResource(R.string.decode_filtered_matches, matches, hidden)
                else stringResource(R.string.decode_matches, matches),
                Modifier.widthIn(max = 88.dp), fontSize = 12.sp, lineHeight = 15.sp,
            )
        }
        previewButton?.invoke()
        if (!expanded && extraControls != null) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically) { extraControls() }
        }
    }
    if (expanded && extraControls != null) {
        Row(Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically) { extraControls() }
    }
}

@Composable
internal fun DecodeResults(
    entries: List<HeardDecode>,
    mode: String,
    query: String,
    onQuery: (String) -> Unit,
    settings: AppSettings,
    myCall: String,
    workedCalls: Set<String>,
    selected: HeardDecode?,
    onSelect: (HeardDecode) -> Unit,
    listState: LazyListState,
    onOpenSettings: () -> Unit,
    receive: Boolean = false,
    groupByCall: Boolean = false,
    title: @Composable () -> Unit = {},
    controls: (@Composable (Boolean) -> Unit)? = null,
    footer: @Composable () -> Unit,
) {
    var showAll by rememberSaveable(mode) { mutableStateOf(false) }
    var expandedKeys by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var toMe by rememberSaveable(myCall) { mutableStateOf(false) }
    val eligible = remember(entries, myCall, toMe) {
        if (toMe && myCall.isNotBlank()) filterToMe(entries, myCall) else entries
    }
    val matching = remember(eligible, query) {
        eligible.filter { item ->
            if (query.isBlank()) return@filter true
            val received = receiveClock(item.utc, item.utcDate)
            listOfNotNull(localClock(item.utc, item.utcDate), received, received?.replace(":", ""),
                item.utc, item.utc.replace(":", ""), item.band,
                item.mode, item.dialMhz, item.js8Speed, item.callsign, item.grid, item.report, item.text)
                .any { it.contains(query, ignoreCase = true) }
        }
    }
    val filter = HistoryFilter(settings.js8HideHeartbeats, settings.js8HideAutoReplies, settings.js8HideFragments)
    val (rows, hidden) = remember(matching, filter) { applyJs8Filter(matching, filter) }
    val visible = if (showAll) matching else rows
    val groups = remember(visible, groupByCall) { if (groupByCall) groupDecodes(visible) else emptyList() }
    val wide = rememberLayoutMode() == LayoutMode.Wide
    val compact = settings.compactHistory || (wide && controls == null)
    var menuItem by remember { mutableStateOf<HeardDecode?>(null) }
    menuItem?.let { item ->
        DecodeActionsSheet(item, settings.txPreviewVisible) { menuItem = null }
    }
    val decodeRow: @Composable (HeardDecode) -> Unit = { item ->
        if (compact) DecodeRowCompact(item, myCall, workedCalls, selected == item, { menuItem = item }) { onSelect(item) }
        else DecodeRowDetailed(item, myCall, selected == item, { menuItem = item }) { onSelect(item) }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        title()
        val extraControls: @Composable () -> Unit = {
            controls?.invoke(showAll)
            if (hidden > 0) {
                TextButton(modifier = Modifier.heightIn(min = MinTouch), onClick = { showAll = !showAll }) {
                    Text(stringResource(if (showAll) R.string.decode_restore_filters else R.string.decode_show_hidden))
                }
            }
        }
        DecodeSearchRow(
            query, onQuery, visible.size, if (showAll) 0 else hidden,
            showToMe = myCall.isNotBlank(), toMe = toMe, onToggleToMe = { toMe = !toMe },
            previewButton = if (receive && settings.txPreviewVisible) {
                { TxPreviewButton(mode, settings.rxOffsetHz) }
            } else null,
            extraControls = if (controls != null || hidden > 0) extraControls else null,
        )
        if (myCall.isBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.decode_to_me_hint), Modifier.weight(1f), fontSize = 12.sp)
                TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = onOpenSettings) { Text(stringResource(R.string.settings_title)) }
            }
        }
        if (compact) {
            Text(stringResource(rxLegendRes(LocalUseLocalTime.current)), fontSize = 11.sp, maxLines = 1)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("decode-list"), state = listState, verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 6.dp)) {
            if (visible.isEmpty()) {
                item {
                    Text(stringResource(if (query.isBlank() && entries.isEmpty()) R.string.decode_empty else R.string.decode_no_matches),
                        fontSize = 13.sp)
                }
            }
            if (groupByCall) {
                for (group in groups) {
                    val expanded = group.key in expandedKeys
                    item(key = group.key) {
                        DecodeGroupRow(group, compact, expanded, myCall, workedCalls, onLongClick = { menuItem = group.latest }) {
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
        footer()
    }
}

internal fun rxLegendRes(local: Boolean): Int =
    if (local) R.string.decode_rx_legend else R.string.decode_rx_legend_utc

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun DecodeGroupRow(
    group: DecodeGroup, compact: Boolean, expanded: Boolean, myCall: String, workedCalls: Set<String>,
    onLongClick: () -> Unit, onExpand: () -> Unit,
) {
    val latest = group.latest
    val age = decodeAgeLabel(group.lastHeard, latest.utcDate, LocalNowMs.current)
    val lastHeard = decodeClock(group.lastHeard, latest.utcDate, LocalUseLocalTime.current)
        .ifBlank { stringResource(R.string.decode_missing) }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .combinedClickable(onLongClick = onLongClick, role = Role.Button, onClickLabel = stringResource(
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
            if (age.isNotEmpty()) {
                val ago = stringResource(R.string.age_ago, age)
                Text(age, Modifier.padding(start = 8.dp).clearAndSetSemantics { contentDescription = ago },
                    color = decodeTextColor().copy(alpha = 0.7f), fontSize = 11.sp, maxLines = 1, softWrap = false)
            }
        }
        val directed = decodeAddressedToMe(latest, myCall)
        if (compact) {
            DecodeCompactContent(latest, directed, latest.callsign?.uppercase() in workedCalls, showAge = false)
        } else {
            val toYou = stringResource(R.string.decode_to_you)
            Text(
                displayHeardText(latest.text, latest.mode),
                modifier = if (directed) Modifier.fillMaxWidth().background(decodeTint(latest, true))
                    .semantics { contentDescription = toYou } else Modifier,
                color = if (directed) decodeTextColor() else Color.Unspecified,
                fontSize = 13.sp, softWrap = true, overflow = TextOverflow.Clip,
            )
        }
    }
}
