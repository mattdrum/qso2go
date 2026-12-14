// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MapMathTest {
    @Test fun maidenheadBoundsAndRoundTrips() {
        assertEquals(GridBounds(36.0, -84.0, 37.0, -82.0), gridBounds("em86"))
        assertEquals(GridBounds(30.0, -100.0, 40.0, -80.0), gridBounds("EM"))
        val center = gridCenter("FN31pr")!!
        assertEquals(41.729, center.lat, 0.05)
        assertEquals(-72.708, center.lon, 0.05)
        assertEquals("FN31pr", gridOf(center, 6))
        assertEquals("FN31", gridOf(center))
        assertEquals("RR99xx", gridOf(LatLon(90.0, 180.0), 6))
        assertEquals("AA00aa", gridOf(LatLon(-90.0, -180.0), 6))
        listOf("AS", "EM8", "EM8X", "FN31pz", "").forEach { assertNull(gridBounds(it)) }
    }

    @Test fun distanceBearingAndGreatCircle() {
        val em86 = gridCenter("EM86")!!
        val jo01 = gridCenter("JO01")!!
        assertEquals(6539.8, distanceKm(em86, jo01), 65.398)
        assertEquals(50.0, initialBearingDeg(gridCenter("FN20")!!, jo01), 3.0)
        val route = greatCirclePoints(em86, jo01)
        assertEquals(65, route.size)
        assertEquals(em86, route.first())
        assertEquals(jo01, route.last())
        assertEquals(distanceKm(em86, jo01) / 2, distanceKm(em86, route[32]), 1e-8)
        val antipode = LatLon(-em86.lat, em86.lon + 180)
        val halfEarth = greatCirclePoints(em86, antipode, 8)
        assertEquals(antipode, halfEarth.last())
        assertTrue(halfEarth.all { it.lat.isFinite() && it.lon in -180.0..180.0 })
        assertEquals(List(3) { em86 }, greatCirclePoints(em86, em86, 2))

        val pacific = greatCirclePoints(LatLon(35.0, 160.0), LatLon(35.0, -160.0), 9)
        val split = splitAtAntimeridian(pacific)
        assertEquals(2, split.size)
        assertEquals(pacific, split.flatten())
        assertTrue(splitAtAntimeridian(emptyList()).isEmpty())
        assertEquals("1,234 mi", formatDistance(1986.0))
        assertEquals("1,987 km", formatDistance(1987.0, miles = false))
    }

    @Test fun mercatorRoundTrip() {
        assertEquals(0.0, Mercator.y(90.0), 1e-10)
        assertEquals(1.0, Mercator.y(-90.0), 1e-10)
        assertEquals(0.5, Mercator.y(0.0), 1e-12)
        assertEquals(51.5, Mercator.lat(Mercator.y(51.5)), 1e-10)
        assertEquals(-83.0, Mercator.lon(Mercator.x(-83.0)), 1e-10)
    }

    @Test fun solsticesElevationAndNightPolygon() {
        val juneMillis = Instant.parse("2026-06-21T12:00:00Z").toEpochMilli()
        val june = subSolarPoint(juneMillis)
        assertEquals(23.44, june.lat, 0.5)
        assertEquals(0.0, june.lon, 2.0)
        val december = subSolarPoint(Instant.parse("2026-12-21T17:00:00Z").toEpochMilli())
        assertEquals(-23.44, december.lat, 0.5)
        assertEquals(-75.0, december.lon, 2.5)

        assertTrue(solarElevationDeg(LatLon(june.lat, june.lon), juneMillis) > 89.0)
        val oppositeLon = if (june.lon > 0) june.lon - 180 else june.lon + 180
        assertTrue(solarElevationDeg(LatLon(-june.lat, oppositeLon), juneMillis) < -89.0)
        assertEquals(0.0, solarElevationDeg(LatLon(terminatorLatitude(42.0, june), 42.0), juneMillis), 1e-8)

        for (sun in listOf(june, december, SubSolar(0.0, 0.0))) {
            val night = nightPolygon(sun, 7.0)
            assertEquals(night.first(), night.last())
            assertTrue(night.all { it.lat.isFinite() && it.lon.isFinite() })
            val pole = if (sun.lat > 0) -90.0 else 90.0
            assertTrue(LatLon(pole, 180.0) in night)
            assertTrue(LatLon(pole, -180.0) in night)
        }
    }
}
