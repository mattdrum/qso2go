// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, AppSettings(callsign = "K4MBD", grid = "EM86", firstRunDone = true))
        // Robolectric reuses the process between test classes; start each test with an empty session.
        MainActivity.sessionHeard = emptyList()
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun mainTabControlsHaveSpokenNamesAndMinimumTouchTargets() {
        for (name in listOf("Choose input source", "Choose Online SDR receiver", "Choose dial frequency")) {
            rule.onNodeWithContentDescription(name).assertHasClickAction().assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithText("Start receive").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Station setup").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun startReceiveOpensReceive() {
        rule.onNodeWithText("Start receive").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true).assertExists()
    }

    @Test fun headerStatusOpensReceive() {
        rule.onNodeWithContentDescription("Open Receive screen")
            .assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("Not receiving").assertExists()
        rule.onNodeWithText("Rx grid EM86 (station)").assertExists()
    }

    @Test fun invalidDialDisablesStartAndExplainsWhy() {
        val field = rule.onNode(hasSetTextAction())
        field.performClick().performTextReplacement("")
        field.performImeAction()
        rule.onNodeWithText("Start receive").assertIsNotEnabled()
        rule.onNodeWithText("Enter a valid dial frequency in MHz").assertExists()
        rule.openTab("Receive")
        rule.onNodeWithText("Start receive").assertIsNotEnabled()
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
