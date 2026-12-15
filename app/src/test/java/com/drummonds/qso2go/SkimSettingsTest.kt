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
class SkimSettingsTest {
    @Test fun defaultsAndUnsupportedPreferences() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = SettingsStore.load(context)
        assertTrue(defaults.cwAuto)
        assertEquals(8, defaults.skimMaxChannels)
        assertEquals(30, defaults.skimSilenceTimeoutS)
        SettingsStore.save(context, defaults.copy(skimMaxChannels = 6, skimSilenceTimeoutS = 90))
        assertEquals(defaults, SettingsStore.load(context))
    }

    @Test fun manualAndSupportedOptionsRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (channels in listOf(4, 8, 12)) for (timeout in listOf(15, 30, 60, 120)) {
            SettingsStore.save(context, AppSettings(cwAuto = false, skimMaxChannels = channels,
                skimSilenceTimeoutS = timeout))
            val saved = SettingsStore.load(context)
            assertFalse(saved.cwAuto)
            assertEquals(channels, saved.skimMaxChannels)
            assertEquals(timeout, saved.skimSilenceTimeoutS)
        }
    }
}
