// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TxPreviewShotsTest : ShotBase() {
    init {
        seedProposalShots("40m", "JS8")
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, SettingsStore.load(context).copy(showTxPreview = true, rxOffsetHz = 1234))
    }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    private fun sheetShot(name: String, label: String) {
        rule.mainClock.advanceTimeBy(500)
        ShadowLooper.idleMainLooper()
        // Material sheets have their own window, separate from the activity.
        val root = rule.onNodeWithText(label).fetchSemanticsNode().root as ViewRootForTest
        val bitmap = rule.runOnIdle {
            val view = root.view
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                rule.activity.window.decorView.draw(canvas)
                view.draw(canvas)
            }
        }
        bitmap.captureRoboImage("build/outputs/ui-shots/$name.png")
    }

    private fun filter(layout: String) {
        tab("Receive")
        rule.onNodeWithText("TX").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithTag("tx-bar-slot").assertHeightIsEqualTo(0.dp)
        val list = rule.onNodeWithTag("decode-list")
        val original = list.getUnclippedBoundsInRoot()
        shot("tx-on-$layout")
        tab("Settings")
        val toggle = rule.onNodeWithText("Show upcoming transmit controls")
        toggle.performScrollTo().assertIsOn().performClick().assertIsOff()
        assertEquals(false, SettingsStore.load(rule.activity).showTxPreview)
        rule.onNodeWithText("Close").performScrollTo().performClick()
        rule.onNodeWithText("TX").assertDoesNotExist()
        rule.onNodeWithTag("tx-bar-slot").assertDoesNotExist()
        assertEquals(original, list.getUnclippedBoundsInRoot())
        shot("tx-off-$layout")
    }

    @Test fun portrait() = filter("portrait")

    @Test @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun landscape() = filter("land")

    @Test @Config(qualifiers = "w700dp-h400dp-land-xxhdpi")
    fun narrowLandscape() = filter("narrow-land")

    private fun sheet(mode: String, suffix: String = "") {
        if (mode == "FT8") {
            setState("band", "20m")
            setState("dial", "14.074")
            setState("mode", mode)
        }
        tab("Receive")
        rule.onNodeWithText("TX").performClick()
        sheetShot("tx-sheet-$mode$suffix", "Transmit (coming soon)")
        rule.onNodeWithText("Transmit (coming soon)").assertIsDisplayed()
        rule.onNodeWithText("Transmit isn't built yet. These controls are a preview.").assertIsDisplayed()
        for (label in txPhrases(mode) + listOf("Message", "1234 Hz", "Enable TX", "Halt")) {
            rule.onNodeWithText(label).assertIsNotEnabled()
        }
    }

    @Test fun ft8Sheet() = sheet("FT8")
    @Test fun js8Sheet() = sheet("JS8")

    @Test @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun landscapeSheet() = sheet("JS8", "-land")

    private fun menu(preview: Boolean, history: Boolean) {
        val message = "KN4CRD: K4MBD GOOD EVENING"
        val rows = listOf(HeardDecode("01:12:00", message, "KN4CRD", null, null,
            "40m", "JS8", "7.078", "Normal", "20261214"))
        if (history) setState("heard", rows) else MainActivity.sessionHeard = rows
        setState("settings", SettingsStore.load(rule.activity).copy(showTxPreview = preview))
        tab(if (history) "History" else "Receive")
        if (history) rule.onNodeWithText("TX").assertDoesNotExist()
        rule.onNodeWithText(message).performTouchInput { longClick() }
        sheetShot(if (preview) "tx-menu-js8" else "tx-menu-copy", "Copy")
        for (label in listOf("Reply directed", "SNR?", "GRID?", "INFO?", "Open conversation")) {
            val action = rule.onNodeWithText(label)
            if (preview) action.assertIsNotEnabled() else action.assertDoesNotExist()
        }
        rule.onNodeWithText("Copy").assertIsEnabled().performClick()
        rule.runOnIdle {
            val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
            assertEquals(message, clipboard.primaryClip?.getItemAt(0)?.text.toString())
        }
    }

    @Test fun receiveMenu() = menu(preview = true, history = false)
    @Test fun historyCopyOnly() = menu(preview = false, history = true)
}
