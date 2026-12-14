// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Review/README screenshots of History and Receive rows after the 0.9.1 row redesign and To me filter. */
abstract class ReviewShotBase(private val ft8: Boolean, private val night: Boolean = false) {
    init {
        System.setProperty("roborazzi.test.record", "true")
        seedReview(ft8, night)
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    fun shot(name: String) {
        settle()
        captureScreenRoboImage("build/outputs/review-shots/$name.png")
    }

    fun settle() {
        rule.mainClock.advanceTimeBy(500)
        ShadowLooper.idleMainLooper()
    }

    fun click(text: String, substring: Boolean = false) {
        rule.onAllNodesWithText(text, substring = substring)[0].performClick()
        settle()
    }

    fun expandJs8Group() = click("K4MBD ↔ KN4CRD", substring = true)
}

private fun seedReview(useFt8: Boolean, nightMode: Boolean) {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val ft8 = listOf(
        HeardDecode("12:30:15", "CQ K1ABC FN42", "K1ABC", "FN42", null, "20m", "FT8", "14.074", null, "20261214", -9, 0.2, 1210),
        HeardDecode("12:30:15", "K4MBD W9XYZ EM48", "W9XYZ", "EM48", null, "20m", "FT8", "14.074", null, "20261214", -15, 0.4, 1580),
        HeardDecode("12:30:30", "K1ABC W9XYZ -12", "W9XYZ", null, "-12", "20m", "FT8", "14.074", null, "20261214", 3, -0.1, 640),
        HeardDecode("12:30:45", "W9XYZ K1ABC RR73", "K1ABC", null, "RR73", "20m", "FT8", "14.074", null, "20261214", -4, 0.3, 1210),
        HeardDecode("12:31:00", "CQ DX JA1XYZ PM95", "JA1XYZ", "PM95", null, "20m", "FT8", "14.074", null, "20261214", -21, 1.1, 2240),
    )
    fun js8(t: String, text: String, call: String?) = HeardDecode(t, text, call, null, null, "40m", "JS8", "7.078", "Normal", "20261214")
    val js8 = listOf(
        js8("01:10:00", "VE7NHW: HB CN89", "VE7NHW"),
        js8("01:10:30", "WD5EED: @HB HEARTBEAT EM44", "WD5EED"),
        js8("01:11:00", "KC0CYR: CQ CQ CQ AP90", "KC0CYR"),
        js8("01:11:30", "KN4CRD: K4MBD SNR -08", "KN4CRD"),
        js8("01:12:00", "KN4CRD: K4MBD HOW COPY? GOOD EVENING", "KN4CRD"),
        js8("01:12:30", "K4MBD: KN4CRD FB SOLID COPY HERE IN TN", "K4MBD"),
        js8("01:13:00", "KN4CRD: K4MBD TNX 73", "KN4CRD"),
        js8("01:13:30", "KM4PVB: K?#", "KM4PVB"),
        js8("01:14:00", "WD5EED: @ALLCALL NET TONIGHT 0200Z ON 7.078", "WD5EED"),
    )
    ctx.getSharedPreferences("heard_history", Context.MODE_PRIVATE).edit().putString("entries", encodeHeardHistory(ft8 + js8)).commit()
    ctx.getSharedPreferences("adif_log", Context.MODE_PRIVATE).edit()
        .putString("records", "<CALL:5>K1ABC <QSO_DATE:8>20261214 <TIME_ON:6>123045 <BAND:3>20m <MODE:3>FT8 <FREQ:6>14.074 <GRIDSQUARE:4>FN42 <RST_SENT:3>-09 <RST_RCVD:3>-12 <APP_QSO2GO_MANUAL_UTC:1>Y <EOR>" +
            "<CALL:6>KN4CRD <QSO_DATE:8>20261214 <TIME_ON:6>011300 <BAND:3>40m <MODE:3>JS8 <FREQ:5>7.078 <COMMENT:16>Evening ragchew. <APP_QSO2GO_MANUAL_UTC:1>Y <EOR>").commit()
    SettingsStore.save(ctx, AppSettings(callsign = "K4MBD", grid = "EM86", defaultBand = if (useFt8) "20m" else "40m",
        defaultMode = if (useFt8) "FT8" else "JS8", nightMode = nightMode, firstRunDone = true))
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReviewShotsJs8Test : ReviewShotBase(ft8 = false) {
    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.openTab("History"); settle(); shot("history-js8")
        expandJs8Group(); shot("history-js8-expanded")
        click("To me"); shot("history-js8-tome")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReviewShotsFt8Test : ReviewShotBase(ft8 = true) {
    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.openTab("Receive"); settle(); shot("receive-ft8")
        rule.openTab("History"); settle(); shot("history-ft8")
        click("Group by call")
        click("CQ DX JA1XYZ PM95", substring = true); shot("history-ft8-selected-detail")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReviewShotsNightTest : ReviewShotBase(ft8 = false, night = true) {
    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.openTab("History"); settle(); expandJs8Group(); shot("history-js8-night")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land-xxhdpi")
class ReviewShotsLandscapeTest : ReviewShotBase(ft8 = false) {
    @Test fun shots() {
        rule.mainClock.autoAdvance = false
        rule.openTab("Receive"); settle(); shot("receive-js8-landscape")
        rule.openTab("History"); settle(); shot("history-js8-landscape")
    }
}
