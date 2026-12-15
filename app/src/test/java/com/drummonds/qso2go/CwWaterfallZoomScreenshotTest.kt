// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.abs
import kotlin.random.Random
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
class CwWaterfallZoomScreenshotTest {
    init { System.setProperty("roborazzi.test.record", "true") }

    @get:Rule val rule = createComposeRule()

    @Test fun rangeAndActions() {
        val full = WaterfallViewport.full(0.0, 3000.0)
        val view = mutableStateOf(full)
        val markers = listOf(700, 1500, 2300).map { WaterfallMarker(it, "$it", it == 1500) }
        val noise = Random(42)
        val pixels = IntArray(WATERFALL_BINS * 120) { i ->
            val hz = (i % WATERFALL_BINS + 0.5) * WATERFALL_HZ / WATERFALL_BINS
            if (markers.any { abs(it.hz - hz) < 4 }) Color.YELLOW
            else Color.rgb(0, noise.nextInt(40), noise.nextInt(35, 120))
        }
        val bitmap = Bitmap.createBitmap(pixels, WATERFALL_BINS, 120, Bitmap.Config.ARGB_8888)
        rule.setContent {
            WaterfallView(bitmap, 0, 1500, markers, night = false, listening = true,
                onSetOffset = {}, modifier = Modifier.fillMaxWidth().height(160.dp),
                textCarrier = TextCarrierOverlay(1500.0, 1500.0, 35.0, {}),
                viewport = view.value, onViewportChange = { view.value = it })
        }
        val strip = rule.onNodeWithContentDescription("Waterfall 0 to 3000", substring = true)
        fun capture(name: String, window: WaterfallViewport) {
            rule.runOnIdle { view.value = window }
            if (window.isZoomed) {
                rule.onNodeWithText(window.formatSpanLabel()).assertIsDisplayed()
                strip.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
                    "Carrier 1500 Hz, ${window.formatSpanLabel()}"))
            } else strip.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            strip.captureRoboImage("build/outputs/ui-shots/cw-zoom-$name.png")
        }
        fun action(label: String, expected: WaterfallViewport) {
            val actions = strip.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            rule.runOnIdle {
                assertTrue(actions.single { it.label == label }.action())
                assertEquals(expected, view.value)
            }
        }
        capture("full", full)
        action("Zoom in", full.zoomBy(2.0, 1500.0))
        action("Zoom out", full)
        val zoom = full.zoomBy(10.0, 1500.0)
        capture("in", zoom)
        // The 2300 Hz stripe is visible here and the manual carrier is off-screen.
        capture("panned", zoom.panBy(-800f, 300f))
        action("Reset zoom", full)
        strip.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
    }
}
