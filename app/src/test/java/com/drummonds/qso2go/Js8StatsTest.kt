// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class Js8StatsTest {
    @Before
    @After
    fun resetStats() {
        Js8Stats.reset()
    }

    @Test fun compactSummaryShowsNoWindowsUntilOneIsOffered() {
        assertEquals("JS8 · no windows yet", Js8Stats.compactSummary(allJs8Speeds))
        Js8Stats.started("Normal")
        assertEquals("JS8 · no windows yet", Js8Stats.compactSummary(allJs8Speeds))
        Js8Stats.offered("Normal")
        assertEquals("JS8 · 0 frames · N F T U S", Js8Stats.compactSummary(allJs8Speeds))
    }

    @Test fun compactSummaryTotalsAllFramesAndShowsEnabledSpeedsInOrder() {
        Js8Stats.offered("Fast")
        Js8Stats.finished("Fast", 4, "12:00:00")
        Js8Stats.offered("Normal")
        Js8Stats.finished("Normal", 8, "12:00:15")

        assertEquals("JS8 · 12 frames · N8 F4 T U S", Js8Stats.compactSummary(allJs8Speeds))
        assertEquals("JS8 · 12 frames · F4 S", Js8Stats.compactSummary(setOf("Slow", "Fast")))
        assertEquals("JS8 · 12 frames", Js8Stats.compactSummary(emptySet()))
    }

    @Test fun compactSummaryUsesSingularForOneFrame() {
        Js8Stats.offered("Turbo")
        Js8Stats.finished("Turbo", 1, "12:00:00")
        assertEquals("JS8 · 1 frame · T1", Js8Stats.compactSummary(setOf("Turbo")))
    }

    @Test fun summaryCountsWindowsAndDecodedFramesPerSpeed() {
        repeat(3) {
            Js8Stats.offered("Normal")
            Js8Stats.started("Normal")
        }
        Js8Stats.finished("Normal", 2, "12:00:00")
        Js8Stats.finished("Normal", 0, "12:00:15")
        Js8Stats.finished("Normal", 0, "12:00:30")
        Js8Stats.offered("Fast")
        assertEquals(
            "Normal: 3 windows, 3 finished, 2 frames, 0 errors\n" +
                "Fast: 1 windows, 0 finished, 0 frames, 0 errors",
            Js8Stats.summary(),
        )
    }

    @Test fun summaryKeepsLatestErrorUntilReset() {
        assertEquals("JS8: no audio windows yet", Js8Stats.summary())
        Js8Stats.offered("Slow")
        Js8Stats.started("Slow")
        Js8Stats.failed("Slow", "first failure")
        Js8Stats.failed("Slow", "decoder stopped")
        assertEquals(
            "Slow: 1 windows, 0 finished, 0 frames, 2 errors, last error: decoder stopped",
            Js8Stats.summary(),
        )
        Js8Stats.reset()
        assertEquals("JS8: no audio windows yet", Js8Stats.summary())
    }
}
