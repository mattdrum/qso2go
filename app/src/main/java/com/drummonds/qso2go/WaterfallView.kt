// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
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
    val showLabel: Boolean = true,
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
    viewport: WaterfallViewport? = null,
    onViewportChange: ((WaterfallViewport) -> Unit)? = null,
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
    val showLabel = textCarrier?.showLabel ?: true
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

    val pill = if (viewport != null && viewport.isZoomed)
        stringResource(R.string.waterfall_zoom_pill, viewport.rangeLabel(), viewport.zoomFactor.roundToInt())
    else null
    val zoomActions = if (viewport != null && onViewportChange != null) {
        val center = (viewport.lo + viewport.hi) / 2
        listOf(
            CustomAccessibilityAction(stringResource(R.string.waterfall_zoom_in)) {
                onViewportChange(viewport.zoomBy(2.0, center)); true
            },
            CustomAccessibilityAction(stringResource(R.string.waterfall_zoom_out)) {
                onViewportChange(viewport.zoomBy(0.5, center)); true
            },
            CustomAccessibilityAction(stringResource(R.string.waterfall_reset_zoom)) {
                onViewportChange(viewport.reset()); true
            },
        )
    } else emptyList()
    val gestures = if (viewport != null) {
        waterfallPointer(viewport, onViewportChange ?: {}) { hz ->
            val overlay = currentTextCarrier
            if (overlay != null) overlay.onSetCarrier(hz) else setOffset(snapRxOffset(hz.toFloat()))
        }
    } else {
        Modifier.pointerInput(Unit) {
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
    }
    Canvas(
        modifier.clipToBounds().background(Color.Black).then(gestures)
            .semantics {
                contentDescription = description
                if (pill != null) {
                    text = AnnotatedString(pill)
                    stateDescription = if (showLabel) "$rxLabel, $pill" else pill
                } else if (showLabel) stateDescription = rxLabel
                if (carrierHz != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        carrierHz.toFloat().coerceIn(0f, WATERFALL_HZ.toFloat()), 0f..WATERFALL_HZ.toFloat(),
                        steps = WATERFALL_HZ.toInt() / RX_STEP_HZ - 1,
                    )
                    setProgress { currentTextCarrier?.let { c -> c.onSetCarrier(it.toDouble()) }; true }
                    customActions = listOf(
                        CustomAccessibilityAction(down) { currentTextCarrier?.let { c -> c.onSetCarrier(carrierHz - 50.0) }; true },
                        CustomAccessibilityAction(up) { currentTextCarrier?.let { c -> c.onSetCarrier(carrierHz + 50.0) }; true },
                    ) + zoomActions
                } else {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        rxOffsetHz.toFloat(), MIN_RX_HZ.toFloat()..MAX_RX_HZ.toFloat(),
                        steps = (MAX_RX_HZ - MIN_RX_HZ) / RX_STEP_HZ - 1,
                    )
                    setProgress { changeOffset(it) }
                    customActions = listOf(
                        CustomAccessibilityAction(down) { changeOffset(rxOffsetHz - 50f) },
                        CustomAccessibilityAction(up) { changeOffset(rxOffsetHz + 50f) },
                    ) + zoomActions
                }
            },
    ) {
        if (size.width < 1f || size.height < 1f) return@Canvas
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val scaleTextSize = minOf(11.sp.toPx(), size.width / 22f)
        paint.textSize = scaleTextSize
        val textAscent = -paint.ascent()
        val textDescent = paint.descent()
        val scaleBaseline = size.height - textDescent - 2.dp.toPx()
        val scaleHeight = textAscent + textDescent + 8.dp.toPx()
        val showScale = size.height >= 2 * scaleHeight
        val scaleTop = if (showScale) size.height - scaleHeight else size.height
        if (viewport == null) {
            drawImage(image, dstSize = IntSize(size.width.roundToInt(), scaleTop.roundToInt()), colorFilter = nightFilter)
        } else {
            val start = viewport.hzToX(0.0, size.width)
            val end = viewport.hzToX(WATERFALL_HZ.toDouble(), size.width)
            withTransform({
                clipRect(0f, 0f, size.width, scaleTop)
                translate(left = start)
                scale((end - start) / image.width, scaleTop / image.height, Offset.Zero)
            }) { drawImage(image, colorFilter = nightFilter) }
        }

        fun xAt(hz: Int) = viewport?.hzToX(hz.toDouble(), size.width) ?: (size.width * hz / WATERFALL_HZ)
        fun visible(hz: Double) = viewport == null || hz in viewport.lo..viewport.hi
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

        if (showScale) {
            val plan = viewport?.tickPlan(size.width, density)
            var nextLabel = 0f
            for (hz in plan?.ticks ?: (0..WATERFALL_HZ.toInt() step 100)) {
                val x = xAt(hz).coerceAtMost(size.width - 1f)
                val major = hz % (plan?.labelStepHz ?: 500) == 0
                val tickLength = (if (major) 5 else 3).dp.toPx()
                drawLine(scaleColor, Offset(x, scaleTop), Offset(x, scaleTop + tickLength))
                if (major) {
                    val value = hz.toString()
                    val width = paint.measureText(value)
                    val left = (x - width / 2).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
                    if (plan == null || left >= nextLabel) {
                        label(value, x, scaleBaseline, scaleLabelColor)
                        nextLabel = left + width + 4.dp.toPx()
                    }
                }
            }
        }

        val rxBaseline = scaleTop - textDescent - 4.dp.toPx()
        val cursorVisible = visible(textCarrier?.trackedHz ?: rxOffsetHz.toDouble())
        val carrierVisible = carrierHz == null || visible(carrierHz)
        val showRxLabel = showLabel && cursorVisible && carrierVisible && rxBaseline - textAscent >= 2.dp.toPx() &&
            paint.measureText(rxLabel) + 2.dp.toPx() <= size.width

        val cursorX = if (textCarrier != null) {
            fun xHz(hz: Double) = viewport?.hzToX(hz, size.width)
                ?: size.width * (hz / WATERFALL_HZ).coerceIn(0.0, 1.0).toFloat()
            val left = xHz(textCarrier.carrierHz - textCarrier.halfBandwidthHz)
            val right = xHz(textCarrier.carrierHz + textCarrier.halfBandwidthHz)
            if (carrierVisible) {
                drawRect(cursorColor.copy(alpha = 0.23f), Offset(left, 0f), Size(right - left, scaleTop))
            }
            xHz(textCarrier.trackedHz)
        } else {
            xAt(rxOffsetHz)
        }
        if (cursorVisible) drawLine(cursorColor, Offset(cursorX, 0f), Offset(cursorX, scaleTop), 1.dp.toPx())
        val markerTick = 6.dp.toPx()
        val labelGap = 4.dp.toPx()
        val markerLabelBottom = if (showRxLabel) rxBaseline - textAscent - labelGap else scaleTop
        val lanes = List(2) { mutableListOf<ClosedFloatingPointRange<Float>>() }
        var labelX = cursorX
        if (pill != null) {
            val pad = 5.dp.toPx()
            val right = size.width - labelGap
            val left = right - paint.measureText(pill) - 2 * pad
            val bottom = labelGap + textAscent + textDescent + pad
            paint.style = Paint.Style.FILL
            paint.color = Color.Black.copy(alpha = 0.68f).toArgb()
            nativeCanvas.drawRoundRect(left, labelGap, right, bottom, bottom / 2, bottom / 2, paint)
            paint.color = scaleColor.toArgb()
            nativeCanvas.drawText(pill, left + pad, labelGap + pad / 2 + textAscent, paint)
            lanes[0].add(left..right)
            // In the compact strip the carrier label can share the pill's row.
            if (showRxLabel && rxBaseline - textAscent < bottom + labelGap) {
                labelX = minOf(cursorX, left - labelGap - paint.measureText(rxLabel) / 2)
            }
        }
        if (showRxLabel) label(rxLabel, labelX, rxBaseline, cursorColor)
        for (marker in sortedMarkers) {
            if (viewport == null && marker.hz !in 0..WATERFALL_HZ.toInt()) continue
            if (!visible(marker.hz.toDouble())) continue
            val x = xAt(marker.hz).coerceAtMost(size.width - 1f)
            val color = if (marker.highlight) highlightColor else scaleColor
            drawLine(color, Offset(x, 0f), Offset(x, minOf(markerTick, scaleTop)), 2.dp.toPx())
            if (marker.label.isBlank()) continue
            val width = paint.measureText(marker.label)
            if (width > size.width) continue
            val left = (x - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
            val lane = lanes.indexOfFirst { labels ->
                labels.none { left - labelGap < it.endInclusive && left + width + labelGap > it.start }
            }
            if (lane < 0) continue
            val baseline = markerTick + labelGap + textAscent + lane * (textAscent + textDescent + labelGap)
            if (baseline + textDescent > markerLabelBottom) continue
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
        label = { Text(stringResource(R.string.receive_rx_filter), fontSize = 12.sp) },
        modifier = Modifier.height(32.dp).semantics { contentDescription = description },
    )
}
