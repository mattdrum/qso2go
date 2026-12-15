// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SetupScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun showSetup(onDone: () -> Unit = {}, onSkip: () -> Unit = {}, onGps: () -> Unit = {}) {
        var callsign by mutableStateOf("")
        var grid by mutableStateOf("")
        rule.setContent {
            Qso2goTheme(night = false) {
                SetupScreen(
                    callsign = callsign,
                    onCallsignChange = { callsign = it },
                    grid = grid,
                    onGridChange = { grid = it },
                    gpsNote = "",
                    onUpdateGps = onGps,
                    onDone = onDone,
                    onSkip = onSkip,
                )
            }
        }
    }

    @Test fun doneRequiresBothFieldsAndInputIsUppercase() {
        var completed = 0
        showSetup(onDone = { completed++ })
        val done = rule.onNodeWithText("Done")
        val call = rule.onNodeWithText("Callsign")
        val grid = rule.onNodeWithText("Grid")
        done.assertIsNotEnabled()
        call.performTextInput("bad")
        rule.onNodeWithText("Enter a callsign like K4MBD").assertExists()
        grid.performTextInput("em86")
        done.assertIsNotEnabled()
        rule.onNodeWithText("Skip for now").assertIsEnabled()
        grid.performTextReplacement("em8")
        call.performTextReplacement("k4mbd")
        call.assertTextContains("K4MBD")
        done.assertIsNotEnabled()
        grid.performTextReplacement("fn42pr7")
        grid.assertTextContains("FN42PR")
        rule.onNodeWithText("Skip for now").assertIsEnabled()
        done.assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1, completed) }
    }

    @Test fun skipAndGpsWorkWithEmptyFieldsAndControlsMeetMinimumHeight() {
        var skipped = 0
        var gpsRequests = 0
        showSetup(onSkip = { skipped++ }, onGps = { gpsRequests++ })
        for (label in listOf("Callsign", "Grid", "Update GPS", "Done", "Skip for now")) {
            rule.onNodeWithText(label).assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithText("Update GPS").assertIsEnabled().performClick()
        rule.onNodeWithText("Skip for now").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(1, gpsRequests)
            assertEquals(1, skipped)
        }
    }
}
