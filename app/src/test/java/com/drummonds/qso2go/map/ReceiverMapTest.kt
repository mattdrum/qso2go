// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiverMapTest {
    private fun dot(lon: Double) = ReceiverDot("host-$lon", "Radio", LatLon(0.0, lon), 1, 4)

    @Test fun nearestInsideRadiusWinsAndBoundaryIsIncluded() {
        val camera = MapCamera(0.5, 0.5, 1000.0)
        val near = dot(1.0)
        val dots = listOf(dot(-4.0), near)
        assertEquals(near, hitTestReceiver(dots, camera, 800f, 600f, 400f, 300f, 24f))
        assertTrue(hitTestReceiver(dots, camera, 800f, 600f, 400f, 325f, 24f) == null)
        val center = dot(0.0)
        assertEquals(center, hitTestReceiver(listOf(center), camera, 800f, 600f, 400f, 324f, 24f))
    }

    @Test fun hitTestsAcrossDateLineAndAtRepeatedWorldEdge() {
        val camera = MapCamera.centeredOn(LatLon(0.0, 179.0), 4096.0)
        val across = dot(-179.0)
        assertEquals(across, hitTestReceiver(listOf(across), camera, 800f, 600f, 400f, 300f, 24f))
        val seam = dot(180.0)
        val world = MapCamera(0.5, 0.5, 1000.0)
        assertEquals(seam, hitTestReceiver(listOf(seam), world, 1000f, 600f, 999f, 300f, 24f))
    }
}
