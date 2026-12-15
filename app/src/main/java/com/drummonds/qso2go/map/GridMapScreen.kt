// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drummonds.qso2go.HeardDecode
import com.drummonds.qso2go.R
import com.drummonds.qso2go.LayoutMode
import com.drummonds.qso2go.rememberLayoutMode
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val GridLabelsShown = SemanticsPropertyKey<Boolean>("GridLabelsShown")

internal val Ocean = Color(0xFF0A1622)
internal val Land = Color(0xFF2F3B46)
internal val Borders = Color(0xFF667685)
internal val StateLines = Color(0xFF46525E)
private val Panel = Color(0xE61A1F24)
private val Qth = Color(GridTrackerColors.QTH)
private val MapTouch = 48.dp
private const val DecaySeconds = 300L
private val UtcClock = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC)
private val MapText = TextStyle(
    color = Color(0xCCE8EEF2),
    fontFamily = FontFamily.Monospace,
    fontSize = 10.sp,
    shadow = Shadow(Color.Black, Offset(1f, 1f), 3f),
)
private val SquareText = TextStyle(
    color = Color(0x8CE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp,
)
private val FieldText = TextStyle(
    color = Color(0xB3E8EEF2), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
    fontWeight = FontWeight.Bold,
)
private val Legend = listOf(
    "QSO" to GridStatus.QSO, "QSL" to GridStatus.QSL, "QSX" to GridStatus.QSX,
    "CQ" to GridStatus.CQ, "CQ DX" to GridStatus.CQDX, "QRZ" to GridStatus.QRZ, "QTH" to GridStatus.QTH,
)

@Composable
fun GridMapScreen(
    heard: List<HeardDecode>,
    adif: String,
    myGrid: String?,
    myCall: String,
    modifier: Modifier = Modifier,
    nowMillis: () -> Long = { System.currentTimeMillis() },
    initialCamera: MapCamera? = null,
    initialFilter: MapFilter = MapFilter(),
    initialSelectedCall: String? = null,
    tickMillis: Long = 30_000,
    initialSelectedGrid: String? = null,
) {
    val context = LocalContext.current
    val basemap = remember(context) { MapAssets.basemap(context) }
    val cty = remember(context) { MapAssets.cty(context) }
    val basePaths = remember(basemap) {
        val levels = BasemapLevels(basemap)
        BasemapLod.entries.associateWith { lod ->
            lazy { levels.layersFor(lod).associate { it.name.removeSuffix("_coarse") to layerPath(it) } }
        }
    }
    val maidenheadPaths = remember {
        lazy { gridLinePath(20, 10) } to lazy { gridLinePath(2, 1) }
    }
    val markerPath = remember { Path() }
    val clock by rememberUpdatedState(nowMillis)
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(tickMillis) {
        while (true) {
            now = clock()
            delay(tickMillis.coerceAtLeast(1))
        }
    }

    var filter by remember { mutableStateOf(initialFilter) }
    var gridLines by remember { mutableStateOf(true) }
    var gridLabels by remember { mutableStateOf(false) }
    val showGridLabels = gridLines && gridLabels
    var grayline by remember { mutableStateOf(true) }
    var paths by remember { mutableStateOf(true) }
    var online by remember { mutableStateOf(false) }
    var selectedCall by remember { mutableStateOf(initialSelectedCall?.uppercase()) }
    val model = remember(heard, adif, myGrid, myCall, filter, now, cty) {
        buildGridMap(heard, adif, myGrid, myCall, filter, now, cty, decaySeconds = DecaySeconds)
    }
    val selected = remember(model, selectedCall) { model.stations.firstOrNull { it.call == selectedCall } }
    val currentModel by rememberUpdatedState(model)
    var selectedGrid by remember {
        mutableStateOf(initialSelectedGrid?.trim()?.uppercase()?.takeIf {
            it.length == 4 && gridBounds(it) != null
        })
    }
    val homeCell = model.myGrid?.take(4)
    val entries = remember(model, selectedGrid) { selectedGrid?.let { gridEntries(model, it) }.orEmpty() }
    val sheetGrid = selectedGrid?.takeIf { it in model.cells || it == homeCell || entries.isNotEmpty() }
    val gridOutline = remember(sheetGrid) {
        sheetGrid?.let(::gridBounds)?.let { bounds -> Path().apply { addRect(projectedBounds(bounds)) } }
    }
    val dial = remember(selected, heard) {
        selected?.let { station ->
            heard.firstOrNull {
                it.callsign?.trim()?.removeSurrounding("<", ">").equals(station.call, ignoreCase = true) &&
                    it.utc == station.utc && it.utcDate == station.utcDate &&
                    it.band == station.band && it.mode == station.mode && it.text == station.text
            }?.dialMhz
        }
    }
    val options = remember(heard, adif) {
        val log = logQsosFromAdif(adif)
        val bands = (heard.mapNotNull { it.band } + log.mapNotNull { it.band })
            .map { it.lowercase() }.filter { it.isNotBlank() }.distinct()
            .sortedByDescending { band ->
                when {
                    band.endsWith("cm") -> (band.removeSuffix("cm").toDoubleOrNull() ?: 0.0) / 100
                    band.endsWith("m") -> band.removeSuffix("m").toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }
            }
        val modes = (heard.mapNotNull { it.mode } + log.mapNotNull { it.mode })
            .map { it.uppercase() }.filter { it.isNotBlank() }.distinct().sorted()
        bands to modes
    }

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var cameraInput by remember { mutableStateOf(initialCamera ?: MapCamera(0.5, 0.5, 1.0)) }
    val w = viewport.width.toFloat()
    val h = viewport.height.toFloat()
    val camera = cameraInput.clamp(w, h)
    val night = remember(now, grayline) {
        if (grayline) {
            val polygon = nightPolygon(subSolarPoint(now), stepDeg = 0.5)
            projectedPath(polygon, close = true) to projectedPath(polygon.dropLast(3))
        } else null
    }
    val routes = remember(model, selected, paths) {
        if (paths) mapRoutes(model, selected) else emptyList()
    }
    val cells = remember(model, homeCell) {
        (model.cells.keys + listOfNotNull(homeCell)).mapNotNull { grid ->
            val bounds = gridBounds(grid) ?: return@mapNotNull null
            val cell = model.cells[grid]
            val isHome = grid == homeCell
            val live = if (isHome) GridStatus.QTH else cell?.liveStatus
            val log = cell?.logStatus?.takeUnless { isHome }
            ShadedCell(
                projectedBounds(bounds),
                live?.let { gridColor(it, if (isHome) 1f else ageFade(cell?.liveAgeSeconds)) },
                log?.let { gridColor(it) },
            )
        }
    }

    val tiles = remember(online, camera, viewport) {
        if (online) visibleTiles(camera, w, h) else emptyList()
    }
    val tileKeys = remember(tiles) { tiles.map { it.key }.distinct() }
    val version = remember(context, online) {
        if (online) {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        } else ""
    }
    var tileRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(tileKeys, version) {
        if (tileKeys.isEmpty()) return@LaunchedEffect
        // Wait for the visible tile set to settle during a gesture.
        delay(150)
        for (key in tileKeys) {
            if (OnlineTiles.cached(key) == null) launch {
                if (OnlineTiles.load(key, version) != null) tileRevision++
            }
        }
    }

    val measurer = rememberTextMeasurer(cacheSize = 256)
    val squareLabelSize = remember(measurer) { measurer.measure("AA00", SquareText, softWrap = false).size }
    val fieldLabelSize = remember(measurer) { measurer.measure("AA", FieldText, softWrap = false).size }
    val stats = model.stats
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val wide = rememberLayoutMode() == LayoutMode.Wide
        val details = Modifier.fillMaxWidth(if (wide) 0.52f else 1f).heightIn(max = maxHeight * 0.42f)
        Canvas(
            Modifier.fillMaxSize()
                .onSizeChanged { viewport = it }
                .semantics {
                    contentDescription = "Grid map, ${stats.stations} stations, ${stats.heardGrids} grids heard, ${stats.workedGrids} worked"
                    this[GridLabelsShown] = showGridLabels
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val width = size.width.toFloat()
                        val height = size.height.toFloat()
                        cameraInput = cameraInput.clamp(width, height)
                            .zoomBy(zoom.toDouble(), centroid.x, centroid.y, width, height)
                            .panBy(pan.x, pan.y).clamp(width, height)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { point ->
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            cameraInput = cameraInput.clamp(width, height)
                                .zoomBy(2.0, point.x, point.y, width, height)
                        },
                        onTap = { point ->
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            val tapCamera = cameraInput.clamp(width, height)
                            val state = currentModel
                            selectedCall = hitTestStation(
                                state.stations, tapCamera, width, height, point.x, point.y, 24.dp.toPx(),
                            )?.call
                            selectedGrid = if (selectedCall == null) {
                                val grid = gridOf(tapCamera.fromScreen(point.x, point.y, width, height), 4)
                                grid.takeIf { it in state.cells || it == state.myGrid?.take(4) }
                            } else null
                        },
                    )
                },
        ) {
            val drawCamera = cameraInput.clamp(size.width, size.height)
            val projection = Viewport(drawCamera, size)
            val levelPaths = basePaths.getValue(lodFor(drawCamera.worldPx)).value
            val hairline = Stroke(0f)
            drawRect(Ocean)
            drawWorlds(projection) {
                levelPaths["land"]?.let {
                    drawPath(it, Land)
                    drawPath(it, Borders, style = hairline)
                }
                levelPaths["states"]?.let { drawPath(it, StateLines, style = hairline) }
                levelPaths["lakes"]?.let { drawPath(it, Ocean) }
            }
            if (tiles.isNotEmpty()) {
                // Observe cache arrivals in the draw phase so the controls stay untouched.
                @Suppress("UNUSED_EXPRESSION")
                tileRevision
                drawTiles(tiles, projection)
            }
            drawWorlds(projection) {
                night?.let { (fill, edge) ->
                    drawPath(fill, Color.Black.copy(alpha = 0.25f))
                    drawPath(edge, Color(0x99FFD27F), style = hairline)
                }
            }
            drawCells(cells, projection, markerPath)
            if (gridLines) {
                drawMaidenhead(
                    projection, measurer, squareLabelSize, fieldLabelSize, maidenheadPaths,
                    labels = showGridLabels,
                )
            }
            drawWorlds(projection) {
                for (route in routes) {
                    drawPath(route.path, route.color, style = Stroke(route.width.dp.toPx() / projection.scale))
                }
            }
            if (gridOutline != null) {
                val outline = Stroke(2.dp.toPx() / projection.scale)
                drawWorlds(projection) { drawPath(gridOutline, Color.White, style = outline) }
            }
            drawStations(model, selected, myCall, projection, measurer, markerPath)
        }

        Column(Modifier.align(Alignment.TopCenter)) {
            Surface(color = Panel) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MapToggle(
                        stringResource(R.string.map_labels_toggle),
                        gridLabels,
                        description = stringResource(R.string.map_labels_toggle_description),
                        modifier = Modifier.heightIn(min = MapTouch),
                    ) { gridLabels = !gridLabels }
                    MapToggle("Grid", gridLines) { gridLines = !gridLines }
                    MapPicker("Band", filter.band, listOf(null) + options.first, { it ?: "Mixed" }) {
                        filter = filter.copy(band = it)
                    }
                    MapPicker("Mode", filter.mode, listOf(null) + options.second, { it ?: "Mixed" }) {
                        filter = filter.copy(mode = it)
                    }
                    MapPicker("View", filter.view, MapView.entries, {
                        when (it) {
                            MapView.LIVE -> "Live"
                            MapView.LOGBOOK -> "Logbook"
                            MapView.BOTH -> "Both"
                        }
                    }) { filter = filter.copy(view = it) }
                    MapToggle("Grayline", grayline) { grayline = !grayline }
                    MapToggle("Paths", paths) { paths = !paths }
                    MapToggle("Online", online) { online = !online }
                }
            }
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    MapButton("+", "Zoom in") { cameraInput = camera.zoomBy(2.0, w / 2, h / 2, w, h) }
                    MapButton("−", "Zoom out") { cameraInput = camera.zoomBy(0.5, w / 2, h / 2, w, h) }
                    MapButton("⌖", "Center on my grid", model.myPosition != null) {
                        model.myPosition?.let { cameraInput = MapCamera.centeredOn(it, camera.worldPx).clamp(w, h) }
                    }
                }
                if (model.myPosition == null) {
                    Surface(color = Panel, shape = RoundedCornerShape(6.dp)) {
                        Text("Set your grid in Settings to draw paths and distances", Modifier.padding(8.dp), fontSize = 12.sp)
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.End) {
            if (selected != null) {
                StationDetails(
                    selected, dial, model.myPosition, details,
                    backToGrid = sheetGrid != null,
                ) { selectedCall = null }
            } else if (sheetGrid != null) {
                GridDetails(
                    sheetGrid, entries, model.myPosition, details,
                    close = { selectedGrid = null },
                    select = { selectedCall = it.call },
                )
            }
            MapFooter(stats, now, online)
        }
    }
}

