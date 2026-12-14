// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import com.drummonds.qso2go.maidenhead
import java.util.Locale
import kotlin.math.*

data class LatLon(val lat: Double, val lon: Double)

data class GridBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center: LatLon get() = LatLon((south + north) / 2, (west + east) / 2)
}

private val locatorPattern = Regex("[A-Ra-r]{2}(?:[0-9]{2}(?:[A-Xa-x]{2})?)?")

fun gridBounds(grid: String): GridBounds? {
    if (!locatorPattern.matches(grid)) return null
    val locator = grid.uppercase()
    var west = (locator[0] - 'A') * 20.0 - 180
    var south = (locator[1] - 'A') * 10.0 - 90
    var width = 20.0
    var height = 10.0
    if (locator.length >= 4) {
        width /= 10
        height /= 10
        west += (locator[2] - '0') * width
        south += (locator[3] - '0') * height
    }
    if (locator.length == 6) {
        width /= 24
        height /= 24
        west += (locator[4] - 'A') * width
        south += (locator[5] - 'A') * height
    }
    return GridBounds(south, west, south + height, west + width)
}

fun gridCenter(grid: String): LatLon? = gridBounds(grid)?.center

fun gridOf(p: LatLon, chars: Int = 4): String =
    maidenhead(
        p.lat.coerceIn(-90.0, Math.nextDown(180.0) - 90.0),
        p.lon.coerceIn(-180.0, Math.nextDown(360.0) - 180.0),
    ).take(chars)

private fun radians(degrees: Double) = Math.toRadians(degrees)
private fun degrees(radians: Double) = Math.toDegrees(radians)
private fun normalizedLon(lon: Double) =
    if (lon in -180.0..180.0) lon else ((lon + 180) % 360 + 360) % 360 - 180

