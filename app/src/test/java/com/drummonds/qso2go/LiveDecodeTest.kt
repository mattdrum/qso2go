// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveDecodeTest {
    @Test
    fun mainDecodeTableShowsOnlyTheActiveBandModeAndDial() {
        val active = HeardDecode("12:00:00", "CQ K1ABC FN42", "K1ABC", "FN42", null, "20m", "FT8", "14.074")
        val other = HeardDecode("12:00:15", "CQ W1XYZ FN31", "W1XYZ", "FN31", null, "40m", "FT8", "7.074")
        assertEquals(listOf(active), decodesForContext(listOf(other, active), "20m", "FT8", "14.074"))
    }
}
