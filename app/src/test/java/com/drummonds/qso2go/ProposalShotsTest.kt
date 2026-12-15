// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun Context.seedShotDecodes(rows: List<HeardDecode>) {
    MainActivity.sessionHeard = rows
    getSharedPreferences("heard_history", Context.MODE_PRIVATE).edit()
        .putString("entries", encodeHeardHistory(rows)).commit()
}

internal fun seedProposalShots(band: String, mode: String, night: Boolean = false) {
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
        js8("01:12:30", "K4MBD: KN4CRD FB SOLID COPY HERE IN CHUCKEY TN", "K4MBD"),
        js8("01:13:00", "KN4CRD: K4MBD TNX 73", "KN4CRD"),
        js8("01:13:30", "KM4PVB: K?#", "KM4PVB"),
        js8("01:14:00", "WD5EED: @ALLCALL NET TONIGHT 0200Z ON 7.078", "WD5EED"),
    )
    ctx.seedShotDecodes(ft8 + js8)
    ctx.getSharedPreferences("adif_log", Context.MODE_PRIVATE).edit()
        .putString("records", "<CALL:5>K1ABC <QSO_DATE:8>20261214 <TIME_ON:6>123045 <BAND:3>20m <MODE:3>FT8 <FREQ:6>14.074 <GRIDSQUARE:4>FN42 <RST_SENT:3>-09 <RST_RCVD:3>-12 <APP_QSO2GO_MANUAL_UTC:1>Y <EOR>" +
            "<CALL:6>KN4CRD <QSO_DATE:8>20261214 <TIME_ON:6>011300 <BAND:3>40m <MODE:3>JS8 <FREQ:5>7.078 <COMMENT:16>Evening ragchew. <APP_QSO2GO_MANUAL_UTC:1>Y <EOR>").commit()
    SettingsStore.save(ctx, AppSettings(callsign = "K4MBD", grid = "EM86", defaultBand = band, defaultMode = mode, nightMode = night, firstRunDone = true))
}

abstract class ShotBase {
    init { System.setProperty("roborazzi.test.record", "true") }
    abstract val rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, MainActivity>
    fun shot(name: String) { rule.mainClock.advanceTimeBy(500); rule.onRoot().captureRoboImage("build/outputs/ui-shots/$name.png") }
    fun tab(name: String) { rule.openTab(name); rule.mainClock.advanceTimeBy(500) }
    fun setState(name: String, value: Any?) {
        val field = MainActivity::class.java.getDeclaredField(name + "\$delegate")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        rule.runOnUiThread { (field.get(rule.activity) as androidx.compose.runtime.MutableState<Any?>).value = value }
        rule.mainClock.advanceTimeBy(400)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ProposalShotsFt8Test : ShotBase() {
    private val seeded = run { seedProposalShots("20m", "FT8"); true }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()
    @Test fun ft8() {
        rule.mainClock.autoAdvance = false
        shot("p01-main")
        tab("Receive"); shot("p02-receive-columns")
        tab("History"); shot("p03-history-ft8-grouped")
        tab("Log"); shot("p05-log-formatted")
        tab("Settings"); shot("p06-settings")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ProposalShotsJs8Test : ShotBase() {
    private val seeded = run { seedProposalShots("40m", "JS8"); true }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()
    @Test fun js8() {
        rule.mainClock.autoAdvance = false
        tab("History"); shot("p04-history-js8-clean-grouped")
        val groups = rule.onAllNodesWithText("KN4CRD", substring = true)
        groups[0].performClick(); shot("p04b-history-js8-thread-expanded")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val all = SettingsStore.load(ctx).copy(compactHistory = false, groupByCallsign = false, js8HideHeartbeats = false, js8HideAutoReplies = false, js8HideFragments = false)
        setState("settings", all); shot("p04c-history-js8-detailed-unfiltered")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ProposalShotsNightTest : ShotBase() {
    private val seeded = run { seedProposalShots("20m", "FT8", night = true); true }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()
    @Test fun night() { rule.mainClock.autoAdvance = false; tab("Receive"); shot("p07-night-receive") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w891dp-h411dp-land-xxhdpi")
class ProposalShotsLandTest : ShotBase() {
    private val seeded = run { seedProposalShots("20m", "FT8"); true }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()
    @Test fun land() { rule.mainClock.autoAdvance = false; tab("Receive"); shot("p08-landscape-receive") }
}
