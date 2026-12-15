// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import com.drummonds.qso2go.HeardDecode
import com.drummonds.qso2go.adifDisplayMode
import com.drummonds.qso2go.splitAdifRecords
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class GridStatus { QTH, CQ, CQDX, QRZ, QSX, QSO, QSL }

object GridTrackerColors {
    const val QSO = 0xFFEEEE00L
    const val QSL = 0xFFEE0000L
    const val QSX = 0xFF1111EEL
    const val CQ = 0xFF00FF00L
    const val CQDX = 0xFF00FFFFL
    const val QRZ = 0xFFFFFF00L
    const val QTH = 0xFFFFA600L
    const val GRID_ALPHA = 0x88

    fun forStatus(s: GridStatus): Long = when (s) {
        GridStatus.QSO -> QSO
        GridStatus.QSL -> QSL
        GridStatus.QSX -> QSX
        GridStatus.CQ -> CQ
        GridStatus.CQDX -> CQDX
        GridStatus.QRZ -> QRZ
        GridStatus.QTH -> QTH
    }

    val band: Map<String, Long> = mapOf(
        "160m" to 0xFFFF8C00L, "80m" to 0xFFE550E5L, "60m" to 0xFF99CCFFL,
        "40m" to 0xFF00FFFFL, "30m" to 0xFF62FF62L, "20m" to 0xFFFFC40CL,
        "17m" to 0xFFF2F261L, "15m" to 0xFF8080FFL, "12m" to 0xFFDF4343L,
        "11m" to 0xFF00FF00L, "10m" to 0xFFFF69B4L, "6m" to 0xFFC0C0C0L,
        "2m" to 0xFFFF1493L, "70cm" to 0xFF999900L,
    )
}

enum class MapView { LIVE, LOGBOOK, BOTH }

data class MapFilter(val band: String? = null, val mode: String? = null, val view: MapView = MapView.BOTH)

data class LogQso(
    val call: String,
    val grid: String?,
    val band: String?,
    val mode: String?,
    val date: String?,
    val time: String?,
    val confirmed: Boolean,
    val lotw: Boolean,
)

fun parseAdifFields(record: String): Map<String, String> = buildMap {
    var at = 0
    while (at < record.length) {
        val start = record.indexOf('<', at)
        if (start < 0) break
        val end = record.indexOf('>', start + 1)
        if (end < 0) break
        at = end + 1
        val header = record.substring(start + 1, end).split(':')
        if (header.size !in 2..3) continue
        val length = header[1].trim().toIntOrNull() ?: continue
        if (length < 0 || length > record.length - at) break
        put(header[0].trim().uppercase(), record.substring(at, at + length))
        at += length
    }
}

private fun grid4(grid: String?): String? =
    grid?.trim()?.take(4)?.uppercase()?.takeIf { it.length == 4 && gridBounds(it) != null }

private fun plottableGrid(grid: String?): String? {
    val locator = grid?.trim()?.uppercase() ?: return null
    val bounds = gridBounds(locator) ?: return null
    return locator.takeIf { it != "RR73" && abs(bounds.center.lat) <= Mercator.MAX_LAT }
}

private fun normalizedCall(call: String): String = call.trim().removeSurrounding("<", ">").uppercase()

private fun String?.isConfirmed() = this?.trim()?.uppercase() in setOf("Y", "V")

fun logQsosFromAdif(stored: String): List<LogQso> = splitAdifRecords(stored).mapNotNull { record ->
    val fields = parseAdifFields(record)
    val call = fields["CALL"]?.let(::normalizedCall)?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
    val lotw = fields["LOTW_QSL_RCVD"].isConfirmed()
    LogQso(
        call, grid4(fields["GRIDSQUARE"]), fields["BAND"]?.trim(), adifDisplayMode(fields),
        fields["QSO_DATE"]?.trim(), fields["TIME_ON"]?.trim(), fields["QSL_RCVD"].isConfirmed() || lotw, lotw,
    )
}

