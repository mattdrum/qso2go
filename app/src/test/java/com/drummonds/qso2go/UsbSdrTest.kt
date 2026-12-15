// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbSdrTest {
    @Test fun startRequiresAttachmentButCanRequestPermission() {
        assertEquals(UsbStartState.Missing, usbSdrStartHint(false, false))
        assertEquals(UsbStartState.Missing, usbSdrStartHint(false, true))
        assertEquals(UsbStartState.NeedsPermission, usbSdrStartHint(true, false))
        assertEquals(UsbStartState.Ready, usbSdrStartHint(true, true))
    }

    @Test fun recognizesOnlySupportedDevices() {
        assertEquals(UsbSdrNative.KIND_RTLSDR, usbSdrKindFor(0x0bda, 0x2838))
        for (pid in listOf(0x2500, 0x3000, 0x3010, 0x3020, 0x3030, 0x3040, 0x3050, 0x3060)) {
            assertEquals(UsbSdrNative.KIND_SDRPLAY, usbSdrKindFor(0x1df7, pid))
        }
        assertNull(usbSdrKindFor(0x1df7, 0x3001))
        assertNull(usbSdrKindFor(0x1df7, 0x3070))
        assertNull(usbSdrKindFor(0x1234, 0x5678))
    }

    @Test fun tunesBelowConvertedDial() {
        assertEquals(UsbSdrTuning(132_074_000L - 200_000L, 200_000.0), usbSdrTuning(7_074_000, HAM_IT_UP_OFFSET_MHZ))
        assertEquals(UsbSdrTuning(13_874_000, 200_000.0), usbSdrTuning(14_074_000, 0.0))
        assertEquals(13_874_001L, usbSdrTuning(14_074_000, 0.0000006).hardwareCenterHz)
    }

    @Test fun parsesSignedOffsetsAndBounds() {
        for (text in listOf("", " ", "0")) assertEquals(0.0, parseUpconverterMHz(text))
        for (text in listOf("125", "125.0")) assertEquals(125.0, parseUpconverterMHz(text))
        assertEquals(-120.0, parseUpconverterMHz("-120"))
        assertEquals(10000.0, parseUpconverterMHz("10000"))
        assertEquals(-10000.0, parseUpconverterMHz("-10000"))
        for (text in listOf("abc", "NaN", "Infinity", "10000.1", "-10001")) {
            assertNull(text, parseUpconverterMHz(text))
        }
    }

    @Test fun everyManifestDeviceIsSupported() {
        val filter = listOf("src/main/res/xml/device_filter.xml", "app/src/main/res/xml/device_filter.xml")
            .map { File(it) }.first { it.isFile }
        val devices = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(filter).getElementsByTagName("usb-device")
        assertTrue(devices.length > 0)
        for (i in 0 until devices.length) {
            val attributes = devices.item(i).attributes
            val vendor = attributes.getNamedItem("vendor-id").nodeValue.toInt()
            val product = attributes.getNamedItem("product-id").nodeValue.toInt()
            assertNotNull("Unsupported USB device $vendor:$product", usbSdrKindFor(vendor, product))
        }
    }
}
