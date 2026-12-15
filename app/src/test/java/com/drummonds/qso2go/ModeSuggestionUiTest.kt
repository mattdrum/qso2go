// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModeSuggestionUiTest {
    @get:Rule val rule = createComposeRule()
    private val dial = mutableStateOf("14.230")
    private val mode = mutableStateOf("FT8")

    private fun show() {
        rule.setContent {
            Qso2goTheme(false) {
                ModeSuggestionChip(dial.value, mode.value) { mode.value = it }
            }
        }
    }

    @Test fun onlySwitchesOnClick() {
        show()
        rule.onNodeWithTag("mode-suggestion").assertIsDisplayed()
        rule.onNodeWithText("14.230 is an SSTV slot").assertExists()
        rule.runOnIdle { assertEquals("FT8", mode.value) }
        rule.onNodeWithTag("mode-suggestion-switch").assertHeightIsAtLeast(48.dp)
            .assertTextEquals("Switch to SSTV").performClick()
        rule.runOnIdle { assertEquals("SSTV", mode.value) }
        rule.onNodeWithTag("mode-suggestion").assertDoesNotExist()
    }

    @Test fun dismissalIsSpecificToDialAndSurvivesRecomposition() {
        dial.value = "14.074"
        show()
        rule.onNodeWithTag("mode-suggestion").assertDoesNotExist()
        rule.runOnIdle { dial.value = "14.230" }
        rule.onNodeWithTag("mode-suggestion-dismiss").assertHeightIsAtLeast(48.dp)
            .assertContentDescriptionEquals("Dismiss suggestion").performClick()
        rule.onNodeWithTag("mode-suggestion").assertDoesNotExist()
        rule.runOnIdle { dial.value = "7.078" }
        rule.onNodeWithTag("mode-suggestion").assertExists()
        rule.runOnIdle { dial.value = "14.230" }
        rule.onNodeWithTag("mode-suggestion").assertDoesNotExist()
        rule.runOnIdle { assertEquals("FT8", mode.value) }
    }
}
