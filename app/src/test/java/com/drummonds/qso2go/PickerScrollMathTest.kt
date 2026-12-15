// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerScrollMathTest {
    @Test fun countsPartlyAndCompletelyHiddenRows() {
        assertEquals(0, moreBelow(0, -1))
        assertEquals(8, moreBelow(8, -1))
        assertEquals(3, moreBelow(8, 4))
        assertEquals(0, moreBelow(8, 7))
        assertEquals(0, moreBelow(8, 9))
    }

    @Test fun fitRequiresTheWholeLastRow() {
        assertTrue(fitsWithoutScrolling(0, 0, false))
        assertTrue(fitsWithoutScrolling(8, 8, true))
        assertFalse(fitsWithoutScrolling(8, 8, false))
        assertFalse(fitsWithoutScrolling(8, 7, true))
    }

    @Test fun noThumbWhenEverythingFits() {
        assertNull(scrollThumb(0, 0, 0f, 0))
        assertNull(scrollThumb(8, 0, 0f, 8))
        assertNull(scrollThumb(8, 0, 0f, 10))
    }

    @Test fun thumbTracksPartialScroll() {
        val thumb = requireNotNull(scrollThumb(40, 10, 0.5f, 8))
        assertEquals(0.2f, thumb.heightFraction, 0.0001f)
        assertEquals(0.2625f, thumb.topFraction, 0.0001f)
    }

    @Test fun thumbStaysInsideTrack() {
        val end = requireNotNull(scrollThumb(1000, 999, 0.9f, 1))
        assertEquals(0.08f, end.heightFraction, 0.0001f)
        assertEquals(1f, end.topFraction + end.heightFraction, 0.0001f)
        assertEquals(0f, requireNotNull(scrollThumb(40, 0, -0.5f, 8)).topFraction, 0f)
    }

    @Test fun halfRowOnlyWhenOverflowing() {
        assertEquals(0f, visibleRowsTarget(0, 8), 0f)
        assertEquals(5f, visibleRowsTarget(5, 8), 0f)
        assertEquals(8f, visibleRowsTarget(8, 8), 0f)
        assertEquals(7.5f, visibleRowsTarget(9, 8), 0f)
    }
}
