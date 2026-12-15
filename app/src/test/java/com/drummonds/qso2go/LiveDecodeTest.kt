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

    @Test fun activeContextKeepsAllAudioOffsetsAndJs8Speeds() {
        for (mode in listOf("FT8", "FT4", "JS8")) {
            val speeds = if (mode == "JS8") allJs8Speeds else setOf(null)
            val rows = speeds.flatMap { speed ->
                listOf(750, 1500, 2250, null).map { hz ->
                    HeardDecode("12:00:00", "CQ K1ABC FN42", "K1ABC", "FN42", null,
                        "20m", mode, "14.074", js8Speed = speed, audioHz = hz)
                }
            }
            assertEquals(rows, decodesForContext(rows, "20m", mode, "14.074"))
        }
    }
}
