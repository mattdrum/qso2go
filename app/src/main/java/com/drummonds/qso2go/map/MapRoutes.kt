// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import kotlin.math.abs

/** Mercator world coordinates with continuous, unwrapped x and y in [0, 1]. */
data class WorldPoint(val x: Double, val y: Double)

fun routeWorldLines(a: LatLon, b: LatLon, segments: Int = 96): List<List<WorldPoint>> = buildList {
    val points = greatCirclePoints(a, b, segments)
    var x = Mercator.x(points.first().lon)
    var line = mutableListOf<WorldPoint>()
    if (abs(a.lat) <= Mercator.MAX_LAT) line += WorldPoint(x, Mercator.y(a.lat))

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val next = points[i]
        val delta = next.lon - prev.lon
        val dx = when {
            delta > 180 -> delta - 360
            delta < -180 -> delta + 360
            else -> delta
        } / 360
        val inside = abs(next.lat) <= Mercator.MAX_LAT
        if (inside != (abs(prev.lat) <= Mercator.MAX_LAT)) {
            // Clip in latitude before projecting so the hidden arc never runs along the edge.
            val outside = if (inside) prev else next
            val edge = if (outside.lat > 0) Mercator.MAX_LAT else -Mercator.MAX_LAT
            val fraction = (edge - prev.lat) / (next.lat - prev.lat)
            if (fraction > 0 && fraction < 1) line += WorldPoint(x + fraction * dx, Mercator.y(edge))
            if (!inside) {
                if (line.size >= 2) add(line)
                line = mutableListOf()
            }
        }
        x += dx
        if (inside) line += WorldPoint(x, Mercator.y(next.lat))
    }
    if (line.size >= 2) add(line)
}

enum class RouteKind { PAIR, HOME, SELECTED }

data class RoutePlan(val from: LatLon, val to: LatLon, val kind: RouteKind, val station: MapStation)

fun routePlan(model: GridMapState, selected: MapStation?): List<RoutePlan> = buildList {
    val exact = model.stations.filterNot { it.fromDxcc }
    val stationsByCall = exact.associateBy { it.call }
    val drawnPairs = mutableSetOf<Pair<String, String>>()
    for (station in exact) {
        val other = stationsByCall[station.workingCall] ?: continue
        if (station == other) continue
        val pair = if (station.call < other.call) station.call to other.call else other.call to station.call
        if (drawnPairs.add(pair)) {
            add(RoutePlan(station.position, other.position, RouteKind.PAIR, station))
        }
    }
    val home = model.myPosition ?: return@buildList
    for (station in exact.asSequence().filterNot { it == selected }.take(12)) {
        add(RoutePlan(home, station.position, RouteKind.HOME, station))
    }
    if (selected != null && !selected.fromDxcc) {
        add(RoutePlan(home, selected.position, RouteKind.SELECTED, selected))
    }
}
