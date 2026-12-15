// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class TickPlan(val ticks: IntProgression, val labelStepHz: Int)

/** All four edges are offsets from the dial in Hz. Only the inverse mapping clips. */
data class WaterfallViewport(val limitLo: Double, val limitHi: Double, val lo: Double, val hi: Double) {
    companion object {
        const val MIN_SPAN_HZ = 200.0
        fun full(limitLo: Double, limitHi: Double) = WaterfallViewport(limitLo, limitHi, limitLo, limitHi)
    }

    init {
        require(limitLo <= lo && lo < hi && hi <= limitHi)
    }

    val spanHz get() = hi - lo
    private val extent get() = limitHi - limitLo
    val zoomFactor get() = extent / spanHz
    val isZoomed get() = lo > limitLo || hi < limitHi

    fun hzToX(hz: Double, widthPx: Float) = ((hz - lo) / spanHz * widthPx).toFloat()

    fun xToHz(x: Float, widthPx: Float): Double =
        if (widthPx > 0f && x.isFinite()) (lo + x.toDouble() / widthPx * spanHz).coerceIn(lo, hi) else lo

    private fun boundedSpan(span: Double) = span.coerceIn(minOf(MIN_SPAN_HZ, extent), extent)

    private fun window(start: Double, span: Double): WaterfallViewport {
        if (span >= extent) return reset()
        val left = start.coerceIn(limitLo, limitHi - span)
        return copy(lo = left, hi = minOf(limitHi, left + span))
    }

    fun zoomBy(scale: Double, focalHz: Double): WaterfallViewport {
        if (scale <= 0 || scale.isNaN()) return this
        val span = boundedSpan(spanHz / scale)
        val anchor = focalHz.coerceIn(lo, hi)
        return window(anchor - (anchor - lo) * (span / spanHz), span)
    }

    /** Clamp once, after placing the old centroid frequency under the new centroid. */
    internal fun pinchBy(scale: Double, focalX: Float, dxPx: Float, widthPx: Float): WaterfallViewport {
        val span = boundedSpan(spanHz / scale)
        val anchor = xToHz(focalX - dxPx, widthPx)
        return window(anchor - focalX.toDouble() / widthPx * span, span)
    }

    fun panBy(dxPixels: Float, widthPx: Float) =
        if (widthPx > 0f && dxPixels.isFinite()) window(lo - dxPixels.toDouble() / widthPx * spanHz, spanHz)
        else this

    fun reset() = full(limitLo, limitHi)

    fun withLimits(newLo: Double, newHi: Double): WaterfallViewport {
        if (newLo == limitLo && newHi == limitHi) return this
        val next = full(newLo, newHi)
        return if (isZoomed) next.window(lo, next.boundedSpan(spanHz)) else next
    }

    /** Align ticks to dial-relative multiples, including to the left of zero on IQ. */
    fun tickPlan(widthPx: Float, density: Float = 1f): TickPlan {
        val dp = (widthPx / density).coerceAtLeast(1f)
        val steps = listOf(10, 20, 50, 100, 200, 500)
        val tick = steps.firstOrNull { it >= spanHz / 30 && it * dp / spanHz >= 6 } ?: 500
        // Skip minor ticks too if a wide IQ capture exceeds the available resolution.
        val stride = tick * ceil(6 * spanHz / (dp * tick)).toInt().coerceAtLeast(1)
        val minimum = maxOf(spanHz / 6, 48 * spanHz / dp)
        val label = steps.firstOrNull { it >= minimum && it % stride == 0 }
            ?: stride * ceil(minimum / stride).toInt().coerceAtLeast(1)
        val first = ceil(lo / stride).toInt() * stride
        return TickPlan(first..floor(hi).toInt() step stride, label)
    }

    fun rangeLabel(): String {
        fun khz(hz: Double) = (hz.roundToInt() / 1000.0).toString()
        return "${khz(lo)}–${khz(hi)} kHz"
    }

    fun formatSpanLabel() = "${rangeLabel()} · ${zoomFactor.roundToInt()}×"
}
