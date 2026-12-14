// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import org.junit.Assert.*
import org.junit.Test

class BasemapTest {
    @Test fun bundledLayersAndCoordinates() {
        val map = mapAsset("basemap.bin").inputStream().buffered().use(Basemap::read)
        assertEquals(setOf("land", "lakes", "states", "land_coarse", "lakes_coarse"), map.layers.keys)
        assertTrue(map.layers.getValue("land").polygons)
        assertTrue(map.layers.getValue("lakes").polygons)
        assertTrue(map.layers.getValue("land_coarse").polygons)
        assertTrue(map.layers.getValue("lakes_coarse").polygons)
        assertFalse(map.layers.getValue("states").polygons)
        assertTrue(map.layers.getValue("land").rings.size > 1000)
        for (layer in map.layers.values) {
            for (ring in layer.rings) {
                assertEquals(0, ring.size % 2)
                for (i in ring.indices step 2) {
                    assertTrue(ring[i] in -180f..180f && ring[i + 1] in -90f..90f)
                }
            }
        }
    }

    @Test fun rejectsWrongMagicOrVersion() {
        assertThrows(IllegalArgumentException::class.java) {
            Basemap.read(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 1).inputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            Basemap.read(byteArrayOf(81, 50, 71, 77, 0, 0, 0, 2).inputStream())
        }
    }
}
