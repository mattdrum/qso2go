// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val headerTabs = listOf(
    "Main" to R.string.header_main,
    "Receive" to R.string.header_receive,
    "History" to R.string.header_history,
    "Log" to R.string.header_log,
    "Map" to R.string.header_map,
)

@Composable
internal fun AppHeader(
    settings: AppSettings,
    activeTab: String,
    band: String,
    mode: String,
    dial: String,
    state: EarState,
    sourceLabel: String,
    wide: Boolean,
    onTab: (String) -> Unit,
    onNightToggle: () -> Unit,
    onSettings: () -> Unit,
    onToggleTime: () -> Unit,
    onStop: () -> Unit,
    health: HealthState = HealthState.Healthy,
    onStatusClick: () -> Unit = {},
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val active = state != EarState.Idle
    val headerStatus = SourceHealth.headerStatus(
        listening = state == EarState.Listening,
        playing = state == EarState.Playing,
        health = health,
    )
    val menu: @Composable () -> Unit = {
        val menuLabel = stringResource(R.string.menu_button)
        val menuState = stringResource(if (menuOpen) R.string.menu_expanded else R.string.menu_collapsed)
        Box {
            IconButton(
                onClick = { menuOpen = !menuOpen },
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = menuLabel
                    stateDescription = menuState
                },
            ) {
                Text("☰", Modifier.clearAndSetSemantics {}, fontSize = 22.sp)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                headerTabs.forEach { (tab, label) ->
                    val current = tab == activeTab
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(label), fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
                        },
                        trailingIcon = if (current) {
                            { Text("✓", Modifier.clearAndSetSemantics {}) }
                        } else null,
                        onClick = {
                            menuOpen = false
                            onTab(tab)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = current },
                    )
                }
                HorizontalDivider()
                val nightDescription = stringResource(if (settings.nightMode) R.string.night_mode_on else R.string.night_mode_off)
                DropdownMenuItem(
                    text = { Text(stringResource(if (settings.nightMode) R.string.night_toggle_day else R.string.night_toggle_night)) },
                    onClick = {
                        menuOpen = false
                        onNightToggle()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = nightDescription },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    onClick = {
                        menuOpen = false
                        onSettings()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
    val station: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            if (settings.callsign.isBlank()) stringResource(R.string.station_title)
            else stringResource(R.string.station_title_with_callsign, settings.callsign),
            modifier, color = colors.primary, fontFamily = FontFamily.Monospace,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    val tuning: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            stringResource(R.string.landscape_tuning, band, mode, dial),
            modifier, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    val source: @Composable (Modifier) -> Unit = { modifier ->
        Text(sourceLabel, modifier, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val clockAndState: @Composable () -> Unit = {
        val openReceive = stringResource(R.string.header_status_open_receive)
        StatusClock(local = settings.useLocalTime, onToggle = onToggleTime)
        Text(
            stringResource(when (headerStatus) {
                HeaderStatus.Listening -> R.string.landscape_listening
                HeaderStatus.Playing -> R.string.landscape_playing
                HeaderStatus.Idle -> R.string.landscape_idle
                HeaderStatus.Connecting -> R.string.header_connecting
                HeaderStatus.NoSignal -> R.string.header_no_signal
            }),
            Modifier.clickable(role = Role.Button, onClick = onStatusClick)
                .minimumInteractiveComponentSize()
                .semantics {
                    contentDescription = openReceive
                    liveRegion = LiveRegionMode.Polite
                },
            color = when (headerStatus) {
                HeaderStatus.Listening -> if (LocalNight.current) colors.onSurface else Color(0xFF4CD964)
                HeaderStatus.Playing -> colors.primary
                HeaderStatus.Idle -> colors.onSurface
                HeaderStatus.Connecting -> colors.tertiary
                HeaderStatus.NoSignal -> colors.error
            },
            fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    val stop: @Composable () -> Unit = {
        val description = stringResource(R.string.landscape_stop_receiving)
        Button(
            onClick = onStop,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Text(stringResource(R.string.listening_stop), maxLines = 1)
        }
    }

    val rowSpacing = Arrangement.spacedBy(6.dp)
    Column(
        Modifier.fillMaxWidth().background(colors.surface).statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(horizontal = 8.dp, vertical = 1.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = rowSpacing,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            menu()
            station(Modifier.weight(1f))
            if (wide) {
                tuning(Modifier.weight(1.3f))
                if (active) source(Modifier.weight(0.8f))
            }
            clockAndState()
            if (wide && active) stop()
        }
        if (!wide) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val sourceWidth = maxWidth * 0.4f
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    horizontalArrangement = rowSpacing,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tuning(Modifier.weight(1f))
                    if (active) {
                        source(Modifier.widthIn(max = sourceWidth))
                        stop()
                    }
                }
            }
        }
    }
}