data class MapStation(
    val call: String,
    val grid: String?,
    val position: LatLon,
    val fromDxcc: Boolean,
    val dxccName: String?,
    val band: String?,
    val mode: String?,
    val text: String,
    val report: String?,
    val utc: String,
    val utcDate: String?,
    val epochMillis: Long?,
    val isCq: Boolean,
    val isCqDx: Boolean,
    val callingMe: Boolean,
    val workingCall: String?,
    val ageSeconds: Long?,
)

data class GridEntry(
    val call: String,
    val band: String?,
    val mode: String?,
    val lastHeardUtc: String?,
    val utcDate: String?,
    val ageSeconds: Long?,
    val worked: Boolean,
    val confirmed: Boolean,
    val live: Boolean,
    val station: MapStation?,
)

data class GridCell(
    val grid4: String,
    val liveStatus: GridStatus?,
    val logStatus: GridStatus?,
    val liveAgeSeconds: Long?,
    val calls: List<String>,
)

data class MapStats(
    val heardGrids: Int,
    val workedGrids: Int,
    val confirmedGrids: Int,
    val neededGrids: Int,
    val stations: Int,
    val dxccHeard: Int,
)

data class GridMapState(
    val cells: Map<String, GridCell>,
    val stations: List<MapStation>,
    val stats: MapStats,
    val myGrid: String?,
    val myPosition: LatLon?,
    val logByGrid: Map<String, List<LogQso>> = emptyMap(),
)

fun gridEntries(state: GridMapState, grid4: String): List<GridEntry> {
    val grid = grid4(grid4) ?: return emptyList()
    val logged = state.logByGrid[grid].orEmpty().groupBy { it.call }.toMutableMap()
    return buildList {
        // The model already orders visible stations by most recent decode.
        for (station in state.stations) {
            if (grid4(station.grid) != grid) continue
            val contacts = logged.remove(station.call).orEmpty()
            add(GridEntry(
                station.call, station.band, station.mode, station.utc, station.utcDate,
                station.ageSeconds, contacts.isNotEmpty(), contacts.any(LogQso::confirmed), true, station,
            ))
        }
        for ((call, contacts) in logged) {
            val latest = contacts.maxWith(compareBy<LogQso> { it.date }.thenBy { it.time })
            add(GridEntry(
                call, latest.band, latest.mode, null, latest.date, null,
                true, contacts.any(LogQso::confirmed), false, null,
            ))
        }
    }
}

fun decodeEpochMillis(d: HeardDecode): Long? {
    val date = d.utcDate ?: return null
    return try {
        LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE).atTime(LocalTime.parse(d.utc))
            .toInstant(ZoneOffset.UTC).toEpochMilli()
    } catch (_: DateTimeException) {
        null
    }
}

private data class TimedDecode(val row: HeardDecode, val call: String, val epoch: Long?)

private val messageWords = Regex("\\s+")
private val messageCall = Regex("[A-Z0-9/]+")

private fun livePriority(station: MapStation): Int = when {
    station.callingMe -> 3
    station.isCqDx -> 2
    station.isCq -> 1
    else -> 0
}

private val liveStatuses = listOf(GridStatus.QSX, GridStatus.CQ, GridStatus.CQDX, GridStatus.QRZ)

/**
 * Ages are elapsed seconds for the renderer to compare with [decaySeconds].
 * A null age represents a fully faded decode with no known UTC date.
 */
