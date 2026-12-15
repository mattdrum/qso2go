// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.compositionLocalOf

val LocalUseLocalTime = compositionLocalOf { true }
val LocalNowMs = compositionLocalOf { System.currentTimeMillis() }
