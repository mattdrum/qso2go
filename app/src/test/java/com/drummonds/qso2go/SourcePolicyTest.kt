// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePolicyTest {
    @Test fun screenRequiresBothReceiveAndOptIn() {
        assertEquals(false, shouldKeepScreenOn(receiving = false, setting = false))
        assertEquals(false, shouldKeepScreenOn(receiving = false, setting = true))
        assertEquals(false, shouldKeepScreenOn(receiving = true, setting = false))
        assertEquals(true, shouldKeepScreenOn(receiving = true, setting = true))
    }

    @Test fun onlyActiveOnlineSdrNeedsWifiLock() {
        val sources = SourcePolicy.all + "unknown"
        assertEquals(emptyList<String>(), sources.filter { needsWifiLock(it, receiving = false) })
        assertEquals(listOf(SourcePolicy.ONLINE_SDR), sources.filter { needsWifiLock(it, receiving = true) })
    }

    @Test fun onlySelectableSavedChoicesAreRestored() {
        assertEquals(listOf("Mic", "Public SDR", "USB SDR", "USB audio (unavailable)"), SourcePolicy.all)
        for (online in listOf(false, true)) {
            for (saved in listOf(null, "", " ", "unknown", SourcePolicy.USB, SourcePolicy.MIC)) {
                assertEquals(SourcePolicy.MIC, SourcePolicy.defaultSource(saved, online))
            }
            assertEquals(SourcePolicy.USB_SDR, SourcePolicy.defaultSource(SourcePolicy.USB_SDR, online))
            val expected = if (online) SourcePolicy.ONLINE_SDR else SourcePolicy.MIC
            assertEquals(expected, SourcePolicy.defaultSource(SourcePolicy.ONLINE_SDR, online))
        }
    }

    @Test fun selectableSourcesDependOnConnectivity() {
        val sources = SourcePolicy.all + "unknown"
        assertEquals(listOf("Mic", "USB SDR"), sources.filter { SourcePolicy.isSelectable(it, online = false) })
        assertEquals(listOf("Mic", "Public SDR", "USB SDR"), sources.filter { SourcePolicy.isSelectable(it, online = true) })
    }
}
