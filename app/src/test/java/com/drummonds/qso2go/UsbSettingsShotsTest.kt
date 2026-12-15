// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UsbSettingsShotsTest {
    init { System.setProperty("roborazzi.test.record", "true") }
    @get:Rule val rule = createComposeRule()

    private fun checkProfile(model: String, shot: String? = null) {
        val info = usbExample(model)
        rule.setContent {
            Qso2goTheme(false) {
                Surface {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        var settings by remember { mutableStateOf(UsbDeviceSettings(gainTenthsDb = 280).forDevice(info)) }
                        UsbSdrSettings(UsbProfile(model, info, settings), model) { settings = it }
                    }
                }
            }
        }
        fun visible(label: String, expected: Boolean) {
            val node = rule.onNodeWithText(label, substring = true)
            if (expected) node.assertExists() else node.assertDoesNotExist()
        }
        visible("Bias-T", true)
        visible("Antenna", model.endsWith("dx"))
        visible("Direct sampling", false)
        visible("FM / MW notch", false)
        if (shot != null) rule.onRoot().captureRoboImage("build/outputs/ui-shots/usb-$shot.png")
        rule.onNodeWithText("Advanced").performScrollTo().performClick()
        visible("Direct sampling", model.contains("V3"))
        visible("FM / MW notch", model.contains("RSP"))
        val minimum = with(rule.density) { 48.dp.roundToPx() }
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach {
            check(it.size.width >= minimum && it.size.height >= minimum)
        }
        if (shot != null) {
            rule.onNodeWithText("IQ balance").performScrollTo()
            rule.onRoot().captureRoboImage("build/outputs/ui-shots/usb-$shot-expanded.png")
        }
    }

    @Test fun v4() = checkProfile("RTL-SDR Blog V4 · R828D")
    @Test fun rsp1a() = checkProfile("SDRplay RSP1A")
    @Test fun rtl() = checkProfile("RTL-SDR Blog V3 · R820T", "rtl")
    @Test fun dx() = checkProfile("SDRplay RSPdx", "dx")
    @Test @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun rtlWide() = checkProfile("RTL-SDR Blog V3 · R820T", "rtl-wide")
    @Test @Config(qualifiers = "w900dp-h412dp-land-xxhdpi")
    fun dxWide() = checkProfile("SDRplay RSPdx", "dx-wide")
}
