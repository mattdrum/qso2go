// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import kotlin.system.measureNanoTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BasemapLodTest {
    @Test fun realAssetPointCounts() {
        val basemap = mapAsset("basemap.bin").inputStream().use(Basemap::read)
        val levels = BasemapLevels(basemap)
        // Time the full layer lookup before MEDIUM uses it as its source.
        for (lod in listOf(BasemapLod.COARSE, BasemapLod.FULL, BasemapLod.MEDIUM)) {
            val nanos = measureNanoTime { levels.layersFor(lod) }
            System.out.println("LOD build $lod = ${nanos / 1_000_000.0} ms")
            assertSame(levels.layersFor(lod), levels.layersFor(lod))
        }
        val coarse = levels.pointCount(BasemapLod.COARSE)
        val medium = levels.pointCount(BasemapLod.MEDIUM)
        val full = levels.pointCount(BasemapLod.FULL)
        System.out.println("LOD points COARSE=$coarse MEDIUM=$medium FULL=$full")
        assertTrue(coarse < medium && medium < full)
        assertTrue(coarse < 15_000)
        assertTrue(medium < full * 0.5)
        assertEquals(
            listOf("land_coarse", "lakes_coarse"),
            levels.layersFor(BasemapLod.COARSE).map { it.name },
        )
    }

    @Test fun straightLineKeepsOnlyEndpoints() {
        val line = FloatArray(202) { if (it % 2 == 0) (it / 2) / 100f else 0f }
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 0f), simplifyRing(line, 0.08f, closed = false), 0f)
    }

    @Test fun tinyPolygonIsDroppedAndLargerPolygonKeepsThreeVertices() {
        val ring = floatArrayOf(0f, 0f, 1f, 0.01f, 2f, 0f, 0f, 0f)
        assertTrue(simplifyRing(ring.map { it / 100 }.toFloatArray(), 0.08f, closed = true).isEmpty())
        assertEquals(6, simplifyRing(ring, 0.08f, closed = true).size)
    }

    @Test fun thresholds() {
        assertEquals(BasemapLod.COARSE, lodFor(1499.99))
        assertEquals(BasemapLod.MEDIUM, lodFor(1500.0))
        assertEquals(BasemapLod.MEDIUM, lodFor(4095.99))
        assertEquals(BasemapLod.FULL, lodFor(4096.0))
    }
}
