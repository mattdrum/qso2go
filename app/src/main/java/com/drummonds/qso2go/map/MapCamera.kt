// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import kotlin.math.floor
import kotlin.math.min

data class MapCamera(val centerX: Double, val centerY: Double, val worldPx: Double) {
    fun toScreen(lat: Double, lon: Double, w: Float, h: Float): Pair<Float, Float> {
        val dx = Mercator.x(lon) - centerX
        return ((dx - floor(dx + 0.5)) * worldPx + w / 2).toFloat() to
            ((Mercator.y(lat) - centerY) * worldPx + h / 2).toFloat()
    }

    fun fromScreen(px: Float, py: Float, w: Float, h: Float): LatLon = LatLon(
        Mercator.lat((centerY + (py - h / 2) / worldPx).coerceIn(0.0, 1.0)),
        Mercator.lon(wrapX(centerX + (px - w / 2) / worldPx)),
    )

    fun panBy(dx: Float, dy: Float): MapCamera =
        copy(centerX = wrapX(centerX - dx / worldPx), centerY = centerY - dy / worldPx)

    fun zoomBy(factor: Double, focusPx: Float, focusPy: Float, w: Float, h: Float): MapCamera {
        val next = limitScale(worldPx * factor, w, h)
        val adjustment = 1 / worldPx - 1 / next
        return MapCamera(
            centerX + (focusPx - w / 2) * adjustment,
            centerY + (focusPy - h / 2) * adjustment,
            next,
        ).clamp(w, h)
    }

    fun clamp(w: Float, h: Float): MapCamera {
        val scale = limitScale(worldPx, w, h)
        val halfHeight = min(0.5, h / (2 * scale))
        return MapCamera(wrapX(centerX), centerY.coerceIn(halfHeight, 1 - halfHeight), scale)
    }

    companion object {
        private const val MAX_WORLD_PX = 4_194_304.0

        private fun limitScale(value: Double, w: Float, h: Float): Double {
            val minWorldPx = maxOf(1.0, w.toDouble(), h.toDouble())
            return value.coerceIn(minWorldPx, maxOf(minWorldPx, MAX_WORLD_PX))
        }

        fun centeredOn(position: LatLon, worldPx: Double): MapCamera =
            MapCamera(wrapX(Mercator.x(position.lon)), Mercator.y(position.lat), worldPx)

        fun fitGrid(grid: String, w: Float, h: Float): MapCamera? {
            val bounds = gridBounds(grid) ?: return null
            val width = Mercator.x(bounds.east) - Mercator.x(bounds.west)
            val height = Mercator.y(bounds.south) - Mercator.y(bounds.north)
            return centeredOn(bounds.center, min(w / width, h / height) * 0.8).clamp(w, h)
        }
    }
}

private fun wrapX(x: Double) = x - floor(x)

fun hitTestStation(
    stations: List<MapStation>,
    camera: MapCamera,
    w: Float,
    h: Float,
    px: Float,
    py: Float,
    radiusPx: Float,
): MapStation? {
    var nearest: MapStation? = null
    var best = radiusPx * radiusPx
    for (station in stations) {
        val (x, y) = camera.toScreen(station.position.lat, station.position.lon, w, h)
        val worldDx = (x - px) / camera.worldPx
        val dx = ((worldDx - floor(worldDx + 0.5)) * camera.worldPx).toFloat()
        val dy = y - py
        val squared = dx * dx + dy * dy
        if (squared <= best && (nearest == null || squared < best)) {
            best = squared
            nearest = station
        }
    }
    return nearest
}