fun distanceKm(a: LatLon, b: LatLon): Double {
    val sinLat = sin(radians(b.lat - a.lat) / 2)
    val sinLon = sin(radians(b.lon - a.lon) / 2)
    val h = sinLat * sinLat + cos(radians(a.lat)) * cos(radians(b.lat)) * sinLon * sinLon
    return 2 * 6371.0088 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun initialBearingDeg(a: LatLon, b: LatLon): Double {
    val latA = radians(a.lat)
    val latB = radians(b.lat)
    val lonDelta = radians(b.lon - a.lon)
    val y = sin(lonDelta) * cos(latB)
    val x = cos(latA) * sin(latB) - sin(latA) * cos(latB) * cos(lonDelta)
    return (degrees(atan2(y, x)) + 360) % 360
}

fun greatCirclePoints(a: LatLon, b: LatLon, segments: Int = 64): List<LatLon> {
    require(segments > 0)
    val start = a.copy(lon = normalizedLon(a.lon))
    val end = b.copy(lon = normalizedLon(b.lon))
    if (start == end) return List(segments + 1) { start }

    val lat = radians(start.lat)
    val lon = radians(start.lon)
    val endLat = radians(end.lat)
    val deltaLon = radians(normalizedLon(end.lon - start.lon))
    val east = cos(endLat) * sin(deltaLon)
    val north = cos(lat) * sin(endLat) - sin(lat) * cos(endLat) * cos(deltaLon)
    val dot = sin(lat) * sin(endLat) + cos(lat) * cos(endLat) * cos(deltaLon)
    val tangent = hypot(east, north)
    val angle = atan2(tangent, dot)
    // At antipodes any great circle is valid. Use the initial due-east tangent.
    val bearing = if (tangent < 1e-15) PI / 2 else atan2(east, north)
    return List(segments + 1) { i ->
        when (i) {
            0 -> start
            segments -> end
            else -> {
                val arc = angle * i / segments
                val x = cos(lat) * cos(arc) - sin(lat) * sin(arc) * cos(bearing)
                val y = sin(arc) * sin(bearing)
                val z = sin(lat) * cos(arc) + cos(lat) * sin(arc) * cos(bearing)
                LatLon(degrees(atan2(z, hypot(x, y))), normalizedLon(degrees(lon + atan2(y, x))))
            }
        }
    }
}

fun splitAtAntimeridian(points: List<LatLon>): List<List<LatLon>> {
    if (points.isEmpty()) return emptyList()
    return buildList {
        var start = 0
        for (i in 1 until points.size) {
            if (abs(points[i].lon - points[i - 1].lon) > 180) {
                add(points.subList(start, i))
                start = i
            }
        }
        add(points.subList(start, points.size))
    }
}

object Mercator {
    const val MAX_LAT = 85.05112878
    fun y(latDeg: Double): Double =
        (0.5 - ln(tan(PI / 4 + radians(latDeg.coerceIn(-MAX_LAT, MAX_LAT)) / 2)) / (2 * PI))
            .coerceIn(0.0, 1.0)
    fun x(lonDeg: Double): Double = lonDeg / 360 + 0.5
    fun lat(y: Double): Double = degrees(atan(sinh(PI * (1 - 2 * y))))
    fun lon(x: Double): Double = (x - 0.5) * 360
}

data class SubSolar(val lat: Double, val lon: Double)

fun subSolarPoint(epochMillis: Long): SubSolar {
    val julianDay = 2440587.5 + epochMillis / 86_400_000.0
    val centuries = (julianDay - 2451545.0) / 36525
    val meanLongitude = radians((280.46646 + centuries * (36000.76983 + 0.0003032 * centuries)) % 360)
    val anomaly = radians((357.52911 + centuries * (35999.05029 - 0.0001537 * centuries)) % 360)
    val eccentricity = 0.016708634 - centuries * (0.000042037 + 0.0000001267 * centuries)
    val center = (1.914602 - centuries * (0.004817 + 0.000014 * centuries)) * sin(anomaly) +
        (0.019993 - 0.000101 * centuries) * sin(2 * anomaly) + 0.000289 * sin(3 * anomaly)
    val omega = radians(125.04 - 1934.136 * centuries)
    val solarLongitude = meanLongitude + radians(center - 0.00569 - 0.00478 * sin(omega))
    val obliquity = radians(23.439291 - 0.0130042 * centuries + 0.00256 * cos(omega))
    val y = tan(obliquity / 2).pow(2)
    val equationOfTime = 4 * degrees(
        y * sin(2 * meanLongitude) - 2 * eccentricity * sin(anomaly) +
            4 * eccentricity * y * sin(anomaly) * cos(2 * meanLongitude) -
            0.5 * y * y * sin(4 * meanLongitude) - 1.25 * eccentricity.pow(2) * sin(2 * anomaly),
    )
    val utcMinutes = Math.floorMod(epochMillis, 86_400_000L) / 60_000.0
    return SubSolar(
        degrees(asin(sin(obliquity) * sin(solarLongitude))),
        normalizedLon((720 - utcMinutes - equationOfTime) / 4),
    )
}

fun solarElevationDeg(p: LatLon, epochMillis: Long): Double =
    90 - distanceKm(p, subSolarPoint(epochMillis).let { LatLon(it.lat, it.lon) }) / 6371.0088 * 180 / PI

fun terminatorLatitude(lonDeg: Double, sun: SubSolar): Double {
    val declination = tan(radians(sun.lat))
    val denominator = if (sun.lat > 0) declination.coerceAtLeast(1e-6) else declination.coerceAtMost(-1e-6)
    return degrees(atan(-cos(radians(lonDeg - sun.lon)) / denominator))
}

fun nightPolygon(sun: SubSolar, stepDeg: Double = 2.0): List<LatLon> {
    require(stepDeg.isFinite() && stepDeg > 0)
    val darkPole = if (sun.lat > 0) -90.0 else 90.0
    return buildList {
        var lon = -180.0
        while (lon < 180) {
            add(LatLon(terminatorLatitude(lon, sun), lon))
            val next = lon + stepDeg
            require(next > lon)
            lon = next
        }
        add(LatLon(terminatorLatitude(180.0, sun), 180.0))
        add(LatLon(darkPole, 180.0))
        add(LatLon(darkPole, -180.0))
        add(first())
    }
}

fun formatDistance(km: Double, miles: Boolean = true): String =
    String.format(Locale.US, "%,.0f %s", if (miles) km / 1.609344 else km, if (miles) "mi" else "km")
