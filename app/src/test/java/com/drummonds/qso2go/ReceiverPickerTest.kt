// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiverPickerTest {
    private val base = KiwiListing("a", 8073, "Alpha", "UK", "London", null, null, 1, 4, true)

    @Test fun knownDistancesFirstThenNamesWithStableTies() {
        val near = base.copy(host = "near", name = "Zulu", lat = 0.0, lon = 1.0)
        val far = base.copy(host = "far", lat = 0.0, lon = 10.0)
        val partial = base.copy(host = "partial", name = "Beta", lat = 2.0)
        val duplicate = base.copy(host = "b")
        val input = listOf(partial, far, duplicate, near, base)
        val rows = sortReceiversByDistance(input, 0.0, 0.0)
        assertEquals(listOf(near, far, duplicate, base, partial), rows.map { it.listing })
        assertEquals(111.2, rows.first().distanceKm!!, 0.1)
        assertTrue(rows.drop(2).all { it.distanceKm == null })
        val unknown = sortReceiversByDistance(input, null, 0.0)
        assertTrue(unknown.all { it.distanceKm == null })
        assertEquals(listOf(far, duplicate, base, partial, near), unknown.map { it.listing })
    }

    @Test fun formatsHzRangesAndRejectsInvalidCoverage() {
        assertEquals("0-30 MHz", formatBandCoverage("0-30000000"))
        assertEquals("0.01-30 MHz", formatBandCoverage("10000-30000000"))
        assertEquals("1.8-29.6 MHz", formatBandCoverage(" 1800000 - 29560000 "))
        for (invalid in listOf("", "unknown", "0-", "-1-10", "2-1", "0-0", "1-2-3", "0-30 MHz")) {
            assertEquals("", formatBandCoverage(invalid))
        }
    }

    @Test fun bandsAreOptionalAndDoNotChangeSlotOrSearchRules() {
        val seed = KiwiSeed("radio.example", 8073, "London, UK")
        val fields = parseKiwiStatus("ext_api=1\nusers=1\nusers_max=4\ngps=(51.5, -0.1)")
        val original = checkNotNull(listingFromStatus(seed, fields))
        assertTrue(original.open)
        assertEquals("", original.bands)
        val bands = "10000-30000000"
        val listing = checkNotNull(listingFromStatus(seed, fields + ("bands" to bands)))
        assertEquals(original.copy(bands = bands), listing)
        assertEquals(listOf(listing), filterReceivers(listOf(listing), "LONDON"))
        val full = checkNotNull(listingFromStatus(seed, fields + ("users" to "3")))
        assertTrue(!full.open)
        assertEquals(listing, nearestOpen(listOf(full, listing), 51.5, -0.1))
    }
}
