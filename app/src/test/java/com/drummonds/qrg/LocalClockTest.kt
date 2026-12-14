// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalClockTest {
    @Test
    fun utcInstantDisplaysInTheRequestedLocalZone() {
        assertEquals(
            "Oct 10, 7:30:00 PM",
            localClock("23:30:00", "20261010", java.time.ZoneId.of("America/New_York")),
        )
    }
}
