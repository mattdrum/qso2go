// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.sstv.*
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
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
class SstvPaneScreenshotTest {
    init { System.setProperty("roborazzi.test.record", "true") }
    @get:Rule val rule = createComposeRule()

    private fun decode(format: Format, fraction: Double = 1.0): SstvLiveImage {
        val image = SstvImageBuilder()
        val decoder = SstvDecoder(12000, image)
        val audio = SstvEncoder(format).encode()
        decoder.feed(audio, (audio.size * fraction).toInt())
        if (fraction == 1.0) decoder.flush()
        val mode = checkNotNull(image.mode)
        return SstvLiveImage(mode.name, mode.visCode, image.viaVis, mode.width, mode.height,
            1700000000000L + format.ordinal * 1000L, image.linesReceived, image.pixels)
    }

    private fun show(
        live: SstvLiveImage? = null, entries: List<SstvEntry> = emptyList(),
        onSendImage: ((SstvEntry) -> Unit)? = null,
    ) {
        rule.setContent {
            Qso2goTheme(false) {
                Surface {
                    // Keep native bitmap decoding on the test thread under Robolectric.
                    SstvPane(live, entries, {}, {}, {}, onSendImage = onSendImage) { item, small ->
                        checkNotNull(item.decode(small))
                    }
                }
            }
        }
        rule.onNodeWithTag("sstv-pane").assertExists()
        rule.onNodeWithTag("sstv-gallery").assertExists()
    }

    @Test fun live() {
        val frame = decode(Format.R36, 0.45)
        assertTrue(frame.percent in 40..46)
        show(frame)
        rule.onNodeWithTag("sstv-live-image").assertIsDisplayed()
        rule.onNodeWithText("Robot 36").assertExists()
        rule.onNodeWithText("VIS 8").assertExists()
        rule.onNodeWithText("${frame.percent}%").assertExists()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/sstv-live.png")
    }

    @Test fun viewerWithSendAction() {
        val gallery = SstvGallery(ApplicationProvider.getApplicationContext<Context>())
        val entry = checkNotNull(gallery.save(SstvFinishedImage(
            "Robot 36", 8, true, 2, 2, 1700000000000L, 2, true, IntArray(4)
        )))
        var selected: SstvEntry? = null
        show(entries = listOf(entry), onSendImage = { selected = it })
        rule.onNodeWithText("Robot 36").performClick()
        rule.onNodeWithText("Send image").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(entry, selected) }
    }

    @Test fun idle() {
        show()
        rule.onNodeWithText("Waiting for an SSTV signal").assertExists()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/sstv-idle.png")
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun galleryAndViewer() {
        val gallery = SstvGallery(ApplicationProvider.getApplicationContext<Context>())
        val frames = listOf(decode(Format.R36), decode(Format.M2, 0.6), decode(Format.PD50))
        for (frame in frames) with(frame) {
            checkNotNull(gallery.save(SstvFinishedImage(modeName, visCode, viaVis, width, height,
                startedAtMs, linesReceived, linesReceived == height, pixels)))
        }
        show(frames.last(), gallery.list())
        val images = hasContentDescription("·", substring = true)
        rule.onAllNodes(images, useUnmergedTree = true).assertCountEquals(3)
        rule.onNodeWithText("Martin 2 · partial").assertExists()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/sstv-gallery.png")
        rule.onNodeWithText("Robot 36").performClick()
        rule.onNodeWithTag("sstv-viewer").assertIsDisplayed()
        rule.onNodeWithText("Send image").assertDoesNotExist()
        rule.onNode(images and hasAnyAncestor(hasTestTag("sstv-viewer")), useUnmergedTree = true)
            .assertIsDisplayed()
        rule.waitForIdle()
        captureScreenRoboImage("build/outputs/ui-shots/sstv-viewer.png")
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithTag("sstv-viewer").assertDoesNotExist()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SstvReceiveScreenshotTest {
    init {
        System.setProperty("roborazzi.test.record", "true")
        SettingsStore.save(ApplicationProvider.getApplicationContext<android.content.Context>(),
            AppSettings(callsign = "K4MBD", grid = "EM86", firstRunDone = true))
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun receiveScreen() = receive("receive")

    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test fun landscape() = receive("landscape")

    private fun receive(name: String) {
        for ((key, value) in listOf("mode" to "SSTV", "dial" to "14.230")) {
            val field = MainActivity::class.java.getDeclaredField(key + "\$delegate").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            rule.runOnUiThread { (field.get(rule.activity) as MutableState<String>).value = value }
        }
        rule.openTab("Receive")
        rule.onNodeWithTag("waterfall-panel").assertIsDisplayed()
        rule.onNodeWithTag("sstv-pane").assertIsDisplayed()
        rule.onNodeWithText(rule.activity.getString(R.string.decode_search)).assertDoesNotExist()
        rule.onRoot().captureRoboImage("build/outputs/ui-shots/sstv-$name.png")
    }
}
