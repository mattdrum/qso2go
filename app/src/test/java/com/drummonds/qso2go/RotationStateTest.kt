// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.res.Configuration
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h900dp-port-xxhdpi")
class RotationStateTest : ShotBase() {
    init { seedProposalShots("20m", "FT8") }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    @Test fun receiveSessionSurvivesBothRotations() {
        rule.mainClock.autoAdvance = false
        val activity = rule.activity
        val controller = ReflectionHelpers.getField<ActivityController<MainActivity>>(shadowOf(activity), "controller")
        val kiwi = KiwiClient({ _, _ -> }, {}, {})
        val expected = mapOf(
            "activeTab" to "Receive", "band" to "40m", "mode" to "JS8", "dial" to "7.078",
            "receiveQuery" to "KN4CRD", "inputSource" to SourcePolicy.ONLINE_SDR,
            "state" to EarState.Listening,
        )
        expected.forEach { (key, value) -> setState(key, value) }
        rule.runOnIdle { ReflectionHelpers.setField(activity, "kiwi", kiwi) }
        rule.onNodeWithText("To me").performClick()
        rule.onNodeWithContentDescription("Search decodes").performClick()
        rule.mainClock.advanceTimeBy(500)
        for (qualifier in listOf("+land", "+port")) {
            rule.runOnIdle {
                val previous = Configuration(activity.resources.configuration)
                RuntimeEnvironment.setQualifiers(qualifier)
                val resources = activity.application.resources
                val next = Configuration(resources.configuration)
                controller.configurationChange(next, resources.displayMetrics, previous.diff(next))
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            rule.runOnIdle {
                val next = activity.application.resources.configuration
                // Deliver the ViewRoot configuration notification to Compose under Robolectric.
                val decor = activity.window.decorView
                decor.dispatchConfigurationChanged(Configuration(next))
            }
            rule.mainClock.advanceTimeBy(500)
            rule.runOnIdle {
                assertSame(activity, rule.activity)
                assertSame(activity, controller.get())
                assertSame(kiwi, ReflectionHelpers.getField<KiwiClient>(activity, "kiwi"))
                for ((key, value) in expected) {
                    val state = ReflectionHelpers.getField<MutableState<*>>(activity, key + "\$delegate")
                    assertEquals(key, value, state.value)
                }
            }
            val waterfall = rule.onNodeWithTag("waterfall-panel").getUnclippedBoundsInRoot()
            val list = rule.onNodeWithTag("decode-list").getUnclippedBoundsInRoot()
            assertEquals(qualifier, qualifier.endsWith("land"), list.left > waterfall.right)
            rule.onNodeWithText("To me").assertIsSelected()
            rule.onNode(hasSetTextAction()).assertTextContains("KN4CRD")
        }
    }
}
