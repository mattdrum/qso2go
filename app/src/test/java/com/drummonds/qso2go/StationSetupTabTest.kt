// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class StationSetupTabTest {
    @get:Rule val rule = createComposeRule()

    private val model = StationSetupModel(
        sourceKey = SourcePolicy.MIC,
        onlineAvailable = true,
        receiverLabel = "Automatic (nearest)",
        band = "40m",
        family = requireNotNull(ModeFamilies.familyOf("FT8")),
        mode = "FT8",
        js8Choice = "All speeds",
        dial = "7.074",
        dialBanner = "40m · FT8",
        problem = null,
        needsUsbPermission = false,
        listening = false,
        status = "",
    )
    private val events = mutableListOf<String>()
    private val actions = StationSetupActions(
        onSource = { events.add("source") },
        onReceiver = { events.add("receiver") },
        onBand = { events.add("band") },
        onFamily = { events.add("family") },
        onMode = { events.add("mode") },
        onDialApply = { events.add(it) },
        onDials = { events.add("dials") },
        onStart = { events.add("start") },
    )

    private fun render(state: StationSetupModel = model) {
        rule.setContent {
            Qso2goTheme(false) {
                Surface { StationSetupTab(state, actions) }
            }
        }
    }

    @Test fun defaultLabelsAndControls() {
        render()
        for (label in listOf(
            "Station setup", "Input / source", "Source", "Phone mic", "Receiver", "—",
            "Online SDR needs internet · USB SDR: plug in via OTG",
            "Band & mode", "Band", "40m", "Family", "WSJT-X", "Mode", "FT8",
            "Dial MHz · manual entry", "Dials", model.dialBanner, "Start receive",
        )) rule.onNodeWithText(label).assertExists()
        for (label in listOf("Stop", "Diagnostics", "My grid")) {
            rule.onNodeWithText(label).assertDoesNotExist()
        }
        rule.onNodeWithContentDescription("Choose Online SDR receiver").assertIsNotEnabled()
        for (description in listOf(
            "Choose input source", "Choose band, currently 40m", "Choose mode family", "Choose mode",
        )) rule.onNodeWithContentDescription(description).assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("source", "band", "family", "mode"), events) }
    }

    @Test fun onlineSourceEnablesReceiver() {
        render(model.copy(sourceKey = SourcePolicy.ONLINE_SDR))
        rule.onNodeWithText("Online SDR").assertExists()
        rule.onNodeWithText("Automatic (nearest)").assertExists()
        rule.onNodeWithContentDescription("Choose Online SDR receiver").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("receiver"), events) }
    }

    private fun checkProblem(problem: SetupProblem, hint: String) {
        render(model.copy(problem = problem, onlineAvailable = problem != SetupProblem.NoInternet))
        rule.onNodeWithText("Start receive").assertIsNotEnabled()
        rule.onNodeWithText(hint).assertExists()
        rule.onNodeWithText("Opens the Receive screen").assertDoesNotExist()
    }

    @Test fun missingSource() = checkProblem(SetupProblem.NoSource, "Pick an input source")

    @Test fun missingUsbDeviceDisablesStart() {
        render(model.copy(sourceKey = SourcePolicy.USB_SDR, problem = SetupProblem.UsbMissing))
        rule.onNodeWithText("USB SDR").assertExists()
        rule.onNodeWithText("Plug in a USB SDR (OTG)").assertExists()
        rule.onNodeWithText("Start receive").assertIsNotEnabled()
    }

    @Test fun usbPermissionCanBeRequestedOnStart() {
        render(model.copy(sourceKey = SourcePolicy.USB_SDR, needsUsbPermission = true))
        rule.onNodeWithText("Tap Start to allow USB access").assertExists()
        rule.onNodeWithText("Start receive").performScrollTo().assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("start"), events) }
    }

    @Test fun noInternet() {
        checkProblem(SetupProblem.NoInternet, "No internet: switch to the phone mic or reconnect")
        rule.onNodeWithText("No internet: Online SDR unavailable").assertExists()
    }

    @Test fun badDial() = checkProblem(SetupProblem.BadDial, "Enter a valid dial frequency in MHz")

    @Test fun badBandMode() = checkProblem(SetupProblem.BadBandMode, "Pick a band and mode")

    @Test fun unavailableReceiver() = checkProblem(
        SetupProblem.ReceiverUnavailable,
        "That receiver is full or offline: pick another or choose Automatic",
    )

    @Test fun readyToStart() {
        render()
        rule.onNodeWithText("Opens the Receive screen").assertExists()
        rule.onNodeWithText("Start receive").performScrollTo().assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("start"), events) }
    }

    @Test fun alreadyListening() {
        render(model.copy(listening = true, status = "Receiving"))
        rule.onNodeWithText("Start receive").assertIsNotEnabled()
        rule.onNodeWithText("Receiving").assertExists()
    }

    @Test fun dialsSharesTheManualEntryRow() {
        render()
        val field = rule.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithContentDescription("Choose dial frequency").fetchSemanticsNode().boundsInRoot
        assertTrue(button.top in field.top..field.bottom)
        assertTrue(button.left >= field.right)
    }

    @Test fun appliesDialOnceOnDoneAndOnFocusLoss() {
        render()
        val field = rule.onNode(hasSetTextAction())
        field.performClick().performTextReplacement("7.078")
        field.performImeAction()
        field.performClick().performTextReplacement("7.030")
        rule.onNodeWithText("Dials").performClick()
        rule.runOnIdle { assertEquals(listOf("7.078", "7.030", "dials"), events) }
    }

    @Test fun js8OffersSpeed() {
        render(model.copy(family = requireNotNull(ModeFamilies.familyOf("JS8")), mode = "JS8"))
        rule.onNodeWithText("Speed").assertExists()
        rule.onNodeWithText("All speeds").assertExists()
        rule.onNodeWithContentDescription("Choose JS8 speed").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(listOf("mode"), events) }
    }

    @Test fun singleModeIsDisabled() {
        render(model.copy(family = requireNotNull(ModeFamilies.familyOf("PSK31")), mode = "PSK31"))
        rule.onNodeWithText("PSK31").assertExists()
        rule.onNodeWithContentDescription("Choose mode").assertIsNotEnabled()
    }

    @Test fun clickTargetsAreAtLeast48DpTall() {
        render()
        val targets = rule.onAllNodes(hasClickAction())
        val count = targets.fetchSemanticsNodes().size
        assertTrue(count >= 7)
        for (index in 0 until count) targets[index].assertHeightIsAtLeast(48.dp)
    }
}
