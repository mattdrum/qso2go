// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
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
class HistoryRowTest {
    private val message = "KN4CRD: K4MBD GOOD EVENING OM TNX FER THE CALL. UR RST 599 599. " +
        "NAME HR IS JORDAN JORDAN. QTH HR IS VIRGINIA. HW?"

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val decode = HeardDecode(
            "01:12:00", message, "KN4CRD", null, null,
            band = "40m", mode = "JS8", dialMhz = "7.078", js8Speed = "Normal", utcDate = "20261214",
        )
        context.getSharedPreferences("heard_history", Context.MODE_PRIVATE).edit()
            .putString("entries", encodeHeardHistory(listOf(decode))).commit()
        SettingsStore.save(context, AppSettings(
            callsign = "K4MBD", defaultBand = "40m", defaultMode = "JS8",
            firstRunDone = true, compactHistory = true, groupByCallsign = false,
        ))
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun compactHistoryWrapsTheFullMessageInPortrait() {
        rule.onNodeWithText("History").performClick()
        assertFullMessage()
        rule.onNodeWithContentDescription("To you, 011200, KN4CRD, $message").assertIsDisplayed()
    }

    @Test fun compactReceiveWrapsTheFullMessageInPortrait() {
        rule.onNodeWithText("Receive").performClick()
        assertFullMessage()
    }

    private fun assertFullMessage() {
        val node = rule.onNodeWithText(message, useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayouts ->
            assertTrue(getLayouts(layouts))
        }
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
    }
}
