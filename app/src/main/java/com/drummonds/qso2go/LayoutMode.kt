// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

enum class LayoutMode { Compact, Wide }

fun layoutModeFor(widthDp: Int, heightDp: Int): LayoutMode =
    if (widthDp >= 600 && widthDp > heightDp * 1.3) LayoutMode.Wide else LayoutMode.Compact

@Composable
fun rememberLayoutMode(): LayoutMode = with(LocalConfiguration.current) {
    layoutModeFor(screenWidthDp, screenHeightDp)
}
