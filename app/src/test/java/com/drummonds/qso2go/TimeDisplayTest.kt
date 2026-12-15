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
        assertEquals("13:03:51", decodeClock("18:03:51", "20261214", local = true, zone = newYork))
        assertEquals("14:03:51", decodeClock("18:03:51", "20260714", local = true, zone = newYork))
        assertEquals("18:03:51", decodeClock("18:03:51", "20261214", local = false, zone = newYork))
    }

    @Test fun decodeClockFallsBackToTheOriginalTime() {
        assertEquals("25:03:51", decodeClock("25:03:51", "20261214", local = true, zone = newYork))
        assertEquals("", decodeClock("", "20261214", local = true, zone = newYork))
    }

    @Test fun decodeAgeFloorsElapsedTimeToWholeUnits() {
        val received = Instant.parse("2026-12-14T18:03:51Z").toEpochMilli()
        fun age(seconds: Long) = decodeAgeLabel("18:03:51", "20261214", received + seconds * 1000)
        assertEquals("0s", age(0))
        assertEquals("12s", age(12))
        assertEquals("59s", age(59))
        assertEquals("1m", age(60))
        assertEquals("3m", age(199))
        assertEquals("59m", age(3599))
        assertEquals("1h", age(3600))
        assertEquals("23h", age(86399))
        assertEquals("1d", age(86400))
        assertEquals("2d", age(2 * 86400 + 3600))
    }

    @Test fun decodeAgeOmitsFutureAndInvalidTimes() {
        val now = Instant.parse("2026-12-14T18:03:51Z").toEpochMilli()
        assertEquals("", decodeAgeLabel("18:03:52", "20261214", now))
        assertEquals("", decodeAgeLabel("18:05:00", "20261214", now))
        assertEquals("", decodeAgeLabel("25:03:51", "20261214", now))
        assertEquals("", decodeAgeLabel("", null, now))
        assertEquals("", decodeAgeLabel("18:03:51", "20260230", now))
    }

    @Test fun undatedAgeUsesUtcTodayAndRollsBackOnlyBeyondOneMinuteAhead() {
        val now = Instant.parse("2026-01-01T00:00:10Z").toEpochMilli()
        assertEquals("7s", decodeAgeLabel("00:00:03", null, now))
        assertEquals("12s", decodeAgeLabel("23:59:58", null, now))
        assertEquals("", decodeAgeLabel("00:01:10", null, now))
        assertEquals("23h", decodeAgeLabel("00:01:11", null, now))
    }

    @Test fun settingsDefaultToLocalTimeAndExpandedWaterfall() {
        assertTrue(AppSettings().useLocalTime)
        assertFalse(AppSettings().waterfallCompact)
    }
}
