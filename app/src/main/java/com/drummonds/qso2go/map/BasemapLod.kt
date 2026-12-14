// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

enum class BasemapLod { COARSE, MEDIUM, FULL }

fun lodFor(worldPx: Double): BasemapLod = when {
    worldPx < 1500 -> BasemapLod.COARSE
    worldPx < 4096 -> BasemapLod.MEDIUM
    else -> BasemapLod.FULL
}

class BasemapLevels(basemap: Basemap) {
    private val coarse by lazy {
        listOfNotNull(basemap.layers["land_coarse"], basemap.layers["lakes_coarse"])
    }
    private val full by lazy {
        listOfNotNull(basemap.layers["land"], basemap.layers["lakes"], basemap.layers["states"])
    }
    private val medium by lazy {
        full.map { layer ->
            val rings = layer.rings.mapNotNull { ring ->
                simplifyRing(ring, 0.08f, layer.polygons).takeIf { it.isNotEmpty() }
            }
            BasemapLayer(layer.name, layer.polygons, rings)
        }
    }

    fun layersFor(lod: BasemapLod): List<BasemapLayer> = when (lod) {
        BasemapLod.COARSE -> coarse
        BasemapLod.MEDIUM -> medium
        BasemapLod.FULL -> full
    }

    fun pointCount(lod: BasemapLod): Int = layersFor(lod).sumOf { layer -> layer.rings.sumOf { it.size / 2 } }
}

/** Simplifies interleaved longitude/latitude pairs. Polygon closure is implicit in the result. */
fun simplifyRing(ring: FloatArray, toleranceDeg: Float, closed: Boolean): FloatArray {
    require(ring.size % 2 == 0 && toleranceDeg.isFinite() && toleranceDeg >= 0f)
    val minimum = if (closed) 3 else 2
    var count = ring.size / 2
    if (closed && count > 1 && ring[0] == ring[ring.size - 2] && ring[1] == ring.last()) count--
    if (count < minimum) return FloatArray(0)

    val toleranceSquared = toleranceDeg.toDouble() * toleranceDeg
    val keep = BooleanArray(count + if (closed) 1 else 0)
    val pending = ArrayDeque<IntRange>()
    if (closed) {
        var west = ring[0]
        var east = west
        var south = ring[1]
        var north = south
        var opposite = 1
        var farthest = 0.0
        for (i in 1 until count) {
            val x = ring[i * 2]
            val y = ring[i * 2 + 1]
            west = minOf(west, x)
            east = maxOf(east, x)
            south = minOf(south, y)
            north = maxOf(north, y)
            val dx = x.toDouble() - ring[0]
            val dy = y.toDouble() - ring[1]
            val distance = dx * dx + dy * dy
            if (distance > farthest) {
                farthest = distance
                opposite = i
            }
        }
        if (maxOf(east - west, north - south) < toleranceDeg) return FloatArray(0)
        // Split the loop into two arcs with distinct endpoints.
        pending.addLast(0..opposite)
        pending.addLast(opposite..count)
    } else {
        pending.addLast(0 until count)
    }

    while (pending.isNotEmpty()) {
        val segment = pending.removeLast()
        val start = segment.first
        val end = segment.last
        keep[start] = true
        keep[end] = true
        val a = start * 2
        val b = if (end == count) 0 else end * 2
        val dx = ring[b].toDouble() - ring[a]
        val dy = ring[b + 1].toDouble() - ring[a + 1]
        val lengthSquared = dx * dx + dy * dy
        var split = -1
        var farthest = toleranceSquared
        for (i in start + 1 until end) {
            val x = ring[i * 2].toDouble() - ring[a]
            val y = ring[i * 2 + 1].toDouble() - ring[a + 1]
            val fraction = if (lengthSquared == 0.0) 0.0
                else ((x * dx + y * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val offsetX = x - fraction * dx
            val offsetY = y - fraction * dy
            val distance = offsetX * offsetX + offsetY * offsetY
            if (distance > farthest) {
                farthest = distance
                split = i
            }
        }
        if (split >= 0) {
            pending.addLast(start..split)
            pending.addLast(split..end)
        }
    }
    if (closed) keep[count] = false
    val retained = keep.count { it }
    if (retained < minimum) return ring.copyOf(count * 2)

    val result = FloatArray(retained * 2)
    var offset = 0
    for (i in 0 until count) {
        if (keep[i]) {
            result[offset++] = ring[i * 2]
            result[offset++] = ring[i * 2 + 1]
        }
    }
    return result
}
