// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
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
    showRxOffset: Boolean = true,
    txMarkerHz: Int? = null,
) {
    val image = remember(bitmap, tick) { bitmap.asImageBitmap() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val nightFilter = remember(night) {
        if (night) ColorFilter.tint(Color(0xFFB32020), BlendMode.Modulate) else null
    }
    val setOffset by rememberUpdatedState(onSetOffset)
    val currentTextCarrier by rememberUpdatedState(textCarrier)
    val listeningLabel = stringResource(if (listening) R.string.waterfall_listening else R.string.waterfall_not_listening)
    val description = stringResource(R.string.waterfall_description, WATERFALL_HZ, listeningLabel)
    val carrierHz = textCarrier?.carrierHz
    val rxLabel = when {
        carrierHz != null -> stringResource(R.string.waterfall_text_carrier, carrierHz.roundToInt())
        showRxOffset -> stringResource(R.string.waterfall_rx_offset, rxOffsetHz)
        else -> null
    }
    val down = stringResource(if (carrierHz != null) R.string.waterfall_move_carrier_down else R.string.waterfall_move_rx_down)
    val up = stringResource(if (carrierHz != null) R.string.waterfall_move_carrier_up else R.string.waterfall_move_rx_up)
    val scaleColor = if (night) Color(0xFFFFAAAA) else Color(0xFFC5D0D6)
    val scaleLabelColor = if (night) Color(0xFFC83A3A) else scaleColor
    val cursorColor = if (night) Color(0xFFFF8080) else Color(0xFF70E0FF)
    val txColor = MaterialTheme.colorScheme.error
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
                if (rxLabel != null) stateDescription = rxLabel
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
                } else if (showRxOffset) {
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
        val scaleTextSize = minOf(11.sp.toPx(), size.width / 22f)
        paint.textSize = scaleTextSize
        val textAscent = -paint.ascent()
        val textDescent = paint.descent()
        val scaleBaseline = size.height - textDescent - 2.dp.toPx()
        val scaleHeight = textAscent + textDescent + 8.dp.toPx()
        val showScale = size.height >= 2 * scaleHeight
        val scaleTop = if (showScale) size.height - scaleHeight else size.height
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

        if (showScale) {
            for (hz in 0..WATERFALL_HZ.toInt() step 100) {
                val x = xAt(hz).coerceAtMost(size.width - 1f)
                val major = hz % 500 == 0
                val tickLength = (if (major) 5 else 3).dp.toPx()
                drawLine(scaleColor, Offset(x, scaleTop), Offset(x, scaleTop + tickLength))
                if (major) label(hz.toString(), x, scaleBaseline, scaleLabelColor)
            }
        }

        val rxBaseline = scaleTop - textDescent - 4.dp.toPx()
        val showRxLabel = rxLabel != null && rxBaseline - textAscent >= 2.dp.toPx() &&
            paint.measureText(rxLabel) + 2.dp.toPx() <= size.width

        if (rxLabel != null) {
            val cursorX = if (textCarrier != null) {
                fun xHz(hz: Double) = size.width * (hz / WATERFALL_HZ).coerceIn(0.0, 1.0).toFloat()
                val left = xHz(textCarrier.carrierHz - textCarrier.halfBandwidthHz)
                val right = xHz(textCarrier.carrierHz + textCarrier.halfBandwidthHz)
                drawRect(cursorColor.copy(alpha = 0.23f), Offset(left, 0f), androidx.compose.ui.geometry.Size(right - left, scaleTop))
                xHz(textCarrier.trackedHz)
            } else {
                xAt(rxOffsetHz)
            }
            drawLine(cursorColor, Offset(cursorX, 0f), Offset(cursorX, scaleTop), 1.dp.toPx())
            if (showRxLabel) label(rxLabel, cursorX, rxBaseline, cursorColor)
        }

        val markerTick = 6.dp.toPx()
        val labelGap = 4.dp.toPx()
        var markerLabelBottom = if (showRxLabel) rxBaseline - textAscent - labelGap else scaleTop
        // TX is not built yet. Reserve a separate label lane above RX when supplied.
        if (txMarkerHz != null && txMarkerHz in 0..WATERFALL_HZ.toInt()) {
            val x = xAt(txMarkerHz).coerceAtMost(size.width - 1f)
            drawLine(txColor, Offset(x, 0f), Offset(x, scaleTop), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            val txLabel = "TX $txMarkerHz Hz"
            val baseline = markerLabelBottom - textDescent
            if (baseline - textAscent >= 1.dp.toPx() && paint.measureText(txLabel) <= size.width) {
                label(txLabel, x, baseline, txColor)
                markerLabelBottom = baseline - textAscent - labelGap
            }
        }
        val lanes = List(2) { mutableListOf<ClosedFloatingPointRange<Float>>() }
        for (marker in sortedMarkers) {
            if (marker.hz !in 0..WATERFALL_HZ.toInt()) continue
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RxFilterChip(selected: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.receive_rx_filter_description)
    val state = stringResource(if (selected) R.string.receive_rx_filter_on else R.string.receive_rx_filter_off)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
    ) {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = {
                Text(stringResource(R.string.receive_rx_filter), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            modifier = Modifier.widthIn(min = 48.dp).height(48.dp).semantics {
                contentDescription = description
                stateDescription = state
            },
        )
    }
}
