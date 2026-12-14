// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiverSearchTest {
    @Test
    fun receiverSearchMatchesNamePlaceAndCountry() {
        val rows = listOf(
            KiwiListing("one", 8073, "K1RA receiver", "USA", "Virginia", 38.7, -77.8, 1, 8, true),
            KiwiListing("two", 8073, "DAB956", "Germany", "Cottbus", 51.7, 14.3, 0, 3, true),
            KiwiListing("three", 8073, "Full receiver", "USA", "California", 37.0, -122.0, 8, 8, false),
        )
        val available = rows.filter { it.open }
        assertEquals(listOf("one"), filterReceivers(available, "virginia").map { it.host })
        assertEquals(listOf("one"), filterReceivers(available, "usa").map { it.host })
        assertEquals(listOf("two"), filterReceivers(available, "dab").map { it.host })
        assertEquals("Northeast USA", receiverRegion(rows[0]))
        assertEquals("Southwest USA", receiverRegion(rows[2]))
        assertEquals("Germany", receiverRegion(rows[1]))
    }
}
