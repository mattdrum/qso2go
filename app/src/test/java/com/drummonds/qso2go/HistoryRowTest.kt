// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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

    private val decode: HeardDecode

    init {
        MainActivity.sessionHeard = emptyList()
        val context = ApplicationProvider.getApplicationContext<Context>()
        decode = HeardDecode(
            "01:12:00", message, "KN4CRD", null, null,
            band = "40m", mode = "JS8", dialMhz = "7.078", js8Speed = "Normal", utcDate = "20261214",
        )
        context.getSharedPreferences("heard_history", Context.MODE_PRIVATE).edit()
            .putString("entries", encodeHeardHistory(listOf(decode))).commit()
        SettingsStore.save(context, AppSettings(
            callsign = "K4MBD", defaultBand = "40m", defaultMode = "JS8",
            firstRunDone = true, compactHistory = true, groupByCallsign = false, useLocalTime = false,
        ))
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun compactHistoryWrapsTheFullMessageInPortrait() {
        rule.openTab("History")
        assertFullMessage()
        rule.onNodeWithContentDescription("To you, 01:12:00, KN4CRD, $message", substring = true).assertIsDisplayed()
    }

    @Test fun compactReceiveWrapsTheFullMessageInPortrait() {
        rule.openTab("Receive")
        rule.onNodeWithText(message, useUnmergedTree = true).assertDoesNotExist()
        rule.runOnIdle {
            val receive = MainActivity::class.java.getDeclaredMethod("addReceivedDecodes", List::class.java)
            receive.isAccessible = true
            receive.invoke(rule.activity, listOf(decode))
        }
        assertFullMessage()
        rule.activityRule.scenario.recreate()
        rule.openTab("Receive")
        assertFullMessage()
    }

    @Test fun searchFiltersUntilCleared() {
        rule.openTab("History")
        val search = rule.onNodeWithContentDescription("Search decodes")
        val field = rule.onNode(hasSetTextAction())
        val count = rule.onNodeWithText("matches", substring = true)
        field.assertDoesNotExist()
        count.assertDoesNotExist()
        search.performClick()
        field.assertIsDisplayed().assertIsFocused()
        count.assertDoesNotExist()
        field.performTextInput("ZZZZ")
        rule.onNodeWithText("0 matches").assertIsDisplayed()
        rule.onNodeWithText("No matching decodes.").assertIsDisplayed()
        search.performClick()
        field.assertDoesNotExist()
        rule.onNodeWithText("0 matches").assertIsDisplayed()
        search.performClick()
        rule.onNodeWithContentDescription("Clear search").performClick()
        field.assertDoesNotExist()
        count.assertDoesNotExist()
        search.assertIsDisplayed()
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
