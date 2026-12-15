// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiveSetupTest {
    private val receiver = KiwiListing("rx", 8073, "Test", "", "", null, null, 0, 4, open = true)
    private val setup = ReceiveSetupInput(
        source = SourcePolicy.ONLINE_SDR,
        online = true,
        dial = "14.074",
        band = "20m",
        mode = "FT8",
        selectedHost = receiver.host,
        listings = listOf(receiver),
    )

    @Test fun reportsFirstProblemInSetupOrder() {
        val invalid = setup.copy(online = false, dial = "bad", band = "", selectedHost = "missing")
        for (source in listOf("", SourcePolicy.USB, "unknown")) {
            assertEquals(SetupProblem.NoSource, ReceiveSetup.problem(invalid.copy(source = source)))
        }
        assertEquals(SetupProblem.NoInternet, ReceiveSetup.problem(invalid))
        assertEquals(SetupProblem.BadDial, ReceiveSetup.problem(invalid.copy(online = true)))
        assertEquals(SetupProblem.BadBandMode, ReceiveSetup.problem(invalid.copy(online = true, dial = "14074")))
        assertEquals(SetupProblem.BadBandMode, ReceiveSetup.problem(setup.copy(band = "unknown")))
        assertEquals(SetupProblem.BadBandMode, ReceiveSetup.problem(setup.copy(mode = "unknown")))
    }

    @Test fun checksSelectedReceiverOnlyAfterListingsLoad() {
        val closed = setup.copy(listings = listOf(receiver.copy(open = false)))
        assertEquals(SetupProblem.ReceiverUnavailable, ReceiveSetup.problem(closed))
        assertEquals(SetupProblem.ReceiverUnavailable, ReceiveSetup.problem(setup.copy(selectedHost = "missing")))
        assertEquals(null, ReceiveSetup.problem(setup))
        assertEquals(null, ReceiveSetup.problem(setup.copy(listings = emptyList())))
        assertEquals(null, ReceiveSetup.problem(closed.copy(selectedHost = "")))
    }

    @Test fun usbNeedsDeviceButCanRequestPermissionOffline() {
        val usb = setup.copy(source = SourcePolicy.USB_SDR, online = false, selectedHost = "missing")
        assertEquals(SetupProblem.UsbMissing, ReceiveSetup.problem(usb))
        for (state in listOf(UsbStartState.NeedsPermission, UsbStartState.Ready)) {
            val attached = usb.copy(usbStart = state)
            assertEquals(null, ReceiveSetup.problem(attached))
            assertEquals(SetupProblem.BadDial, ReceiveSetup.problem(attached.copy(dial = "")))
        }
    }

    @Test fun micDoesNotRequireInternetOrReceiver() {
        val mic = setup.copy(source = SourcePolicy.MIC, online = false, selectedHost = "missing")
        assertEquals(null, ReceiveSetup.problem(mic))
        assertEquals(SetupProblem.BadDial, ReceiveSetup.problem(mic.copy(dial = "")))
    }
}
