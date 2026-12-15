// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CwBandSegmentsTest {
    private val dial = 7_027_500L
    private val wide = IqSpan(7_100_000, 200_000)
    private val audio = 0.0..3000.0

    @Test fun regionsAndLookupEdges() {
        val bands = listOf("160m", "80m", "40m", "30m", "20m", "17m", "15m", "12m", "10m", "6m")
        val common = listOf(10100 to 10130, 14000 to 14070, 18068 to 18095, 21000 to 21070,
            24890 to 24915, 28000 to 28070, 50000 to 50100)
        for (region in IaruRegion.values()) {
            val low = if (region == IaruRegion.R1) listOf(1810 to 1838, 3500 to 3570, 7000 to 7040)
                else listOf(1800 to 1840, 3500 to 3600, 7000 to 7060)
            for ((band, edges) in bands.zip(low + common)) {
                val segment = CwSegment(band, edges.first * 1000L, edges.second * 1000L)
                assertEquals(segment, cwSegmentOf(band, region))
                assertEquals(segment, cwSegmentFor(segment.loHz, region))
                assertEquals(segment, cwSegmentFor(segment.hiHz - 1, region))
                assertNull(cwSegmentFor(segment.hiHz, region))
            }
        }
        assertNull(cwSegmentOf("60m"))
        assertNull(cwSegmentFor(13_000_000))
    }

    @Test fun iqIntersectionAndFallback() {
        assertEquals(audio, cwZoomLimits(dial))
        assertEquals(audio, cwZoomLimits(13_000_000))
        assertEquals(-27500.0..32500.0, cwZoomLimits(dial, iq = wide))
        assertEquals(-27500.0..12500.0, cwZoomLimits(dial, IaruRegion.R1, wide))
        assertEquals(-9500.0..14500.0, cwZoomLimits(dial, iq = IqSpan(7_030_000, 24_000)))
        assertEquals(2000.0..62000.0, cwZoomLimits(6_998_000, iq = wide))
        for (off in listOf(7_200_000L, 13_000_000L)) assertEquals(audio, cwZoomLimits(off, iq = wide))
        for (iq in listOf(IqSpan(8_000_000, 100_000), IqSpan(dial, 100), IqSpan(dial, 2999)))
            assertEquals(audio, cwZoomLimits(dial, iq = iq))
    }

    @Test fun tuningAndPanStopAtEdges() {
        val limits = cwZoomLimits(dial, iq = wide)
        val full = WaterfallViewport.full(limits.start, limits.endInclusive)
        val view = full.zoomBy(10.0, 0.0)
        assertEquals(0.0, clampToLimits(0.0, limits), 0.0)
        assertEquals(full.limitLo, clampToLimits(full.limitLo - 10, limits), 0.0)
        assertEquals(full.limitHi, clampToLimits(full.limitHi + 10, limits), 0.0)
        assertEquals(full.limitLo, view.panBy(5000f, 300f).lo, 0.0)
        assertEquals(full.limitHi, view.panBy(-5000f, 300f).hi, 0.0)
        assertEquals(full, view.zoomBy(0.01, -100.0))
    }
}
