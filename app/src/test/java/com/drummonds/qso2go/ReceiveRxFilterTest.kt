// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    init { seedProposalShots("20m", "FT8") }
    @get:Rule override val rule = createAndroidComposeRule<MainActivity>()

    private val chip get() = rule.onNodeWithText("Near offset")
    private val waterfall get() = rule.onNodeWithContentDescription("Waterfall 0 to 3000 hertz", substring = true)
    private fun state(label: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label)

    private fun tap(fraction: Float) {
        waterfall.performTouchInput { click(Offset(width * fraction, height * 0.3f)) }
        rule.waitForIdle()
    }

    private fun assertOff() {
        chip.assertIsNotSelected().assert(state("Off"))
        waterfall.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        rule.onNodeWithText("RX 1500 Hz").assertDoesNotExist()
        rule.onNodeWithContentDescription("RX ", substring = true).assertDoesNotExist()
    }

    private fun checkFilter(layout: String) {
        fun decode(call: String, hz: Int) = HeardDecode("12:30:15", "CQ $call FN42", call, "FN42",
            null, "20m", "FT8", "14.074", utcDate = "20261214", snrDb = -9, audioHz = hz)
        val rows = listOf(decode("W1ABC", 2150), decode("K1DEF", 2350), decode("N1XYZ", 750))
        setState("heard", rows)
        tab("Receive")
        chip.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .assertContentDescriptionEquals("Show only decodes within ±100 Hz of the tapped offset")
        assertOff()
        rows.forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }

        tap(0.75f)
        assertOff()
        assertEquals(2250, SettingsStore.load(rule.activity).rxOffsetHz)
        rows.forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }
        shot("rx-filter-off-$layout")

        chip.performClick()
        chip.assertIsSelected().assert(state("On"))
        waterfall.assert(state("RX 2250 Hz"))
        assertTrue(SettingsStore.load(rule.activity).rxFilterOn)
        rows.take(2).forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }
        rule.onNodeWithText(rows.last().text).assertDoesNotExist()
        shot("rx-filter-on-$layout")

        tap(0.25f)
        chip.assertIsSelected()
        waterfall.assert(state("RX 750 Hz"))
        rule.onNodeWithText(rows.last().text).assertIsDisplayed()
        rows.take(2).forEach { rule.onNodeWithText(it.text).assertDoesNotExist() }

        chip.performClick()
        assertOff()
        rows.forEach { rule.onNodeWithText(it.text).assertIsDisplayed() }
        val saved = SettingsStore.load(rule.activity)
        assertFalse(saved.rxFilterOn)
        assertEquals(750, saved.rxOffsetHz)
    }

    @Test fun portrait() = checkFilter("portrait")

    @Test
    @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun landscape() = checkFilter("land")

    @Test fun widebandDefaultsOffAndTextModesKeepTheirCarrier() {
        tab("Receive")
        for (mode in listOf("FT8", "FT4", "JS8")) {
            setState("mode", mode)
            assertOff()
        }
        fun checkCarriers() {
            for ((mode, hz) in listOf("CW" to 700, "PSK31" to 1000)) {
                setState("mode", mode)
                chip.assertDoesNotExist()
                waterfall.assert(state("Carrier $hz Hz"))
            }
        }
        checkCarriers()
        setState("mode", "FT8")
        chip.performClick()
        waterfall.assert(state("RX 1500 Hz"))
        checkCarriers()
    }
}
