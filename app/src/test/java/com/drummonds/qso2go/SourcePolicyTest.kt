// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class SourcePolicyTest {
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
