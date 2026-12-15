// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h412dp-land-xxhdpi")
class LandscapeShotsTest : ShotBase() {
    init { seedProposalShots("20m", "FT8") }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    @Before fun prepare() {
        rule.mainClock.autoAdvance = false
        setState("online", true)
    }

    private fun targets() {
        val nodes = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val minimum = with(rule.density) { 48.dp.roundToPx() }
        assertTrue(nodes.isNotEmpty())
        for (node in nodes) {
            // Check layout size before clipping at the scroll viewport edge.
            assertTrue("Small target ${node.size} ${node.config}",
                node.size.height >= minimum && node.size.width >= minimum)
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun dialog(name: String, tag: String) {
        ShadowLooper.idleMainLooper()
        rule.mainClock.advanceTimeBy(600)
        ShadowLooper.idleMainLooper()
        captureScreenRoboImage("build/outputs/ui-shots/$name.png")
        val bounds = rule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(bounds.height <= 412.dp && bounds.width <= 560.dp)
        targets()
    }

    @Test fun receive() {
        setState("inputSource", SourcePolicy.ONLINE_SDR)
        setState("state", EarState.Listening)
        setState("sourceLabel", "SDR Missoula, MT")
        setState("status", "20m · FT8 · 5 decodes")
        setState("settings", SettingsStore.load(rule.activity).copy(waterfallCompact = true))
        tab("Receive")
        shot("land-01-receive")
        rule.onNodeWithTag("source-health-banner").assertIsDisplayed()
        val waterfall = rule.onNodeWithTag("waterfall-panel").getUnclippedBoundsInRoot()
        assertTrue(waterfall.height > 150.dp)
        assertTrue(waterfall.width.value / 900f in 0.37f..0.53f)
        assertTrue(rule.onNodeWithTag("decode-list").getUnclippedBoundsInRoot().left > waterfall.right)
        targets()
        rule.onNodeWithContentDescription("show UTC", substring = true).performClick()
        rule.mainClock.advanceTimeBy(200)
        rule.onNodeWithText("Rx time = when audio arrived (UTC)").assertIsDisplayed()
        rule.onNodeWithContentDescription("show local time", substring = true).performClick()
    }

    @Test fun station() {
        shot("land-02-station-setup")
        val source = rule.onNodeWithContentDescription("Choose input source").getUnclippedBoundsInRoot()
        assertTrue(rule.onNodeWithText("Start receive").getUnclippedBoundsInRoot().left > source.right)
        targets()
    }

    @Test fun settings() {
        tab("Settings")
        shot("land-03-settings")
        val station = rule.onNodeWithText("Station").assertIsDisplayed().getUnclippedBoundsInRoot()
        val js8 = rule.onNodeWithText("JS8").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(js8.left > station.right)
        targets()
    }

    @Test fun modes() {
        setState("tuneSection", "Mode")
        setState("showTunePicker", true)
        dialog("land-04-mode-sheet", "picker-sheet")
        rule.onNodeWithTag("scroll-more-hint").assertIsDisplayed()
    }

    @Test fun receivers() {
        setState("inputSource", SourcePolicy.ONLINE_SDR)
        setState("receiversLoading", false)
        setState("listings", listOf(
            KiwiListing("tn.example", 8073, "Smoky Mountains", "USA", "Knoxville", 35.96, -83.92, 1, 4, true),
            KiwiListing("mt.example", 8073, "Big Sky", "USA", "Missoula", 46.87, -114.0, 2, 8, true),
            KiwiListing("uk.example", 8073, "South Coast", "UK", "Brighton", 50.82, -0.14, 3, 4, true),
        ))
        setState("showReceivers", true)
        dialog("land-05-receiver-picker", "receiver-picker")
        rule.onNodeWithText("Map").performClick()
        dialog("land-05b-receiver-map", "receiver-picker")
        rule.onNodeWithContentDescription("Zoom in").assertIsDisplayed()
    }

    @Test fun map() {
        val now = System.currentTimeMillis()
        setState("heard", listOf("FN42", "PM95", "EM48").mapIndexed { index, grid ->
            val call = listOf("K1ABC", "JA1XYZ", "W9XYZ")[index]
            HeardDecode(utcAt(now), "CQ $call $grid", call, grid, null, "20m", "FT8", "14.074",
                utcDate = utcDateAt(now))
        })
        tab("Map")
        shot("land-06-map")
        targets()
    }

    @Test fun history() {
        tab("History")
        shot("land-07-history")
        targets()
    }

    @Test fun logAndConfirmation() {
        tab("Log")
        shot("land-08-log")
        targets()
        setState("selectedHeard", HeardDecode("12:30:15", "CQ K1ABC FN42", "K1ABC", "FN42",
            null, "20m", "FT8", "14.074", utcDate = "20261214"))
        setState("confirmLog", true)
        dialog("land-09-confirm", "confirm-log")
    }

    @Test fun sourceAndBand() {
        setState("showSourcePicker", true)
        dialog("land-10-source", "source-picker")
        setState("showSourcePicker", false)
        setState("showTunePicker", true)
        dialog("land-11-band", "picker-sheet")
        rule.onNodeWithTag("scroll-hint-list").performScrollToIndex(bands().lastIndex)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("scroll-more-hint").assertDoesNotExist()
    }

    @Test fun firstRun() {
        setState("settings", AppSettings())
        shot("land-12-first-run")
        targets()
    }
}
