// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ReadmeShotsTest {
    init {
        System.setProperty("roborazzi.test.record", "true")
        seed()
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun captureReadmeShots() {
        rule.mainClock.autoAdvance = false
        capture("r01-main")
        rule.onNodeWithText("History").performClick()
        capture("r02-history-js8")
        rule.onNodeWithText("Log").performClick()
        capture("r03-log")
        rule.onNodeWithText("Settings").performClick()
        capture("r04-settings")
    }

    private fun capture(name: String) {
        rule.mainClock.advanceTimeBy(500)
        ShadowLooper.idleMainLooper()
        captureScreenRoboImage("build/outputs/readme-shots/$name.png")
    }

    private fun seed() {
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
        SettingsStore.save(
            ctx,
            AppSettings(
                callsign = "K4MBD",
                grid = "EM86",
                defaultBand = "40m",
                defaultMode = "JS8",
                firstRunDone = true,
                compactHistory = true,
                groupByCallsign = true,
                js8HideHeartbeats = true,
                js8HideAutoReplies = true,
                js8HideFragments = true,
            ),
        )
    }
}
