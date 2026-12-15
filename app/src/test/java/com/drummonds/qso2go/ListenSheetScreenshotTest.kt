// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.listen.*
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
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
class ListenSheetScreenshotTest {
    init { System.setProperty("roborazzi.test.record", "true") }
    @get:Rule val rule = createComposeRule()

    @Test fun mic() = sheet("mic", ListenSourceKind.MIC, ListenMode.USB)
    @Test fun kiwiAm() = sheet("kiwi-am", ListenSourceKind.KIWI, ListenMode.AM)
    @Test fun kiwiCw() = sheet("kiwi-cw", ListenSourceKind.KIWI, ListenMode.CW)
    @Test fun usbWfm() = sheet("usb-wfm", ListenSourceKind.USB_IQ, ListenMode.WFM)

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun sheet(name: String, input: ListenSourceKind, choice: ListenMode) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = ListenController(context).apply {
            source = input
            mode = choice
            enabled = true
        }
        rule.setContent { Qso2goTheme(false) { ListenSheet(controller) {} } }
        for (tag in listOf("listen-sheet", "listen-switch", "listen-volume", "listen-mute")) {
            rule.onNodeWithTag(tag).assertIsDisplayed()
        }
        rule.onNodeWithTag("listen-switch").assertIsOn()
        for (mode in ListenMode.entries) {
            val node = rule.onNodeWithTag("listen-mode-${mode.label}").assertIsDisplayed()
            if (availableOn(input, mode)) node.assertIsEnabled().assertHasClickAction()
            else {
                node.assertIsNotEnabled().performTouchInput { click() }
                rule.runOnIdle { assertEquals(choice, controller.mode) }
            }
        }
        rule.onNodeWithTag("listen-mode-${choice.label}").assertIsSelected()
        for (width in CW_WIDTHS) {
            val node = rule.onNodeWithTag("listen-cw-$width")
            if (choice == ListenMode.CW) node.assertIsDisplayed() else node.assertDoesNotExist()
        }
        val hint = rule.onNodeWithText(context.getString(R.string.listen_mic_hint))
        if (input == ListenSourceKind.MIC) hint.assertIsDisplayed() else hint.assertDoesNotExist()
        rule.waitForIdle()
        captureScreenRoboImage("build/outputs/ui-shots/listen-$name.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ListenReceiveScreenshotTest {
    init {
        System.setProperty("roborazzi.test.record", "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, AppSettings(
            callsign = "K4MBD", grid = "EM86", firstRunDone = true, defaultInput = SourcePolicy.USB_SDR,
        ))
        context.getSharedPreferences("listen_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun receive() {
        rule.openTab("Receive")
        val chip = rule.onNodeWithTag("listen-chip")
        chip.assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertTextEquals("Listen")
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/listen-off.png")
        chip.performClick()
        rule.onNodeWithTag("listen-switch").assertIsOff().performClick()
        rule.onNodeWithTag("listen-switch").assertIsOn()
        rule.onNodeWithTag("listen-sheet").performTouchInput { swipeDown() }
        rule.onNodeWithTag("listen-sheet").assertDoesNotExist()
        chip.assertTextEquals("Listen · USB")
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/listen-on.png")
        chip.performClick()
        rule.onNodeWithTag("listen-mode-AM").performClick()
        rule.onNodeWithTag("listen-sheet").performTouchInput { swipeDown() }
        rule.onNodeWithText("Decoders paused while listening in AM").assertIsDisplayed()
    }
}
