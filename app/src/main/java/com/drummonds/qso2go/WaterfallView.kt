// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private const val MIN_RX_HZ = 100
private const val MAX_RX_HZ = 2900
private const val RX_STEP_HZ = 10

private fun snapRxOffset(hz: Float): Int =
    ((hz / RX_STEP_HZ).roundToInt() * RX_STEP_HZ).coerceIn(MIN_RX_HZ, MAX_RX_HZ)

data class WaterfallMarker(val hz: Int, val label: String, val highlight: Boolean)

/** CW/PSK31 mode: taps tune the decoder carrier instead of the FT8/JS8 RX offset. */
data class TextCarrierOverlay(
    val carrierHz: Double,
    val trackedHz: Double,
    val halfBandwidthHz: Double,
    val onSetCarrier: (Double) -> Unit,
)

@Composable
fun WaterfallView(
    bitmap: Bitmap,
    tick: Int,
    rxOffsetHz: Int,
    markers: List<WaterfallMarker>,
    night: Boolean,
    listening: Boolean,
    onSetOffset: (Int) -> Unit,
    modifier: Modifier = Modifier,
    textCarrier: TextCarrierOverlay? = null,
) {
    val image = remember(bitmap, tick) { bitmap.asImageBitmap() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val nightFilter = remember(night) {
        if (night) ColorFilter.tint(Color(0xFFB32020), BlendMode.Modulate) else null
    }
    val setOffset by rememberUpdatedState(onSetOffset)
    val currentTextCarrier by rememberUpdatedState(textCarrier)
    val listeningLabel = stringResource(if (listening) R.string.waterfall_listening else R.string.waterfall_not_listening)
    val description = stringResource(R.string.waterfall_description, WATERFALL_HZ, rxOffsetHz, listeningLabel)
    val carrierHz = textCarrier?.carrierHz
    val rxLabel = if (carrierHz != null) stringResource(R.string.waterfall_text_carrier, carrierHz.roundToInt())
        else stringResource(R.string.waterfall_rx_offset, rxOffsetHz)
    val down = stringResource(if (carrierHz != null) R.string.waterfall_move_carrier_down else R.string.waterfall_move_rx_down)
    val up = stringResource(if (carrierHz != null) R.string.waterfall_move_carrier_up else R.string.waterfall_move_rx_up)
    val scaleColor = if (night) Color(0xFFFFAAAA) else Color(0xFFC5D0D6)
    val scaleLabelColor = if (night) Color(0xFFC83A3A) else scaleColor
    val cursorColor = if (night) Color(0xFFFF8080) else Color(0xFF70E0FF)
    val highlightColor = if (night) Color(0xFFFFB7B7) else Color(0xFFFFD166)
    val sortedMarkers = remember(markers) {
        markers.sortedWith(compareByDescending<WaterfallMarker> { it.highlight }.thenBy { it.hz })
    }

    fun changeOffset(hz: Float): Boolean {
        val snapped = snapRxOffset(hz)
        if (snapped == rxOffsetHz) return false
        setOffset(snapped)
        return true
    }

    Canvas(
        modifier.clipToBounds().background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures { point ->
                    if (size.width > 0) {
                        val overlay = currentTextCarrier
                        if (overlay != null) {
                            overlay.onSetCarrier(waterfallTapToHz(point.x, size.width.toFloat()))
                        } else {
                            val hz = (point.x / size.width * WATERFALL_HZ).roundToInt()
                            setOffset(snapRxOffset(hz.toFloat()))
                        }
                    }
                }
            }
            .semantics {
                contentDescription = description
                stateDescription = rxLabel
                if (carrierHz != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        carrierHz.toFloat().coerceIn(0f, WATERFALL_HZ.toFloat()), 0f..WATERFALL_HZ.toFloat(),
                        steps = WATERFALL_HZ.toInt() / RX_STEP_HZ - 1,
                    )
                    setProgress { currentTextCarrier?.let { c -> c.onSetCarrier(it.toDouble()) }; true }
                    customActions = listOf(
                        CustomAccessibilityAction(down) { currentTextCarrier?.let { c -> c.onSetCarrier(carrierHz - 50.0) }; true },
                        CustomAccessibilityAction(up) { currentTextCarrier?.let { c -> c.onSetCarrier(carrierHz + 50.0) }; true },
                    )
                } else {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        rxOffsetHz.toFloat(), MIN_RX_HZ.toFloat()..MAX_RX_HZ.toFloat(),
                        steps = (MAX_RX_HZ - MIN_RX_HZ) / RX_STEP_HZ - 1,
                    )
                    setProgress { changeOffset(it) }
                    customActions = listOf(
                        CustomAccessibilityAction(down) { changeOffset(rxOffsetHz - 50f) },
                        CustomAccessibilityAction(up) { changeOffset(rxOffsetHz + 50f) },
                    )
                }
            },
    ) {
        if (size.width < 1f || size.height < 1f) return@Canvas
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val scaleTextSize = minOf(11.sp.toPx(), size.width / 22f, size.height / 4f)
        val scaleTop = (size.height - scaleTextSize - 8.dp.toPx()).coerceAtLeast(1f)
        drawImage(image, dstSize = IntSize(size.width.roundToInt(), scaleTop.roundToInt()), colorFilter = nightFilter)

        fun xAt(hz: Int) = size.width * hz / WATERFALL_HZ
        fun label(text: String, center: Float, baseline: Float, color: Color) {
            val width = paint.measureText(text)
            val left = (center - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.dp.toPx()
            paint.color = android.graphics.Color.BLACK
            nativeCanvas.drawText(text, left, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.color = color.toArgb()
            nativeCanvas.drawText(text, left, baseline, paint)
        }

        paint.textSize = scaleTextSize
        for (hz in 0..WATERFALL_HZ.toInt() step 100) {
            val x = xAt(hz).coerceAtMost(size.width - 1f)
            val major = hz % 500 == 0
            val tickLength = (if (major) 5 else 3).dp.toPx()
            drawLine(scaleColor, Offset(x, scaleTop), Offset(x, scaleTop + tickLength))
            if (major) label(hz.toString(), x, size.height - 2.dp.toPx(), scaleLabelColor)
        }

        if (textCarrier != null) {
            fun xHz(hz: Double) = size.width * (hz / WATERFALL_HZ).coerceIn(0.0, 1.0).toFloat()
            val left = xHz(textCarrier.carrierHz - textCarrier.halfBandwidthHz)
            val right = xHz(textCarrier.carrierHz + textCarrier.halfBandwidthHz)
            drawRect(cursorColor.copy(alpha = 0.23f), Offset(left, 0f), androidx.compose.ui.geometry.Size(right - left, scaleTop))
            val tracked = xHz(textCarrier.trackedHz)
            drawLine(cursorColor, Offset(tracked, 0f), Offset(tracked, scaleTop), 1.dp.toPx())
            label(rxLabel, tracked, scaleTop - 4.dp.toPx(), cursorColor)
        } else {
            val rxX = xAt(rxOffsetHz)
            drawLine(cursorColor, Offset(rxX, 0f), Offset(rxX, scaleTop), 1.dp.toPx())
            label(rxLabel, rxX, scaleTop - 4.dp.toPx(), cursorColor)
        }

        val markerTick = 6.dp.toPx()
        val labelGap = 4.dp.toPx()
        val lanes = List(2) { mutableListOf<ClosedFloatingPointRange<Float>>() }
        for (marker in sortedMarkers) {
            if (marker.hz !in 0..WATERFALL_HZ.toInt()) continue
            val x = xAt(marker.hz).coerceAtMost(size.width - 1f)
            val color = if (marker.highlight) highlightColor else scaleColor
            drawLine(color, Offset(x, 0f), Offset(x, minOf(markerTick, scaleTop)), 2.dp.toPx())
            if (marker.label.isBlank()) continue
            val width = paint.measureText(marker.label)
            val left = (x - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
            val lane = lanes.indexOfFirst { labels ->
                labels.none { left - labelGap < it.endInclusive && left + width + labelGap > it.start }
            }
            if (lane < 0) continue
            val baseline = markerTick + (lane + 1) * (scaleTextSize + labelGap)
            if (baseline > scaleTop - scaleTextSize - labelGap) continue
            lanes[lane].add(left..(left + width))
            label(marker.label, x, baseline, color)
        }
    }
}

@Composable
internal fun RxFilterChip(selected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.receive_rx_filter_description)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(R.string.receive_rx_filter)) },
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
internal fun LandscapeReceiveHeader(
    settings: AppSettings,
    band: String,
    mode: String,
    dial: String,
    state: EarState,
    onNightToggle: () -> Unit,
    onSettings: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val nightDescription = stringResource(if (settings.nightMode) R.string.night_mode_on else R.string.night_mode_off)
    val buttonPadding = PaddingValues(horizontal = 8.dp)
    Row(
        Modifier.fillMaxWidth().background(colors.surface).statusBarsPadding().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (settings.callsign.isBlank()) stringResource(R.string.station_title)
            else stringResource(R.string.station_title_with_callsign, settings.callsign),
            Modifier.weight(1f), color = colors.primary,
            fontSize = 13.sp, fontFamily = FontFamily.Monospace,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.landscape_tuning, band, mode, dial),
            Modifier.weight(1.6f), fontSize = 13.sp, fontFamily = FontFamily.Monospace,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        UtcClock()
        Text(
            stringResource(when (state) {
                EarState.Listening -> R.string.landscape_listening
                EarState.Playing -> R.string.landscape_playing
                EarState.Idle -> R.string.landscape_idle
            }),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = when (state) {
                EarState.Listening -> if (LocalNight.current) colors.onSurface else Color(0xFF4CD964)
                EarState.Playing -> colors.primary
                EarState.Idle -> colors.onSurface
            },
            fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
        TextButton(
            onClick = onNightToggle,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = nightDescription },
            contentPadding = buttonPadding,
        ) {
            Text(stringResource(if (settings.nightMode) R.string.night_toggle_day else R.string.night_toggle_night), maxLines = 1)
        }
        TextButton(onClick = onSettings, modifier = Modifier.heightIn(min = 48.dp), contentPadding = buttonPadding) {
            Text(stringResource(R.string.settings_title), maxLines = 1)
        }
        if (state != EarState.Idle) {
            val stopDescription = stringResource(R.string.landscape_stop_receiving)
            TextButton(
                onClick = onStop,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = stopDescription },
                contentPadding = buttonPadding,
            ) {
                Text(stringResource(R.string.listening_stop), maxLines = 1)
            }
        }
    }
}
