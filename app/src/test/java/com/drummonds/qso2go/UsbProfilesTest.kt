// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsbProfilesTest {
    @Test fun permissionMigrationTwinsAndDetach() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = requireNotNull(context.getSystemService(UsbManager::class.java))
        val usb = shadowOf(manager)
        fun device(path: String): UsbDevice = Shadow.newInstanceOf(UsbDevice::class.java).also {
            ReflectionHelpers.setField(it, "mName", path)
            ReflectionHelpers.setField(it, "mVendorId", 0x0bda)
            ReflectionHelpers.setField(it, "mProductId", 0x2838)
            usb.addOrUpdateUsbDevice(it, false)
        }
        val a = device("/a")
        val b = device("/b")
        val controller = UsbSdrController(context)
        val profiles = controller.profiles
        controller.refresh()
        assertEquals(listOf("rtl:/a", "rtl:/b"), controller.listDevices().map { it.key })
        assertEquals(UsbStartState.NeedsPermission, controller.startState())
        val legacy = AppSettings(usbPpm = 17, usbBiasTee = true)
        val raw = """{"kind":"rtl","serial":"001","model":"RTL2832U","capabilities":["ppm","biasTee"]}"""
        fun open(d: UsbDevice): UsbDeviceSettings {
            usb.addOrUpdateUsbDevice(d, true)
            return requireNotNull(profiles.connected(manager, d.deviceName, UsbSdrInfo.parse(raw), raw, legacy))
        }
        val first = open(b)
        assertEquals(17, first.ppm)
        assertTrue(first.biasTee)
        assertEquals("rtl:001", profiles.selected?.key)
        profiles.update(first.copy(ppm = -3))
        val second = open(a)
        assertEquals(0, second.ppm)
        assertFalse(second.biasTee)
        assertEquals("rtl:/a", profiles.selected?.key)
        assertEquals(a, UsbSdrController(context).findDevice())
        usb.removeUsbDevice(a)
        controller.refresh("/a")
        assertNull(profiles.selected)
        assertEquals(b, controller.findDevice())
        assertEquals(-3, open(b).ppm)
        assertEquals("rtl:/b", profiles.selected?.key)
    }
}
