// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Headless screenshots of the combined build: Main, History, Map, mode picker and CW/PSK31 receive. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CombinedShotsTest {
    init { System.setProperty("roborazzi.test.record", "true") }

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, AppSettings(callsign = "K4MBD", grid = "EM86", firstRunDone = true))
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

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
        captureScreenRoboImage("build/outputs/combined-shots/$name.png")
    }

    private fun pickMode(mode: String) {
        val method = MainActivity::class.java.getDeclaredMethod("pickMode", String::class.java)
        method.isAccessible = true
        rule.runOnUiThread { method.invoke(rule.activity, mode) }
        rule.mainClock.advanceTimeBy(400)
    }

    @Test fun combined() {
        rule.mainClock.autoAdvance = false
        screen("c01-main")
        // The picker dialog is its own window (not in the screen capture) and its animation clock never idles,
        // so assert the list it shows instead.
        check("CW" in modesOn("20m") && "PSK31" in modesOn("20m")) { "mode picker must offer CW and PSK31" }
        rule.openTab("History"); rule.mainClock.advanceTimeBy(400); screen("c03-history")
        rule.openTab("Map"); rule.mainClock.advanceTimeBy(400); screen("c04-map")
        pickMode("CW")
        rule.openTab("Receive"); rule.mainClock.advanceTimeBy(400); screen("c05-receive-cw")
        pickMode("PSK31")
        println("MODE_AFTER=" + MainActivity::class.java.getDeclaredField("mode\$delegate").also { it.isAccessible = true }.let { (it.get(rule.activity) as androidx.compose.runtime.MutableState<*>).value })
        rule.waitForIdle(); screen("c06-receive-psk31")
    }
}