@Composable
private fun <T> MapPicker(
    label: String,
    value: T,
    choices: List<T>,
    name: (T) -> String,
    onChoice: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val caption = "$label · ${name(value)}"
    Box {
        FilterChip(
            selected = expanded,
            onClick = { expanded = true },
            label = { Text(caption, fontSize = 12.sp) },
            modifier = Modifier.heightIn(min = MapTouch).semantics { contentDescription = caption },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (choice in choices) {
                DropdownMenuItem(text = { Text(name(choice)) }, onClick = {
                    onChoice(choice)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun MapToggle(
    label: String,
    enabled: Boolean,
    description: String = label,
    modifier: Modifier = Modifier,
    toggle: () -> Unit,
) {
    FilterChip(
        selected = enabled, onClick = toggle, label = { Text(label, fontSize = 12.sp) },
        modifier = modifier.heightIn(min = MapTouch).semantics { contentDescription = description },
    )
}

@Composable
private fun MapButton(symbol: String, description: String, enabled: Boolean = true, click: () -> Unit) {
    Surface(
        onClick = click, enabled = enabled, color = Panel, shape = RoundedCornerShape(6.dp),
        modifier = Modifier.size(MapTouch).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, color = Color.White.copy(alpha = if (enabled) 1f else 0.38f), fontSize = 22.sp)
        }
    }
}

@Composable
private fun MapFooter(stats: MapStats, now: Long, attribution: Boolean) {
    Surface(color = Panel) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                "Heard ${stats.heardGrids} · Worked ${stats.workedGrids} · Confirmed ${stats.confirmedGrids} · " +
                    "Needed ${stats.neededGrids} · DXCC ${stats.dxccHeard} · ${stats.stations} stations",
                fontSize = 11.sp, lineHeight = 14.sp,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((label, status) in Legend) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Canvas(Modifier.size(8.dp)) { drawRect(Color(GridTrackerColors.forStatus(status))) }
                            Text(label, fontSize = 10.sp)
                        }
                    }
                }
                Text("UTC ${UtcClock.format(Instant.ofEpochMilli(now))}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            if (attribution) {
                Text("© OpenStreetMap contributors", Modifier.align(Alignment.End), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun GridDetails(
    grid: String,
    entries: List<GridEntry>,
    home: LatLon?,
    modifier: Modifier,
    close: () -> Unit,
    select: (MapStation) -> Unit,
) {
    val distance = home?.let { origin -> gridCenter(grid)?.let { distanceAndBearing(origin, it) } }
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(8.dp),
        color = Panel,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val count = entries.size
                Text(
                    "$grid · $count ${if (count == 1) "station" else "stations"}",
                    Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 18.sp,
                )
                TextButton(
                    onClick = close,
                    modifier = Modifier.heightIn(min = MapTouch).semantics { contentDescription = "Close grid details" },
                ) { Text("Close") }
            }
            if (distance != null) Text(distance, fontSize = 12.sp)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                for (entry in entries) {
                    val station = entry.station
                    val rowModifier = if (station != null) Modifier.heightIn(min = MapTouch).clickable { select(station) } else Modifier
                    Column(rowModifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(entry.call, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                            Text(listOfNotNull(entry.band, entry.mode).joinToString(" · "), fontSize = 12.sp)
                            Text(
                                when {
                                    entry.confirmed -> "Confirmed"
                                    entry.worked -> "Worked"
                                    else -> "Heard"
                                },
                                fontSize = 11.sp,
                            )
                        }
                        val time = if (entry.lastHeardUtc != null) {
                            listOfNotNull("last heard ${entry.lastHeardUtc.take(5)} UTC", ageLabel(entry.ageSeconds))
                                .joinToString(" · ")
                        } else {
                            entry.utcDate?.takeIf { it.length == 8 && it.all(Char::isDigit) }?.let {
                                "worked ${it.take(4)}-${it.substring(4, 6)}-${it.takeLast(2)}"
                            }
                        }
                        if (time != null) Text(time, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun ageLabel(ageSeconds: Long?): String? =
    ageSeconds?.let { if (it < 60) "$it sec ago" else "${it / 60} min ago" }

private fun distanceAndBearing(home: LatLon, destination: LatLon): String {
    val km = distanceKm(home, destination)
    val bearing = initialBearingDeg(home, destination).roundToInt() % 360
    return "${formatDistance(km)} / ${formatDistance(km, miles = false)} · $bearing°"
}

@Composable
private fun StationDetails(
    station: MapStation,
    dial: String?,
    home: LatLon?,
    modifier: Modifier,
    backToGrid: Boolean,
    close: () -> Unit,
) {
    Surface(
        modifier.fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(8.dp),
        color = Panel,
    ) {
        BoxWithConstraints {
            val twoColumns = maxWidth >= 320.dp
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(station.call, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                    TextButton(
                        onClick = close,
                        modifier = Modifier.heightIn(min = MapTouch).semantics {
                            contentDescription = if (backToGrid) "Back to grid details" else "Close station details"
                        },
                    ) { Text(if (backToGrid) "Back" else "Close") }
                }
                val location = if (station.fromDxcc) "≈ DXCC centre: ${station.dxccName ?: "Unknown"}"
                else listOfNotNull(station.grid, station.dxccName).joinToString(" · ")
                val frequency = "${station.band ?: "Band —"} · ${station.mode ?: "Mode —"} · " +
                    (dial?.let { "$it MHz" } ?: "Dial —")
                val report = station.report?.let { "Report in message: $it · SNR —" } ?: "SNR —"
                val distance = home?.let {
                    val approx = if (station.fromDxcc) "≈ " else ""
                    approx + distanceAndBearing(it, station.position)
                }
                val age = ageLabel(station.ageSeconds)
                val time = listOfNotNull("${station.utc} UTC", age).joinToString(" · ")
                val details = listOfNotNull(location, frequency, report, distance, time)
                if (twoColumns) {
                    for (row in details.chunked(2)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (value in row) {
                                Text(value, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                } else {
                    for (value in details) Text(value, fontSize = 12.sp, lineHeight = 16.sp)
                }
                Text(station.text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}

internal class Viewport(camera: MapCamera, size: Size) {
    val scale = camera.worldPx.toFloat()
    val originX = size.width / 2 - camera.centerX * camera.worldPx
    val originY = size.height / 2 - camera.centerY * camera.worldPx

    fun x(worldX: Double) = (originX + worldX * scale).toFloat()
    fun y(worldY: Double) = (originY + worldY * scale).toFloat()
    fun worldX(px: Float) = (px - originX) / scale
    fun worldY(py: Float) = (py - originY) / scale
}

internal inline fun DrawScope.drawWorlds(viewport: Viewport, draw: DrawScope.() -> Unit) {
    for (copy in -1..1) {
        val left = viewport.x(copy.toDouble())
        if (left >= size.width || left + viewport.scale <= 0f) continue
        withTransform({
            translate(left, viewport.y(0.0))
            scale(viewport.scale, viewport.scale, pivot = Offset.Zero)
        }, draw)
    }
}

internal fun layerPath(layer: BasemapLayer) = Path().apply {
    for (ring in layer.rings) {
        if (ring.size < 2) continue
        moveTo(Mercator.x(ring[0].toDouble()).toFloat(), Mercator.y(ring[1].toDouble()).toFloat())
        for (i in 2 until ring.size step 2) {
            lineTo(Mercator.x(ring[i].toDouble()).toFloat(), Mercator.y(ring[i + 1].toDouble()).toFloat())
        }
        if (layer.polygons) close()
    }
}

private fun projectedPath(points: List<LatLon>, close: Boolean = false) = Path().apply {
    for ((i, point) in points.withIndex()) {
        val x = Mercator.x(point.lon).toFloat()
        val y = Mercator.y(point.lat).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    if (close) close()
}

private fun projectedBounds(bounds: GridBounds) = Rect(
    Mercator.x(bounds.west).toFloat(), Mercator.y(bounds.north).toFloat(),
    Mercator.x(bounds.east).toFloat(), Mercator.y(bounds.south).toFloat(),
)

private fun ageFade(age: Long?, minimum: Float = 0.25f) =
    (1f - (age ?: DecaySeconds).toFloat() / DecaySeconds).coerceIn(minimum, 1f)

private fun gridColor(status: GridStatus, fade: Float = 1f) =
    Color(GridTrackerColors.forStatus(status)).copy(alpha = GridTrackerColors.GRID_ALPHA / 255f * fade)

private fun bandColor(station: MapStation) =
    GridTrackerColors.band[station.band?.lowercase()]?.let { Color(it) } ?: Color.White

private data class ShadedCell(val bounds: Rect, val live: Color?, val log: Color?)

private fun DrawScope.drawCells(cells: List<ShadedCell>, viewport: Viewport, triangle: Path) {
    val border = Stroke(1f)
    for ((bounds, live, log) in cells) {
        val top = viewport.y(bounds.top.toDouble())
        val bottom = viewport.y(bounds.bottom.toDouble())
        if (top >= size.height || bottom <= 0f || top >= bottom) continue
        for (copy in -1..1) {
            val left = viewport.x(bounds.left.toDouble() + copy)
            val right = viewport.x(bounds.right.toDouble() + copy)
            if (left >= size.width || right <= 0f) continue
            val corner = Offset(left, top)
            val extent = Size(right - left, bottom - top)
            if (live != null && log != null) {
                // The diagonal descends from northwest to southeast.
                triangle.rewind()
                triangle.moveTo(left, top)
                triangle.lineTo(right, top)
                triangle.lineTo(right, bottom)
                triangle.close()
                drawPath(triangle, live)
                triangle.rewind()
                triangle.moveTo(left, top)
                triangle.lineTo(right, bottom)
                triangle.lineTo(left, bottom)
                triangle.close()
                drawPath(triangle, log)
            } else {
                drawRect(live ?: log ?: continue, corner, extent)
            }
            drawRect(Color(0xA6000000), corner, extent, style = border)
        }
    }
}

private fun DrawScope.drawMaidenhead(
    viewport: Viewport,
    text: TextMeasurer,
    squareLabelSize: IntSize,
    fieldLabelSize: IntSize,
    linePaths: Pair<Lazy<Path>, Lazy<Path>>,
    labels: Boolean,
) {
    val squareWidth = viewport.scale / 180
    val fields = linePaths.first.value
    val squares = if (squareWidth >= 10f) linePaths.second.value else null
    val fieldStroke = Stroke(1f / viewport.scale)
    val squareStroke = Stroke(0f)
    drawWorlds(viewport) {
        drawPath(fields, Color(0x59B0BEC5), style = fieldStroke)
        if (squares != null) drawPath(squares, Color(0x26B0BEC5), style = squareStroke)
    }
    if (!labels) return

    val fieldWidth = viewport.scale / 18
    val south = Mercator.lat(viewport.worldY(size.height).coerceIn(0.0, 1.0))
    val north = Mercator.lat(viewport.worldY(0f).coerceIn(0.0, 1.0))

    fun fits(label: IntSize, width: Float, latStep: Int): Boolean {
        // Mercator rows get taller away from the equator.
        val nearestLatitude = 0.0.coerceIn(south, north)
        val rowSouth = floor(nearestLatitude / latStep) * latStep
        val height = viewport.scale * (Mercator.y(rowSouth) - Mercator.y(rowSouth + latStep))
        return label.width + 8 <= width && label.height + 4 <= height
    }

    val labelSquares = squareWidth >= 10f && fits(squareLabelSize, squareWidth, 1)
    val fieldStyle = when {
        labelSquares -> FieldText.copy(
            color = Color(0x1FE8EEF2),
            fontSize = (fieldWidth / 3f / 1.sp.toPx()).coerceAtMost(40f).sp,
        )
        fits(fieldLabelSize, fieldWidth, 10) -> FieldText
        else -> null
    }
    if (fieldStyle != null) drawGridLabels(viewport, text, 20, 10, fieldStyle, watermark = labelSquares)
    if (labelSquares) drawGridLabels(viewport, text, 2, 1, SquareText)
}

private fun gridLinePath(lonStep: Int, latStep: Int) = Path().apply {
    val columns = 360 / lonStep
    val field = lonStep == 20
    for (column in 0 until columns) {
        if (!field && column % 10 == 0) continue
        val x = column.toFloat() / columns
        moveTo(x, 0f)
        lineTo(x, 1f)
    }
    for (row in -90..90 step latStep) {
        if (!field && row % 10 == 0) continue
        val latitude = row.toDouble()
        if (latitude !in -Mercator.MAX_LAT..Mercator.MAX_LAT) continue
        val y = Mercator.y(latitude).toFloat()
        moveTo(0f, y)
        lineTo(1f, y)
    }
}

private fun DrawScope.drawGridLabels(
    viewport: Viewport,
    text: TextMeasurer,
    lonStep: Int,
    latStep: Int,
    labelStyle: TextStyle,
    watermark: Boolean = false,
) {
    val columns = 360 / lonStep
    val firstColumn = floor(viewport.worldX(0f) * columns).toInt()
    val lastColumn = ceil(viewport.worldX(size.width) * columns).toInt()
    val south = Mercator.lat(viewport.worldY(size.height).coerceIn(0.0, 1.0))
    val north = Mercator.lat(viewport.worldY(0f).coerceIn(0.0, 1.0))
    val firstRow = floor((south + 90) / latStep).toInt()
    val lastRow = ceil((north + 90) / latStep).toInt()
    val field = lonStep == 20
    val cellWidth = viewport.scale / columns
    for (row in firstRow until lastRow) {
        val rowSouth = row * latStep - 90.0
        val top = viewport.y(Mercator.y(rowSouth + latStep))
        val bottom = viewport.y(Mercator.y(rowSouth))
        val y = (top + bottom) / 2f
        for (col in firstColumn until lastColumn) {
            val x = viewport.x((col + 0.5) / columns)
            val longitude = (Math.floorMod(col, columns) + 0.5) * lonStep - 180
            val label = gridOf(LatLon(rowSouth + latStep / 2.0, longitude), if (field) 2 else 4)
            val layout = text.measure(label, labelStyle, softWrap = false)
            if (!watermark && (layout.size.width + 8 > cellWidth || layout.size.height + 4 > bottom - top)) continue
            drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
        }
    }
}

private data class MapRoute(val path: Path, val color: Color, val width: Int)

private fun routePath(a: LatLon, b: LatLon): Path {
    val segments = splitAtAntimeridian(greatCirclePoints(a, b))
    val path = Path()
    for ((i, segment) in segments.withIndex()) {
        val points = segment.toMutableList()
        val next = segments.getOrNull(i + 1)?.first()
        if (next != null) {
            val end = points.last()
            val edge = if (end.lon > 0) 180.0 else -180.0
            val nextLon = next.lon + 2 * edge
            val delta = nextLon - end.lon
            val fraction = if (delta == 0.0) 0.0 else (edge - end.lon) / delta
            points += LatLon(end.lat + (next.lat - end.lat) * fraction, edge)
        }
        if (i > 0) {
            val previous = segments[i - 1].last()
            val start = points.first()
            val edge = if (previous.lon > 0) -180.0 else 180.0
            val previousLon = previous.lon + 2 * edge
            val delta = previousLon - start.lon
            val fraction = if (delta == 0.0) 0.0 else (edge - start.lon) / delta
            points.add(0, LatLon(start.lat + (previous.lat - start.lat) * fraction, edge))
        }
        path.addPath(projectedPath(points))
    }
    return path
}

private fun mapRoutes(model: GridMapState, selected: MapStation?): List<MapRoute> = buildList {
    val stationsByCall = model.stations.associateBy { it.call }
    val drawnPairs = mutableSetOf<Pair<String, String>>()
    for (station in model.stations) {
        val other = stationsByCall[station.workingCall] ?: continue
        if (station == other) continue
        val pair = if (station.call < other.call) station.call to other.call else other.call to station.call
        if (drawnPairs.add(pair)) {
            add(MapRoute(routePath(station.position, other.position), Color(0x881111EE), 1))
        }
    }
    val home = model.myPosition ?: return@buildList
    for (station in model.stations.take(12)) {
        if (station == selected) continue
        add(MapRoute(routePath(home, station.position), bandColor(station).copy(alpha = 0.55f * ageFade(station.ageSeconds)), 1))
    }
    if (selected != null) {
        val color = if (selected.callingMe) Color(GridTrackerColors.QRZ) else bandColor(selected)
        add(MapRoute(routePath(home, selected.position), color, 2))
    }
}

private class LabelCollision(private val bucket: Float) {
    private val rows = mutableMapOf<Int, MutableList<Rect>>()

    fun reserve(rect: Rect): Boolean {
        val first = floor(rect.top / bucket).toInt()
        val last = floor(rect.bottom / bucket).toInt()
        for (row in first..last) {
            if (rows[row]?.any { it.overlaps(rect) } == true) return false
        }
        for (row in first..last) rows.getOrPut(row) { mutableListOf() }.add(rect)
        return true
    }
}

private fun DrawScope.drawStations(
    model: GridMapState,
    selected: MapStation?,
    myCall: String,
    viewport: Viewport,
    text: TextMeasurer,
    diamond: Path,
) {
    val labels = LabelCollision(16.dp.toPx())
    val dot = 2.dp.toPx()
    val visible = Rect(0f, 0f, size.width, size.height)
    val labelStyle = MapText.copy(fontSize = 11.sp)

    fun label(point: Offset, call: String, color: Color, bold: Boolean) {
        val layout = text.measure(
            call, labelStyle.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            softWrap = false,
        )
        val start = Offset(point.x + 7.dp.toPx(), point.y - layout.size.height / 2f)
        val rect = Rect(start, Size(layout.size.width.toFloat(), layout.size.height.toFloat()))
        if (visible.overlaps(rect) && labels.reserve(rect)) {
            drawText(layout, color = color, topLeft = start)
        }
    }

    fun positions(position: LatLon, draw: (Offset) -> Unit) {
        val y = viewport.y(Mercator.y(position.lat))
        if (y !in 0f..size.height) return
        for (copy in -1..1) {
            val x = viewport.x(Mercator.x(position.lon) + copy)
            if (x in 0f..size.width) draw(Offset(x, y))
        }
    }

    fun plot(station: MapStation) {
        positions(station.position) { point ->
            val band = bandColor(station)
            if (station.fromDxcc) {
                val r = 4.dp.toPx()
                diamond.rewind()
                diamond.moveTo(point.x, point.y - r)
                diamond.lineTo(point.x + r, point.y)
                diamond.lineTo(point.x, point.y + r)
                diamond.lineTo(point.x - r, point.y)
                diamond.close()
                drawPath(diamond, Color.Black, style = Stroke(3.dp.toPx()))
                drawPath(diamond, band, style = Stroke(1.25.dp.toPx()))
            } else {
                drawCircle(Color.Black, dot + 0.8.dp.toPx(), point)
                drawCircle(band, dot, point)
            }
            if (station == selected) {
                drawCircle(Color.White, 6.dp.toPx(), point, style = Stroke(1.dp.toPx()))
            }
            val color = when {
                station.callingMe -> Color(GridTrackerColors.QRZ)
                station.isCqDx -> Color(GridTrackerColors.CQDX)
                station.isCq -> Color(GridTrackerColors.CQ)
                else -> Color.White
            }
            label(point, station.call, color.copy(alpha = ageFade(station.ageSeconds, 0.35f)), station.isCq)
        }
    }

    model.myPosition?.let { home ->
        positions(home) { point ->
            drawCircle(Qth, 4.dp.toPx(), point)
            drawCircle(Color.White, 4.dp.toPx(), point, style = Stroke(1.dp.toPx()))
            if (myCall.isNotBlank()) label(point, myCall, Qth, bold = true)
        }
    }
    selected?.let { plot(it) }
    for (station in model.stations) if (station != selected) plot(station)
}

// Invert luma and retain a small amount of the original hue.
private val TileTint = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.02f, -0.28f, -0.04f, 0f, 100f,
    -0.08f, -0.18f, -0.04f, 0f, 106f,
    -0.08f, -0.28f, 0.06f, 0f, 114f,
    0f, 0f, 0f, 1f, 0f,
)))

private fun DrawScope.drawTiles(tiles: List<VisibleTile>, viewport: Viewport) {
    for (tile in tiles) {
        val image = OnlineTiles.cached(tile.key) ?: continue
        val step = tile.worldSize
        val left = viewport.x(tile.unwrappedX * step).roundToInt()
        val top = viewport.y(tile.key.y * step).roundToInt()
        val right = viewport.x((tile.unwrappedX + 1) * step).roundToInt()
        val bottom = viewport.y((tile.key.y + 1) * step).roundToInt()
        drawImage(image, dstOffset = IntOffset(left, top), dstSize = IntSize(right - left, bottom - top), colorFilter = TileTint)
    }
}
