// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun showSettings(diagnostics: DiagnosticsActions? = null) {
        rule.setContent {
            Qso2goTheme(night = false) {
                SettingsScreen(
                    settings = AppSettings(grid = "FN42pr", defaultInput = SourcePolicy.ONLINE_SDR),
                    onChange = {},
                    onUseLocation = {},
                    gpsNote = "GPS updated",
                    diagnostics = diagnostics,
                    onClose = {},
                )
            }
        }
    }

    // Compose UI 1.6 provides only equality and lower-bound width assertions.
    private fun SemanticsNodeInteraction.assertWidthIsAtMost(limit: Dp) {
        val width = with(rule.density) { fetchSemanticsNode().boundsInRoot.width.toDp() }
        assertTrue("Expected width at most $limit, got $width", width <= limit)
    }

    @Test fun compactGridFitsSixCharactersBesideGps() {
        showSettings()
        val grid = rule.onNodeWithText("FN42pr").assertIsDisplayed()
        val gps = rule.onNodeWithText("Update GPS").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        grid.assertWidthIsAtMost(199.dp)
        val field = grid.fetchSemanticsNode().boundsInRoot
        val button = gps.fetchSemanticsNode().boundsInRoot
        assertTrue(field.right <= button.left && button.center.y in field.top..field.bottom)
        val layouts = mutableListOf<TextLayoutResult>()
        grid.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.first { it.layoutInput.text.text == "FN42pr" }
        val padding = with(rule.density) { 32.dp.toPx() }
        assertTrue(text.getLineRight(0) <= field.width - padding)
        rule.onNodeWithText("GPS updated").assertIsDisplayed()
        rule.onNodeWithText("Use GPS once").assertDoesNotExist()
        rule.onNodeWithText("Use location once").assertDoesNotExist()
        rule.onNodeWithText("Default input · Online SDR").assertExists()
        rule.onNodeWithText("Diagnostics").assertDoesNotExist()
    }

    @Test fun skimmerChoicesShowDefaults() {
        showSettings()
        for (label in listOf("Max channels · 8", "Silence timeout · 30 s")) {
            rule.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        }
    }

    @Test fun diagnosticsStartCollapsedAndToggleTogether() {
        showSettings(DiagnosticsActions(true, true, {}, {}, {}, {}))
        val labels = listOf("Speaker test tone", "Decode FT8 fixture", "Decode JS8 fixture", "Decode FT4 WAV file…")
        val heading = rule.onNodeWithText("Diagnostics")
        for (label in labels) rule.onNodeWithText(label).assertDoesNotExist()
        heading.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        for (label in labels) {
            rule.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        }
        heading.performScrollTo().performClick()
        for (label in labels) rule.onNodeWithText(label).assertDoesNotExist()
    }
}
