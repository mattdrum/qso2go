// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutModeTest {
    @Test fun phonesAndTablets() {
        assertEquals(LayoutMode.Wide, layoutModeFor(900, 412))
        assertEquals(LayoutMode.Compact, layoutModeFor(411, 891))
        assertEquals(LayoutMode.Compact, layoutModeFor(600, 1024))
        assertEquals(LayoutMode.Wide, layoutModeFor(1280, 800))
        assertEquals(LayoutMode.Compact, layoutModeFor(412, 900))
    }

    @Test fun inclusiveWidthAndStrictAspectRatio() {
        assertEquals(LayoutMode.Compact, layoutModeFor(599, 400))
        assertEquals(LayoutMode.Wide, layoutModeFor(600, 400))
        assertEquals(LayoutMode.Compact, layoutModeFor(650, 500))
        assertEquals(LayoutMode.Wide, layoutModeFor(651, 500))
    }
}
