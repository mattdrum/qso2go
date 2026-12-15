// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Optional replacement for wide-layout decodes, such as the SSTV image pane. */
internal val LocalReceiveRightPaneOverride = compositionLocalOf<(@Composable () -> Unit)?> { null }

/**
 * The future TX feature will provide a Tx/Halt button, message entry and TX offset readout.
 * Null today, so the bar takes no space.
 */
internal val LocalReceiveTxBar = compositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
internal fun ReceiveTxBarSlot() {
    val content = LocalReceiveTxBar.current
    val slot = Modifier.testTag("tx-bar-slot").fillMaxWidth()
    Box(if (content == null) slot else slot.navigationBarsPadding().imePadding()) {
        content?.invoke()
    }
}
