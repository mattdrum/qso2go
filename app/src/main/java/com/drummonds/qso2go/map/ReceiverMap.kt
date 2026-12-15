// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.drummonds.qso2go.R
import com.drummonds.qso2go.distanceKm
import kotlin.math.floor
import kotlin.math.roundToInt

data class ReceiverDot(
    val host: String,
    val name: String,
    val position: LatLon,
    val users: Int,
    val usersMax: Int,
)

fun hitTestReceiver(
    dots: List<ReceiverDot>,
    camera: MapCamera,
    w: Float,
    h: Float,
    px: Float,
    py: Float,
    radiusPx: Float,
): ReceiverDot? {
    var nearest: ReceiverDot? = null
    var best = radiusPx * radiusPx
    for (dot in dots) {
        val (x, y) = camera.toScreen(dot.position.lat, dot.position.lon, w, h)
        val worldDx = (x - px) / camera.worldPx
        val dx = ((worldDx - floor(worldDx + 0.5)) * camera.worldPx).toFloat()
        val dy = y - py
        val squared = dx * dx + dy * dy
        if (squared <= best && (nearest == null || squared < best)) {
            nearest = dot
            best = squared
        }
    }
    return nearest
}

@Composable
fun ReceiverMap(
    receivers: List<ReceiverDot>,
    myPosition: LatLon?,
    selectedHost: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val paths = remember(context) {
        val levels = BasemapLevels(MapAssets.basemap(context))
        BasemapLod.entries.associateWith { lod ->
            lazy { levels.layersFor(lod).associate { it.name.removeSuffix("_coarse") to layerPath(it) } }
        }
    }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var camera by remember(myPosition) {
        mutableStateOf(myPosition?.let { MapCamera.centeredOn(it, 1.0) } ?: MapCamera(0.5, 0.5, 1.0))
    }
    val currentSelect by rememberUpdatedState(onSelect)
    val selected = receivers.firstOrNull { it.host == selectedHost }
    val description = stringResource(R.string.rp_map_description, receivers.size)
    fun zoom(factor: Double) {
        val w = viewport.width.toFloat()
        val h = viewport.height.toFloat()
        camera = camera.clamp(w, h).zoomBy(factor, w / 2, h / 2, w, h)
    }

    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { viewport = it }
                    .semantics { contentDescription = description }
                    .pointerInput(myPosition) {
                        detectTransformGestures { focus, pan, scale, _ ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            camera = camera.clamp(w, h).zoomBy(scale.toDouble(), focus.x, focus.y, w, h)
                                .panBy(pan.x, pan.y).clamp(w, h)
                        }
                    }
                    .pointerInput(receivers, myPosition) {
                        detectTapGestures { point ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            hitTestReceiver(receivers, camera.clamp(w, h), w, h, point.x, point.y, 24.dp.toPx())
                                ?.let { currentSelect(it.host) }
                        }
                    },
            ) {
                val view = camera.clamp(size.width, size.height)
                val layers = paths.getValue(lodFor(view.worldPx)).value
                val hairline = Stroke(0f)
                drawRect(Ocean)
                drawWorlds(Viewport(view, size)) {
                    layers["land"]?.let {
                        drawPath(it, Land)
                        drawPath(it, Borders, style = hairline)
                    }
                    layers["states"]?.let { drawPath(it, StateLines, style = hairline) }
                    layers["lakes"]?.let { drawPath(it, Ocean) }
                }

                // Show both halves of a marker straddling the world seam.
                fun marker(position: LatLon, draw: (Offset) -> Unit) {
                    val (x, y) = view.toScreen(position.lat, position.lon, size.width, size.height)
                    val margin = 12.dp.toPx()
                    if (y !in -margin..size.height + margin) return
                    for (copy in -1..1) {
                        val cx = x + copy * view.worldPx.toFloat()
                        if (cx in -margin..size.width + margin) draw(Offset(cx, y))
                    }
                }
                for (dot in receivers) {
                    if (dot == selected) continue
                    marker(dot.position) {
                        drawCircle(Ocean, 4.dp.toPx(), it)
                        drawCircle(Color(0xFFFFC650), 3.dp.toPx(), it)
                    }
                }
                selected?.let { dot ->
                    marker(dot.position) {
                        drawCircle(Color.White, 9.dp.toPx(), it, style = Stroke(2.dp.toPx()))
                        drawCircle(Color(0xFFFFC650), 6.dp.toPx(), it)
                    }
                }
                myPosition?.let { position ->
                    marker(position) {
                        val arm = 7.dp.toPx()
                        drawLine(Color.Cyan, it - Offset(arm, 0f), it + Offset(arm, 0f), 3.dp.toPx())
                        drawLine(Color.Cyan, it - Offset(0f, arm), it + Offset(0f, arm), 3.dp.toPx())
                    }
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ZoomButton(stringResource(R.string.rp_plus), stringResource(R.string.rp_zoom_in)) { zoom(2.0) }
                ZoomButton(stringResource(R.string.rp_minus), stringResource(R.string.rp_zoom_out)) { zoom(0.5) }
            }
        }
        if (selected != null) {
            val users = stringResource(R.string.rp_row_users, selected.users, selected.usersMax)
            val km = myPosition?.let {
                distanceKm(it.lat, it.lon, selected.position.lat, selected.position.lon)
            }
            val details = if (km != null && km.isFinite()) {
                stringResource(R.string.rp_map_caption, users, stringResource(R.string.rp_row_distance, km.roundToInt()))
            } else users
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selected.name,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.rp_separator) + details,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun ZoomButton(label: String, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
    ) {
        Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.titleLarge) }
    }
}
