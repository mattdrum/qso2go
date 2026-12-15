// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UsbDetachTest {
    init {
        SettingsStore.save(ApplicationProvider.getApplicationContext<Context>(),
            AppSettings(callsign = "K4MBD", firstRunDone = true, defaultInput = SourcePolicy.USB_SDR))
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun streamEndedBeforeAndroidDetach() {
        rule.openTab("Receive")
        val message = "USB SDR unplugged: SDRplay RSPdx"
        val receiver = ReflectionHelpers.getField<BroadcastReceiver>(rule.activity, "usbDevices")
        fun detach(path: String) {
            val device = Shadow.newInstanceOf(UsbDevice::class.java)
            ReflectionHelpers.setField(device, "mName", path)
            val intent = Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).putExtra(UsbManager.EXTRA_DEVICE, device)
            rule.runOnIdle { receiver.onReceive(rule.activity, intent) }
        }
        // The native stream has ended and the handle has already been released.
        ReflectionHelpers.setField(rule.activity, "endedUsb", "/a" to "SDRplay RSPdx")
        detach("/b")
        rule.onNodeWithText(message).assertDoesNotExist()
        detach("/a")
        rule.onNodeWithText(message).assertIsDisplayed()
    }
}
