// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/**
 * Maidenhead locator from WGS84 degrees. Three pairs (FN31pr) is enough for a station.
 * Longitude is east-positive. This does not guess a grid from a callsign.
 */
fun maidenhead(latDeg: Double, lonDeg: Double): String {
    require(latDeg in -90.0..90.0) { "latitude out of range" }
    require(lonDeg in -180.0..180.0) { "longitude out of range" }
    var lon = lonDeg + 180.0
    var lat = latDeg + 90.0
    val fieldLon = (lon / 20.0).toInt().coerceIn(0, 17)
    val fieldLat = (lat / 10.0).toInt().coerceIn(0, 17)
    lon %= 20.0
    lat %= 10.0
    val squareLon = (lon / 2.0).toInt().coerceIn(0, 9)
    val squareLat = lat.toInt().coerceIn(0, 9)
    lon = (lon % 2.0) * 12.0
    lat = (lat % 1.0) * 24.0
    val subLon = lon.toInt().coerceIn(0, 23)
    val subLat = lat.toInt().coerceIn(0, 23)
    return buildString {
        append('A' + fieldLon)
        append('A' + fieldLat)
        append('0' + squareLon)
        append('0' + squareLat)
        append('a' + subLon)
        append('a' + subLat)
    }
}
