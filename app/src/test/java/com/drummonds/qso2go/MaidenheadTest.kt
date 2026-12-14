// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class MaidenheadTest {
    @Test
    fun philadelphiaAreaIsFn20() {
        val grid = maidenhead(40.0, -75.0)
        assertEquals("FN20", grid.take(4))
    }

    @Test
    fun greenwichIsIo91() {
        val grid = maidenhead(51.5, -0.1)
        assertEquals("IO91", grid.take(4))
    }
}
