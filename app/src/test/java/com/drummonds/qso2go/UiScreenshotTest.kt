// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        SettingsStore.save(ctx, AppSettings(callsign = "K4MBD", grid = "EM86", firstRunDone = true))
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
        rule.openTab("Receive"); rule.waitForIdle(); shot("02-receive")
        rule.openTab("History"); rule.waitForIdle(); shot("03-history")
        rule.openTab("Log"); rule.waitForIdle(); shot("04-log")
        rule.openTab("Map"); rule.waitForIdle(); shot("05-map")
    }

    private fun setState(name: String, value: Any?) {
        val field = MainActivity::class.java.getDeclaredField(name + "\$delegate")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        rule.runOnUiThread { (field.get(rule.activity) as androidx.compose.runtime.MutableState<Any?>).value = value }
        rule.mainClock.advanceTimeBy(400)
    }

    private fun screen(name: String) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(600)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        captureScreenRoboImage("build/outputs/ui-shots/$name.png")
    }

    @Test fun setupAndPickers() {
        rule.mainClock.autoAdvance = false
        setState("online", true)
        screen("30-setup-idle")
        setState("online", false)
        setState("inputSource", SourcePolicy.ONLINE_SDR)
        screen("31-setup-offline")
        setState("online", true)
        setState("mode", "JS8")
        setState("dial", "14.078")
        setState("dialBanner", matchFrequency("14.078").banner)
        setState("tuneSection", "Mode")
        setState("showTunePicker", true)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        screen("32-mode-sheet")
        rule.onNodeWithText("JS8 SPEED").assertIsDisplayed()
    }

    @Test fun receiverViews() {
        rule.mainClock.autoAdvance = false
        setState("online", true)
        setState("inputSource", SourcePolicy.ONLINE_SDR)
        setState("receiversLoading", false)
        setState("listings", listOf(
            KiwiListing("tn.example", 8073, "Smoky Mountains", "USA", "Knoxville", 35.96, -83.92, 1, 4, true),
            KiwiListing("mt.example", 8073, "Big Sky", "USA", "Missoula", 46.87, -114.0, 2, 8, true),
            KiwiListing("uk.example", 8073, "South Coast", "UK", "Brighton", 50.82, -0.14, 3, 4, true),
        ))
        setState("showReceivers", true)
        screen("33-receiver-list")
        rule.onNodeWithText("Map").performClick()
        screen("34-receiver-map")
    }

    @Test fun firstRun() {
        rule.mainClock.autoAdvance = false
        SettingsStore.save(rule.activity, AppSettings())
        rule.activityRule.scenario.recreate()
        screen("35-first-run")
    }

    @Test fun receiveWithAge() {
        rule.mainClock.autoAdvance = false
        val now = System.currentTimeMillis()
        setState("heard", listOf(15L, 90L, 420L).mapIndexed { index, seconds ->
            val time = now - seconds * 1000
            val call = listOf("K1ABC", "W9XYZ", "JA1XYZ")[index]
            HeardDecode(utcAt(time), "CQ $call FN42", call, "FN42", null, "20m", "FT8", "14.074",
                utcDate = utcDateAt(time), snrDb = -10 + index)
        })
        rule.openTab("Receive")
        screen("36-receive-age")
    }

    @Test fun largeFont() {
        rule.mainClock.autoAdvance = false
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        rule.activityRule.scenario.recreate()
        rule.mainClock.advanceTimeBy(600)
        shot("20-main-font150")
        rule.openTab("Receive"); rule.mainClock.advanceTimeBy(400); shot("21-receive-font150")
        setState("showReceivers", true); screen("22-receivers-font150")
    }

    @Test fun bandSheet() {
        rule.mainClock.autoAdvance = false
        setState("tuneSection", "Band")
        setState("showTunePicker", true)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        screen("13-band-picker")
        rule.onNodeWithTag("scroll-hint-list").assertIsDisplayed()
    }

    @Test fun diagnostics() {
        rule.openTab("Settings")
        rule.onNodeWithText("Diagnostics").performScrollTo().performClick()
        rule.onNodeWithText("Decode JS8 fixture").performScrollTo()
        shot("15-diagnostics")
    }

    @Test fun states() {
        rule.mainClock.autoAdvance = false
        setState("inputSource", SourcePolicy.ONLINE_SDR)
        setState("online", true)
        setState("state", EarState.Listening)
        setState("sourceLabel", "SDR Missoula, MT")
        setState("status", "FT8 bridge, not WSJT-X. 3 decodes")
        shot("10-main-listening")
        rule.openTab("Receive"); rule.mainClock.advanceTimeBy(400); shot("11-receive-listening")
        rule.openTab("Main"); rule.mainClock.advanceTimeBy(400)
        setState("showSourcePicker", true); screen("12-source-picker"); setState("showSourcePicker", false)
        setState("showReceivers", true); screen("14-receiver-picker"); setState("showReceivers", false)
        setState("state", EarState.Idle)
        rule.openTab("Receive"); rule.mainClock.advanceTimeBy(400)
        setState("selectedHeard", decodeHeardHistory(encodeHeardHistory(listOf(HeardDecode("12:30:30", "K1ABC W9XYZ -12", "W9XYZ", null, "-12", "20m", "FT8", "14.074", null, "20261214")))).first())
        shot("16-receive-selected")
        setState("confirmLog", true); screen("17-confirm-log"); setState("confirmLog", false)
    }
}



