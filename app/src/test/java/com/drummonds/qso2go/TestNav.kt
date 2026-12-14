// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick

internal fun ComposeContentTestRule.openTab(name: String) {
    onAllNodesWithContentDescription("Menu", useUnmergedTree = true)[0].performClick()
    // Screenshot tests freeze the clock, so drive both popup transitions explicitly.
    if (!mainClock.autoAdvance) mainClock.advanceTimeBy(250)
    waitForIdle()

    onNode(hasText(name) and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
    if (!mainClock.autoAdvance) mainClock.advanceTimeBy(250)
    waitForIdle()
}
