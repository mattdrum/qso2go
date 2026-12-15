// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PickerScreenshotTest {
    init { System.setProperty("roborazzi.test.record", "true") }

    @get:Rule val rule = createComposeRule()

    private fun render(count: Int) {
        rule.setContent {
            Qso2goTheme(false) {
                Surface {
                    Box(Modifier.height(300.dp)) {
                        ScrollHintList(count) {
                            items(count) { index ->
                                Text(
                                    "Item ${index + 1}",
                                    Modifier.fillMaxWidth().height(36.dp)
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun shortListFits() {
        render(8)
        rule.onNodeWithTag("scroll-more-hint").assertDoesNotExist()
        rule.onNodeWithTag("scroll-bottom-fade").assertDoesNotExist()
        rule.onNodeWithTag("scroll-thumb").assertDoesNotExist()
        for (n in 1..8) rule.onNodeWithText("Item $n").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/picker-short.png")
    }

    @Test fun longListShowsHintsUntilEnd() {
        render(40)
        rule.onNodeWithTag("scroll-more-hint").assertIsDisplayed()
            .assertTextContains("more", substring = true)
        rule.onNodeWithTag("scroll-bottom-fade").assertIsDisplayed()
        rule.onNodeWithTag("scroll-thumb").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/picker-long.png")

        rule.onNodeWithTag("scroll-hint-list").performScrollToIndex(39)
        rule.onNodeWithText("Item 40").assertIsDisplayed()
        rule.onNodeWithTag("scroll-more-hint").assertDoesNotExist()
        rule.onNodeWithTag("scroll-bottom-fade").assertDoesNotExist()
    }

    @Test fun sheetComposes() {
        rule.setContent {
            Qso2goTheme(false) {
                PickerSheet("Options", onDismiss = {}) { Text("Item") }
            }
        }
        rule.waitForIdle()
    }
}
