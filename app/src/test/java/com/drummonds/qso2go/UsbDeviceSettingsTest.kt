// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.*
import org.junit.Test

internal fun usbExample(model: String): UsbSdrInfo {
    val rtl = model.startsWith("RTL")
    val dx = model.endsWith("dx")
    return UsbSdrInfo(
        if (rtl) "rtl" else "sdrplay", model, serial = "00001234",
        gains = if (rtl) listOf(0, 9, 14, 27, 37, 77, 87, 125, 144, 157, 166, 197, 207, 229, 254, 280, 297, 328, 338, 364, 372, 386, 402, 421, 434, 439, 445, 480, 496)
            else (0..1270 step 10).toList(),
        sampleRates = listOf(1536000, 3072000),
        antennas = if (dx) listOf("A", "B", "C") else emptyList(),
        capabilities = buildSet {
            addAll(listOf("tunerGain", "ppm", "biasTee", "sampleRate", "dcRemoval", "iqBalance"))
            if (rtl) addAll(listOf("digitalAgc", "upconverter"))
            else addAll(listOf("lnaState", "ifGain", "ifBandwidth", "ifMode", "notchBroadcast", "notchDab"))
            if (model.contains("V3")) add("directSampling")
            if (dx) add("antenna")
        },
    )
}

class UsbDeviceSettingsTest {
    @Test fun parsesUsbStringsAndGains() {
        val info = UsbSdrInfo.parse("""{ "kind":"rtl", "serial":"a\u0022b\\c", "manufacturer":"x, y",
            "model":"RTL2832U · E4000", "tuner":"E4000", "gains":[-10, 15, 40],
            "sampleRates":[1536000,3072000], "antennas":[], "capabilities":["tunerGain","offsetTuning","future"] }""")
        assertEquals("a\"b\\c", info.serial)
        assertEquals("x, y", info.manufacturer)
        assertEquals(listOf(-10, 15, 40), info.gains)
        assertEquals(setOf(Control.tunerGain, Control.offsetTuning), visibleControls(info))
        assertTrue(runCatching { UsbSdrInfo.parse("""{"model":"bad""") }.isFailure)
    }

    @Test fun allSettingsRoundTrip() {
        val settings = UsbDeviceSettings(-10, true, -7, true, 2, true, -23.75, 3072000, 1, 42,
            600000, 450000, 2, true, true, true, false, false)
        assertEquals(settings, UsbDeviceSettings.decode(settings.encode()))
        assertEquals(UsbDeviceSettings(), UsbDeviceSettings.decode("broken"))
        assertEquals(UsbDeviceSettings(ppm = -3), UsbDeviceSettings.decode("""{"ppm":-3}"""))
    }

    @Test fun uniqueSerialOtherwisePath() {
        assertEquals("rtl:A", usbDeviceKey("rtl", "A", "/1", listOf("A", "B")))
        assertEquals("rtl:/2", usbDeviceKey("rtl", "A", "/2", listOf("A", "A")))
        assertEquals("sdrplay:/3", usbDeviceKey("sdrplay", " ", "/3", emptyList()))
    }

    @Test fun migrateAndRestrictToTuner() {
        val old = AppSettings(usbGainTenthsDb = 257, usbPpm = -8, usbBiasTee = true,
            usbAntenna = 3, usbDirectSampling = 2, usbUpconverterMHz = 125.0)
        val migrated = old.migrateUsb()
        assertEquals(UsbDeviceSettings(gainTenthsDb = 257, ppm = -8, biasTee = true, antenna = 3,
            directSampling = 2, upconverterMHz = 125.0), migrated)
        val rtl = migrated.forDevice(usbExample("RTL V3"))
        assertEquals(254, rtl.gainTenthsDb)
        assertEquals(0, rtl.antenna)
        assertEquals(2, rtl.directSampling)
        assertEquals(0, migrated.forDevice(usbExample("RTL V4")).directSampling)
        assertEquals(0.0, migrated.forDevice(usbExample("RSPdx")).upconverterMHz, 0.0)
    }
}
