// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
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
class ReceiveTxSlotTest : ShotBase() {
    init {
        seedProposalShots("20m", "FT8")
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, SettingsStore.load(context).copy(showTxPreview = true))
    }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    @Test fun portrait() = checkSlot(wide = false)

    @Test
    @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun landscape() = checkSlot(wide = true)

    private fun checkSlot(wide: Boolean) {
        tab("Receive")
        val slot = rule.onNodeWithTag("tx-bar-slot")
        slot.assertExists().assertHeightIsEqualTo(0.dp)
        val waterfall = rule.onNodeWithTag("waterfall-panel")
        val original = waterfall.getUnclippedBoundsInRoot()
        val list = rule.onNodeWithTag("decode-list")
        val originalList = list.getUnclippedBoundsInRoot()

        rule.runOnUiThread {
            rule.activity.setContent {
                CompositionLocalProvider(LocalReceiveTxBar provides { Text("TX bar placeholder") }) {
                    rule.activity.Screen()
                }
            }
        }
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        shot(if (wide) "tx-slot-land" else "tx-slot-portrait")
        rule.onNodeWithText("TX bar placeholder").assertIsDisplayed()
        val bar = slot.assertIsDisplayed().getUnclippedBoundsInRoot()
        val decodes = list.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(bar.top >= decodes.bottom)
        assertEquals(originalList.bottom, bar.bottom)
        assertEquals(decodes.left, bar.left)
        assertEquals(decodes.right, bar.right)
        assertEquals(original, waterfall.getUnclippedBoundsInRoot())
        if (wide) {
            assertTrue(bar.left > original.right && bar.right > 450.dp)
            assertTrue(original.height >= 150.dp)
        } else {
            assertEquals(160.dp, original.height)
        }
    }

    @Test fun waterfallDrawsStandaloneTxMarker() {
        val bitmap = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread {
            rule.activity.setContent {
                WaterfallView(
                    bitmap, 0, emptyList(), night = false, listening = false,
                    onSetOffset = {}, modifier = Modifier.size(320.dp, 160.dp).testTag("waterfall"),
                    txMarkerHz = 1200,
                )
            }
        }
        rule.onNodeWithTag("waterfall").assertIsDisplayed()
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            view.draw(android.graphics.Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)))
        }
    }
}
