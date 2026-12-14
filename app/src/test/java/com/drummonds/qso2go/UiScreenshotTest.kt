// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Headless screenshots of the real screens (Robolectric native graphics). Output: build/outputs/ui-shots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UiScreenshotTest {
    private val seeded = run {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val rows = listOf(
            HeardDecode("12:30:15", "CQ K1ABC FN42", "K1ABC", "FN42", null, "20m", "FT8", "14.074", null, "20261214"),
            HeardDecode("12:30:30", "K1ABC W9XYZ -12", "W9XYZ", null, "-12", "20m", "FT8", "14.074", null, "20261214"),
            HeardDecode("12:30:45", "W9XYZ K1ABC RR73", "K1ABC", null, "RR73", "20m", "FT8", "14.074", null, "20261214"),
        )
        ctx.getSharedPreferences("heard_history", Context.MODE_PRIVATE).edit().putString("entries", encodeHeardHistory(rows)).commit()
        ctx.getSharedPreferences("adif_log", Context.MODE_PRIVATE).edit()
            .putString("records", "<CALL:5>K1ABC <QSO_DATE:8>20261214 <TIME_ON:6>123045 <BAND:3>20m <MODE:3>FT8 <FREQ:6>14.074 <APP_QSO2GO_MANUAL_UTC:1>Y <EOR>").commit()
        true
    }

    init { System.setProperty("roborazzi.test.record", "true") }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/outputs/ui-shots/$name.png")

    @Test fun tabs() {
        shot("01-main")
        rule.onNodeWithText("Receive").performClick(); rule.waitForIdle(); shot("02-receive")
        rule.onNodeWithText("History").performClick(); rule.waitForIdle(); shot("03-history")
        rule.onNodeWithText("Log").performClick(); rule.waitForIdle(); shot("04-log")
        rule.onNodeWithText("Map").performClick(); rule.waitForIdle(); shot("05-map")
    }

    private fun setState(name: String, value: Any?) {
        val field = MainActivity::class.java.getDeclaredField(name + "\$delegate")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        rule.runOnUiThread { (field.get(rule.activity) as androidx.compose.runtime.MutableState<Any?>).value = value }
        rule.mainClock.advanceTimeBy(400)
    }

    private fun screen(name: String) {
        rule.mainClock.advanceTimeBy(600)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        captureScreenRoboImage("build/outputs/ui-shots/$name.png")
    }

    @Test fun largeFont() {
        rule.mainClock.autoAdvance = false
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        rule.activityRule.scenario.recreate()
        rule.mainClock.advanceTimeBy(600)
        shot("20-main-font150")
        rule.onNodeWithText("Receive").performClick(); rule.mainClock.advanceTimeBy(400); shot("21-receive-font150")
        setState("showReceivers", true); screen("22-receivers-font150")
    }

    @Test fun states() {
        rule.mainClock.autoAdvance = false
        setState("state", EarState.Listening)
        setState("sourceLabel", "SDR Missoula, MT")
        setState("status", "FT8 bridge, not WSJT-X. 3 decodes")
        shot("10-main-listening")
        rule.onNodeWithText("Receive").performClick(); rule.mainClock.advanceTimeBy(400); shot("11-receive-listening")
        rule.onNodeWithText("Main").performClick(); rule.mainClock.advanceTimeBy(400)
        setState("showSourcePicker", true); screen("12-source-picker"); setState("showSourcePicker", false)
        setState("tuneSection", "Band"); setState("showTunePicker", true); screen("13-band-picker"); setState("showTunePicker", false)
        setState("showReceivers", true); screen("14-receiver-picker"); setState("showReceivers", false)
        setState("state", EarState.Idle)
        setState("showTools", true); shot("15-diagnostics")
        rule.onNodeWithText("Receive").performClick(); rule.mainClock.advanceTimeBy(400)
        setState("selectedHeard", decodeHeardHistory(encodeHeardHistory(listOf(HeardDecode("12:30:30", "K1ABC W9XYZ -12", "W9XYZ", null, "-12", "20m", "FT8", "14.074", null, "20261214")))).first())
        shot("16-receive-selected")
        setState("confirmLog", true); screen("17-confirm-log"); setState("confirmLog", false)
    }
}



