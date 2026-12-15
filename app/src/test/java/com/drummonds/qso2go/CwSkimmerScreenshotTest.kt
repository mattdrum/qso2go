// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
class CwSkimmerScreenshotTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    init {
        System.setProperty("roborazzi.test.record", "true")
        SettingsStore.save(context, AppSettings(callsign = "K4MBD", grid = "EM86", firstRunDone = true,
            defaultMode = "CW", waterfallCompact = true))
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun row(id: Int, hz: Double, rate: Double, snr: Double, text: String, idle: Boolean = false) =
        SkimRow(SkimChannel(id, SkimMode.CW, hz, rate, snr,
            if (idle) SkimChannelState.Idle else SkimChannelState.Active, 0.0, 12.0), text)

    @Test fun autoRowsAndTuneToManual() {
        rule.openTab("Receive")
        rule.onNodeWithTag("cw-mode-toggle").assertIsDisplayed()
        rule.onNodeWithText("Auto").assertIsSelected()
        rule.onNodeWithText("Listening for CW signals…").assertIsDisplayed()
        val snapshot = SkimSnapshot(listOf(
            row(1, 455.0, 16.0, 9.0, "CQ CQ DE W1AW W1AW K"),
            row(2, 612.0, 18.0, 14.0, "K4MBD DE N7ABC TNX FER CALL UR RST 579 579 QTH SEATTLE WA NAME IS SAM BK"),
            row(3, 700.0, 21.0, 20.0, "CQ DX DE VE3XYZ VE3XYZ K"),
            row(4, 835.0, 25.0, 7.0, "TU 73 SK", idle = true),
            row(5, 1080.0, 19.0, 12.0, "DE G4ABC G4ABC PSE K"),
        ))
        var target: ChannelTarget? = null
        rule.runOnUiThread {
            val field = MainActivity::class.java.getDeclaredField("skimSnapshot\$delegate")
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (field.get(rule.activity) as MutableState<SkimSnapshot>).value = snapshot
            val listener = MainActivity::class.java.getDeclaredField("replyTargetListener")
            listener.isAccessible = true
            listener.set(rule.activity, ReplyTargetListener { target = it })
        }
        for (id in 1..5) rule.onNodeWithTag("skim-row-$id").assertIsDisplayed()
        rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/cw-auto.png")
        rule.onNodeWithTag("skim-row-2").performClick()
        rule.onNodeWithText("Manual").assertIsSelected()
        rule.onNodeWithText("AFC on").assertIsDisplayed()
        assertEquals(ChannelTarget(SkimMode.CW, 612.0), target)
        assertEquals(612.0, rule.activity.targetOffsetHz, 0.0)
        assertFalse(SettingsStore.load(context).cwAuto)
    }

    // Robolectric does not dispatch synthetic touch events to the waterfall's detectTapGestures
    // (an existing Manual-mode tap fails the same way), so this drives the same tune callback
    // through the waterfall's accessibility SetProgress action.
    @Test fun waterfallTuneLocksManualAtAudioOffset() {
        rule.openTab("Receive")
        rule.onNode(androidx.compose.ui.test.hasContentDescription("", substring = true) and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("waterfall-panel")))
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1500f) }
        rule.onNodeWithText("Manual").assertIsSelected()
        assertEquals(1500.0, rule.activity.targetOffsetHz, 3.0)
        assertFalse(SettingsStore.load(context).cwAuto)
    }

    @Test fun manualControlsAndToggleBackToAuto() {
        rule.openTab("Receive")
        rule.onNodeWithTag("cw-mode-toggle").assertIsDisplayed()
        rule.onNodeWithText("Manual").performClick().assertIsSelected()
        rule.onNodeWithText("AFC on").assertIsDisplayed()
        assertFalse(SettingsStore.load(context).cwAuto)
        rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Carrier 700 Hz"))
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/cw-manual.png")
        rule.onNodeWithText("Auto").performClick().assertIsSelected()
        rule.onNodeWithText("Listening for CW signals…").assertIsDisplayed()
        assertTrue(SettingsStore.load(context).cwAuto)
    }
}
