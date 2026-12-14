// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Cheap TalkBack/touch-target guards for the main screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UiSemanticsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun mainTabControlsHaveSpokenNamesAndMinimumTouchTargets() {
        for (name in listOf("Choose input source", "Choose public SDR receiver", "Choose dial frequency")) {
            rule.onNodeWithContentDescription(name).assertHasClickAction().assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithText("Start receive").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Station setup").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun menuButtonHasSpokenNameAndOpensReceive() {
        rule.onNodeWithContentDescription("Menu").assertHasClickAction().assertHeightIsAtLeast(48.dp)

        rule.openTab("Receive")

        rule.onNodeWithText("No decodes yet.").assertExists()
        rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true).assertExists()
    }

    @Test fun receiveTabShowsWaterfallDescriptionAndStartWhenIdle() {
        rule.openTab("Receive")
        rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true).assertExists()
        rule.onNodeWithText("Not receiving").assertExists()
    }
}