fun buildGridMap(
    heard: List<HeardDecode>,
    adif: String,
    myGrid: String?,
    myCall: String,
    filter: MapFilter,
    nowMillis: Long,
    cty: CtyDat?,
    decaySeconds: Long = 300,
    liveWindowSeconds: Long = 3600,
): GridMapState {
    require(decaySeconds >= 0 && liveWindowSeconds >= 0)
    fun matches(band: String?, mode: String?) =
        (filter.band == null || filter.band.equals(band, ignoreCase = true)) &&
            (filter.mode == null || filter.mode.equals(mode, ignoreCase = true))

    val log = logQsosFromAdif(adif).filter { matches(it.band, it.mode) }
    val logGridsByCall = log.mapNotNull { qso ->
        plottableGrid(qso.grid)?.let { qso.call to it }
    }.toMap()
    val ownCall = normalizedCall(myCall)
    val ownGrid = myGrid?.trim()?.uppercase()?.takeIf { gridBounds(it) != null }
    val liveWindowMillis = TimeUnit.SECONDS.toMillis(liveWindowSeconds)

    val stations = heard.mapNotNull { row ->
        val call = row.callsign?.let(::normalizedCall)?.takeIf(String::isNotEmpty)
        if (call == null || !matches(row.band, row.mode)) null else TimedDecode(row, call, decodeEpochMillis(row))
    }.sortedWith(compareByDescending<TimedDecode> { it.epoch }.thenByDescending { it.row.utc })
        .groupBy { it.call }.values.mapNotNull { rows ->
            val (row, call, epoch) = rows.first()
            val elapsedMillis = epoch?.let { (nowMillis - it).coerceAtLeast(0) }
            if (elapsedMillis != null && elapsedMillis > liveWindowMillis) return@mapNotNull null
            val grid = rows.firstNotNullOfOrNull { plottableGrid(it.row.grid) } ?: logGridsByCall[call]
            val gridPosition = grid?.let(::gridCenter)
            val dxcc = cty?.lookup(call)
            val position = gridPosition ?: dxcc?.let { LatLon(it.lat, it.lon) } ?: return@mapNotNull null
            val message = row.text.trim().uppercase()
            val cq = message.startsWith("CQ ")
            val words = message.split(messageWords, limit = 3)
            val first = normalizedCall(words.first())
            val workingCall = first.takeIf {
                !cq && words.getOrNull(1)?.let(::normalizedCall) == call &&
                    messageCall.matches(it) && it.any(Char::isDigit) && it.any(Char::isLetter)
            }
            MapStation(
                call, grid, position, gridPosition == null, dxcc?.entity?.name, row.band, row.mode,
                row.text, row.report, row.utc, row.utcDate, epoch, cq, message.startsWith("CQ DX "),
                ownCall.isNotEmpty() && first == ownCall && call != ownCall, workingCall, elapsedMillis?.div(1000),
            )
        }

    val liveGrids = stations.mapNotNull { station ->
        grid4(station.grid)?.let { it to station }
    }.groupBy({ it.first }, { it.second })
    val logGrids = log.mapNotNull { qso ->
        qso.grid?.let { it to qso }
    }.groupBy({ it.first }, { it.second })
    val stats = MapStats(
        liveGrids.size, logGrids.size, logGrids.values.count { it.any(LogQso::confirmed) },
        liveGrids.keys.count { it !in logGrids }, stations.size, stations.mapNotNull(MapStation::dxccName).toSet().size,
    )

    val drawnLiveGrids = if (filter.view == MapView.LOGBOOK) emptyMap() else liveGrids
    val drawnLogGrids = if (filter.view == MapView.LIVE) emptyMap() else logGrids
    val drawnStations = if (filter.view == MapView.LOGBOOK) emptyList() else stations
    val homeCell = grid4(ownGrid)?.takeIf { filter.view != MapView.LOGBOOK }

    val cells = (drawnLiveGrids.keys + drawnLogGrids.keys + listOfNotNull(homeCell)).associateWith { grid ->
        val live = drawnLiveGrids[grid].orEmpty()
        val logged = drawnLogGrids[grid]
        val liveStatus = live.maxOfOrNull(::livePriority)?.let { liveStatuses[it] }
            ?: GridStatus.QTH.takeIf { grid == homeCell }
        val logStatus = logged?.let { if (it.any(LogQso::confirmed)) GridStatus.QSL else GridStatus.QSO }
        GridCell(grid, liveStatus, logStatus, live.firstOrNull()?.ageSeconds, live.map(MapStation::call))
    }
    return GridMapState(cells, drawnStations, stats, ownGrid, ownGrid?.let(::gridCenter), drawnLogGrids)
}
