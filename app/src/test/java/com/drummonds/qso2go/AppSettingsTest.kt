// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppSettingsTest {
    @Test fun screenOnWhileReceivingDefaultsOnAndIgnoresLegacyPreference() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(AppSettings().keepScreenOnWhileReceiving)
        assertTrue(SettingsStore.load(context).keepScreenOnWhileReceiving)
        val prefs = context.getSharedPreferences("qso2go_settings", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("keepScreenOn", false).apply()
        assertTrue(SettingsStore.load(context).keepScreenOnWhileReceiving)
    }

    @Test fun screenOnWhileReceivingRoundTripsBothChoices() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (choice in listOf(false, true)) {
            SettingsStore.save(context, AppSettings(keepScreenOnWhileReceiving = choice))
            assertEquals(choice, SettingsStore.load(context).keepScreenOnWhileReceiving)
        }
    }

    @Test fun previewStaysUnsetUntilChosen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("qso2go_settings", Context.MODE_PRIVATE)
        SettingsStore.save(context, AppSettings(nightMode = true))
        assertFalse(prefs.contains("showTxPreview"))
        assertEquals(null, SettingsStore.load(context).showTxPreview)
        for (choice in listOf(false, true)) {
            SettingsStore.save(context, SettingsStore.load(context).copy(showTxPreview = choice))
            assertEquals(choice, SettingsStore.load(context).showTxPreview)
        }
    }

    @Test fun defaultsToMicAndPskAutoCenter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (settings in listOf(AppSettings(), SettingsStore.load(context))) {
            assertEquals("Mic", settings.defaultInput)
            assertTrue(settings.pskAutoCenter)
        }
    }

    @Test fun ignoresLegacyInputAndFallsBackForUnknownChoice() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("qso2go_settings", Context.MODE_PRIVATE)
        prefs.edit().remove("defaultInputChoice").putString("defaultInput", "Public SDR").apply()
        assertEquals("Mic", SettingsStore.load(context).defaultInput)
        prefs.edit().putString("defaultInputChoice", "unknown").apply()
        assertEquals("Mic", SettingsStore.load(context).defaultInput)
    }

    @Test fun explicitSdrChoiceAndDisabledPskAutoCenterRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SettingsStore.save(context, AppSettings(defaultInput = "Public SDR", pskAutoCenter = false))
        val saved = SettingsStore.load(context)
        assertEquals("Public SDR", saved.defaultInput)
        assertFalse(saved.pskAutoCenter)
    }

    @Test fun usbSdrSettingsRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(AppSettings(), SettingsStore.load(context))
        val settings = AppSettings(
            defaultInput = "USB SDR", usbGainTenthsDb = 257, usbPpm = -8,
            usbBiasTee = true, usbAntenna = 3, usbDirectSampling = 2, usbUpconverterMHz = 125.0,
        )
        SettingsStore.save(context, settings)
        assertEquals(settings, SettingsStore.load(context))
    }

    @Test fun useLocalTimeDefaultsToTrueAndPersistsFalse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = SettingsStore.load(context)
        assertTrue(AppSettings().useLocalTime)
        assertTrue(defaults.useLocalTime)

        SettingsStore.save(context, defaults.copy(useLocalTime = false))

        assertFalse(SettingsStore.load(context).useLocalTime)
    }

    @Test fun rxFilterDefaultsOffAndPersistsIndependentlyOfOffset() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = SettingsStore.load(context)
        assertFalse(AppSettings().rxFilterOn)
        assertFalse(defaults.rxFilterOn)

        SettingsStore.save(context, defaults.copy(rxFilterOn = true, rxOffsetHz = 2200))
        val enabled = SettingsStore.load(context)
        assertTrue(enabled.rxFilterOn)
        SettingsStore.save(context, enabled.copy(rxFilterOn = false))
        val disabled = SettingsStore.load(context)
        assertFalse(disabled.rxFilterOn)
        assertEquals(2200, disabled.rxOffsetHz)
    }

    @Test fun waterfallCompactDefaultsToFalseAndPersistsTrue() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = SettingsStore.load(context)
        assertFalse(defaults.waterfallCompact)

        SettingsStore.save(context, defaults.copy(waterfallCompact = true))

        assertTrue(SettingsStore.load(context).waterfallCompact)
    }

    @Test fun defaultsEnableAllJs8Speeds() {
        assertEquals(setOf("Slow", "Normal", "Fast", "Turbo", "Ultra"), AppSettings().js8Speeds)
    }

    @Test fun storedJs8SpeedsKeepSupportedSelectionsAndRecoverEmptySets() {
        assertEquals(setOf("Slow", "Turbo"), normalizeJs8Speeds(setOf("Slow", "Turbo", "unknown")))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(null))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(emptySet()))
        assertEquals(allJs8Speeds, normalizeJs8Speeds(setOf("unknown")))
    }

    @Test fun js8SpeedTogglesKeepAtLeastOneSelection() {
        val normal = setOf("Normal")
        assertEquals(normal, toggleJs8Speed(normal, "Normal"))
        val withFast = toggleJs8Speed(normal, "Fast")
        assertEquals(setOf("Normal", "Fast"), withFast)
        assertEquals(normal, toggleJs8Speed(withFast, "Fast"))
    }

    @Test fun callsignNormalizesAndCapsLength() {
        assertEquals("K4MBD/P", normalizeCallsign("  k4-mbd/p! "))
        assertEquals("0123456789AB", normalizeCallsign("0123456789abcde"))
        assertEquals("", normalizeCallsign(" !ø "))
    }

    @Test fun maidenheadGridChecksFieldAndSubsquareRanges() {
        assertTrue(isValidGrid("EM73"))
        assertTrue(isValidGrid(" rr99xx "))
        assertFalse(isValidGrid(""))
        assertFalse(isValidGrid("SM73"))
        assertFalse(isValidGrid("EM7A"))
        assertFalse(isValidGrid("EM73YB"))
        assertFalse(isValidGrid("EM73A"))
        assertFalse(isValidGrid("EM73AB12"))
    }

    @Test fun highlightingMatchesRecipientsRatherThanSenders() {
        val ft8 = HeardDecode("12:00", "K4MBD W1AW -10", "W1AW", null, "-10", mode = "FT8")
        val js8 = ft8.copy(text = "W1AW: K4MBD>HELLO", mode = "JS8")
        assertTrue(isAddressedToStation(ft8, "K4MBD"))
        assertTrue(isAddressedToStation(js8, "K4MBD"))
        assertFalse(isAddressedToStation(js8, "W1AW"))
        assertFalse(isAddressedToStation(ft8, "K4MB"))
    }
}
