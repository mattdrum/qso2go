// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
class ReceiveRxFilterTest : ShotBase() {
    init {
        seedProposalShots("20m", "FT8")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsStore.save(context, SettingsStore.load(context).copy(rxFilterOn = true))
    }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    private val chip get() = rule.onNodeWithText("Near offset")
    private val waterfall get() = rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true)
    private fun state(label: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label)

    private fun tap(fraction: Float) {
        waterfall.performTouchInput { click(Offset(width * fraction, height * 0.3f)) }
        rule.waitForIdle()
    }

    private fun assertOff() {
        chip.assertDoesNotExist()
        waterfall.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        rule.onNodeWithText("RX 1500 Hz").assertDoesNotExist()
        rule.onNodeWithContentDescription("RX ", substring = true).assertDoesNotExist()
    }

    private fun checkFilter(layout: String) {
        fun decode(call: String, hz: Int) = HeardDecode("12:30:15", "CQ $call FN42", call, "FN42",
            null, "20m", "FT8", "14.074", utcDate = "20261214", snrDb = -9, audioHz = hz)
        val rows = listOf(decode("W1ABC", 2150), decode("K1DEF", 2350), decode("N1XYZ", 750))
        MainActivity.sessionHeard = rows
        tab("Receive")
        assertTrue(SettingsStore.load(rule.activity).rxFilterOn)
        assertOff()
        rows.forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }

        tap(0.75f)
        assertOff()
        assertEquals(2250, SettingsStore.load(rule.activity).rxOffsetHz)
        rows.forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }
        shot("receive-unfiltered-$layout")
    }

    @Test fun portrait() = checkFilter("portrait")

    @Test
    @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun landscape() = checkFilter("land")

    @Test fun savedFilterIsIgnoredAcrossModesAndTextCarriersRemainTunable() {
        tab("Receive")
        for (mode in listOf("FT8", "FT4", "JS8")) {
            setState("mode", mode)
            assertOff()
        }
        // CW runs the skimmer by default, which hides the single-carrier label (the skimmer panel names the channels).
        setState("mode", "CW")
        chip.assertDoesNotExist()
        waterfall.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        for ((mode, hz) in listOf("PSK31" to 1000)) {
            setState("mode", mode)
            chip.assertDoesNotExist()
            waterfall.assert(state("Carrier $hz Hz"))
            tap(0.5f)
            waterfall.assert(state("Carrier 1500 Hz"))
        }
    }
}
