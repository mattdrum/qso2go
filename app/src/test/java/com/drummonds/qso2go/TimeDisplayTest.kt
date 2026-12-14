// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeDisplayTest {
    private val newYork = ZoneId.of("America/New_York")

    @Test fun rxLegendFollowsClockSetting() {
        assertEquals(R.string.decode_rx_legend, rxLegendRes(local = true))
        assertEquals(R.string.decode_rx_legend_utc, rxLegendRes(local = false))
    }

    @Test fun clockLabelShowsLocalStandardTimeOrUtc() {
        val epochMs = Instant.parse("2026-12-14T18:03:51Z").toEpochMilli()
        assertEquals("13:03:51 EST", clockLabel(epochMs, local = true, zone = newYork))
        assertEquals("18:03:51 UTC", clockLabel(epochMs, local = false, zone = newYork))
    }

    @Test fun clockLabelShowsDaylightTimeInSummer() {
        val epochMs = Instant.parse("2026-07-14T18:03:51Z").toEpochMilli()
        assertEquals("14:03:51 EDT", clockLabel(epochMs, local = true, zone = newYork))
    }

    @Test fun decodeClockUsesTheDecodeDateForLocalTime() {
        assertEquals("130351", decodeClock("18:03:51", "20261214", local = true, zone = newYork))
        assertEquals("140351", decodeClock("18:03:51", "20260714", local = true, zone = newYork))
        assertEquals("180351", decodeClock("18:03:51", "20261214", local = false, zone = newYork))
    }

    @Test fun decodeClockFallsBackToTheOriginalTimeWithoutColons() {
        assertEquals("250351", decodeClock("25:03:51", "20261214", local = true, zone = newYork))
        assertEquals("", decodeClock("", "20261214", local = true, zone = newYork))
    }

    @Test fun settingsDefaultToLocalTimeAndExpandedWaterfall() {
        assertTrue(AppSettings().useLocalTime)
        assertFalse(AppSettings().waterfallCompact)
    }
}
