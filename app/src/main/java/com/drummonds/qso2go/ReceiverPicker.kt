// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.drummonds.qso2go.map.LatLon
import com.drummonds.qso2go.map.ReceiverDot
import com.drummonds.qso2go.map.ReceiverMap
import kotlin.math.roundToInt

@Composable
internal fun ReceiverPicker(
    listings: List<KiwiListing>,
    loading: Boolean,
    note: String,
    selectedHost: String,
    myLat: Double?,
    myLon: Double?,
    onChoose: (KiwiListing) -> Unit,
    onAutomatic: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    var mapView by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val open = remember(listings) { listings.filter { it.open } }
    val matches = remember(open, query) { filterReceivers(open, query) }
    val rows = remember(matches, myLat, myLon, mapView) {
        if (mapView) emptyList() else sortReceiversByDistance(matches, myLat, myLon)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, mapView) { listState.scrollToItem(0) }

    val wide = rememberLayoutMode() == LayoutMode.Wide
    val controls: @Composable () -> Unit = {
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    if (note.isBlank()) stringResource(R.string.rp_loading) else note,
                    Modifier.padding(start = 8.dp),
                )
            }
        }
        FilterChip(
            selected = selectedHost.isEmpty(),
            onClick = onAutomatic,
            label = { Text(stringResource(R.string.rp_automatic)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!mapView, { mapView = false }, { Text(stringResource(R.string.rp_view_list)) },
                modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(mapView, { mapView = true }, { Text(stringResource(R.string.rp_view_map)) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.rp_search)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
    }
    val receiverMap = remember {
        movableContentOf<Modifier, @Composable (Modifier) -> Unit> { bounds, content -> content(bounds) }
    }
    val mapContent: @Composable (Modifier) -> Unit = { bounds ->
        val dots = remember(matches) {
            matches.mapNotNull { row ->
                if (row.lat == null || row.lon == null) return@mapNotNull null
                ReceiverDot(row.host, row.name, LatLon(row.lat, row.lon), row.users, row.usersMax)
            }
        }
        if (dots.isEmpty()) {
            Text(stringResource(R.string.rp_no_locations))
        } else {
            ReceiverMap(
                receivers = dots,
                myPosition = if (myLat != null && myLon != null) LatLon(myLat, myLon) else null,
                selectedHost = selectedHost,
                onSelect = { host -> matches.firstOrNull { it.host == host }?.let(onChoose) },
                modifier = bounds,
            )
        }
    }
    val results: @Composable (Modifier) -> Unit = { bounds ->
        if (wide && mapView && matches.isNotEmpty()) {
            receiverMap(bounds, mapContent)
        } else {
            LazyColumn(
                state = listState,
                modifier = bounds,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!wide) item { controls() }
                when {
                    matches.isEmpty() -> if (!loading) item {
                        Text(stringResource(if (open.isEmpty()) R.string.rp_no_receivers else R.string.rp_no_matches))
                    }
                    mapView -> item { receiverMap(Modifier.fillMaxWidth().height(300.dp), mapContent) }
                    else -> items(rows) { row ->
                        ReceiverListItem(row, row.listing.host == selectedHost) { onChoose(row.listing) }
                    }
                }
            }
        }
    }
    val bounds = pickerBounds()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = !wide)) {
        Surface(bounds.testTag("receiver-picker"), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.rp_title, open.size), style = MaterialTheme.typography.titleLarge)
                if (wide) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            Modifier.width(206.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) { controls() }
                        results(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    results(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 580.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onRefresh, modifier = Modifier.heightIn(min = 48.dp), enabled = !loading) { Text(stringResource(R.string.rp_refresh)) }
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.rp_close)) }
                }
            }
        }
    }
}

@Composable
private fun ReceiverListItem(row: ReceiverRow, selected: Boolean, onClick: () -> Unit) {
    val listing = row.listing
    val place = listing.place.takeUnless { it == "Unknown" }.orEmpty()
    val country = listing.country.takeUnless { it == "Unknown" }.orEmpty()
    val location = when {
        place.isBlank() -> country
        country.isBlank() || country == place -> place
        else -> stringResource(R.string.rp_place, place, country)
    }
    val details = listOfNotNull(
        row.distanceKm?.let { stringResource(R.string.rp_row_distance, it.roundToInt()) },
        if (listing.usersMax > 0) stringResource(R.string.rp_row_users, listing.users, listing.usersMax) else null,
        formatBandCoverage(listing.bands).ifEmpty { null },
    ).joinToString(stringResource(R.string.rp_separator))
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(8.dp)) {
            Text(listing.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (location.isNotBlank()) Text(location, style = MaterialTheme.typography.bodyMedium)
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall)
        }
    }
}
