// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalNight = staticCompositionLocalOf { false }

private val darkScheme = darkColorScheme(
    background = Color(0xFF0E1114), surface = Color(0xFF1A1F24),
    primary = Color(0xFFE0A100), onBackground = Color(0xFFE8EEF2),
    onSurface = Color(0xFFE8EEF2), onPrimary = Color(0xFF0E1114),
    onSurfaceVariant = Color(0xFFB4C0C8), outline = Color(0xFF7D8A93),
    surfaceVariant = Color(0xFF232A31),
)

private val nightScheme = darkColorScheme(
    background = Color.Black, surface = Color(0xFF120404),
    primary = Color(0xFFB32020), onPrimary = Color.Black,
    onBackground = Color(0xFFC83A3A), onSurface = Color(0xFFC83A3A),
    onSurfaceVariant = Color(0xFF8E2A2A), outline = Color(0xFF5A1A1A),
    surfaceVariant = Color(0xFF1C0808),
    secondary = Color(0xFFC83A3A), secondaryContainer = Color(0xFF1C0808),
    onSecondaryContainer = Color(0xFFC83A3A), surfaceTint = Color(0xFFB32020),
)

@Composable
fun Qso2goTheme(night: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNight provides night) {
        MaterialTheme(colorScheme = if (night) nightScheme else darkScheme, content = content)
    }
}
