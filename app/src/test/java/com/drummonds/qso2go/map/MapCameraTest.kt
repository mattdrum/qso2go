// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCameraTest {
    private val width = 800f
    private val height = 600f

    @Test fun screenRoundTripAcrossDateLine() {
        val camera = MapCamera.centeredOn(LatLon(40.0, 179.0), 4096.0)
        val (x, y) = camera.toScreen(41.0, -178.0, width, height)
        assertTrue(x in width / 2..width)
        val position = camera.fromScreen(x, y, width, height)
        assertEquals(41.0, position.lat, 1e-5)
        assertEquals(-178.0, position.lon, 1e-5)
    }

    @Test fun zoomAnchorsFocusEvenAtScaleLimit() {
        val camera = MapCamera(0.98, 0.4, 2048.0)
        val x = 740f
        val y = 140f
        val before = camera.fromScreen(x, y, width, height)
        for (factor in listOf(2.5, 100_000.0)) {
            val zoomed = camera.zoomBy(factor, x, y, width, height)
            val after = zoomed.fromScreen(x, y, width, height)
            assertEquals(before.lat, after.lat, 1e-9)
            assertEquals(before.lon, after.lon, 1e-9)
        }
    }

    @Test fun clampFitsViewportAndKeepsPolesInsideWorld() {
        assertEquals(MapCamera(0.25, 0.5, 900.0), MapCamera(1.25, -2.0, 2.0).clamp(360f, 900f))
        assertEquals(
            MapCamera(0.75, 0.875, 2400.0),
            MapCamera(-0.25, 3.0, 2400.0).clamp(width, height),
        )
        assertEquals(4_194_304.0, MapCamera(0.5, 0.5, 9e6).clamp(width, height).worldPx, 0.0)
    }

    @Test fun minimumZoomFillsBothViewportOrientations() {
        val position = LatLon(25.0, -83.0)
        for ((w, h) in listOf(360f to 900f, 900f to 360f)) {
            val camera = MapCamera.centeredOn(position, 1.0).clamp(w, h)
            val zoomedOut = camera.zoomBy(0.1, w / 2, h / 2, w, h)
            assertEquals(maxOf(w, h).toDouble(), zoomedOut.worldPx, 0.0)
            assertEquals(Mercator.x(position.lon), zoomedOut.centerX, 0.0)
            val halfHeight = h / (2 * zoomedOut.worldPx)
            assertTrue(zoomedOut.centerY in halfHeight..(1 - halfHeight))
        }
    }

    @Test fun panWrapsLongitude() {
        val camera = MapCamera(0.125, 0.5, 1024.0).panBy(256f, 64f)
        assertEquals(0.875, camera.centerX, 0.0)
        assertEquals(0.4375, camera.centerY, 0.0)
    }

    @Test fun fitGridCentersGridAndKeepsItVisible() {
        val bounds = gridBounds("EM86")!!
        val camera = MapCamera.fitGrid("EM86", width, height)!!
        val (x, y) = camera.toScreen(bounds.north, bounds.west, width, height)
        assertTrue(x in 0f..width / 2 && y in 0f..height / 2)
        assertEquals(width / 2, camera.toScreen(bounds.center.lat, bounds.center.lon, width, height).first, 0.001f)
        assertNull(MapCamera.fitGrid("invalid", width, height))
    }

    @Test fun hitTestPicksNearestAndRejectsOutsideRadius() {
        val camera = MapCamera(0.5, 0.5, 1000.0)
        fun station(call: String, lon: Double) = MapStation(
            call, null, LatLon(0.0, lon), false, null, "20m", "FT8", "CQ $call", null,
            "17:00:00", null, null, true, false, false, null, null,
        )
        val farther = station("K1ABC", -4.0)
        val nearer = station("K2XYZ", 1.0)
        val stations = listOf(farther, nearer)
        assertEquals(nearer, hitTestStation(stations, camera, width, height, 400f, 300f, 24f))
        assertNull(hitTestStation(stations, camera, width, height, 500f, 300f, 24f))

        val seam = station("ZL1QXV", 180.0)
        assertEquals(seam, hitTestStation(listOf(seam), camera, 1000f, height, 999f, 300f, 24f))
    }
}
