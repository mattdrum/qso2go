// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun waterfallPointer(
    viewport: WaterfallViewport,
    onViewportChange: (WaterfallViewport) -> Unit,
    onTapHz: (Double) -> Unit,
): Modifier {
    val slop = LocalViewConfiguration.current.touchSlop
    val latest by rememberUpdatedState(viewport)
    val change by rememberUpdatedState(onViewportChange)
    val tap by rememberUpdatedState(onTapHz)
    return Modifier.pointerInput(slop, viewport.limitLo, viewport.limitHi) {
        coroutineScope {
            val timeout = 300L
            val detector = WaterfallGestureDetector(slop, doubleTapMs = timeout)
            // Several events can arrive between compositions. Accumulate them locally.
            var observed = latest
            var window = observed
            fun applyActions(actions: List<WaterfallGestureAction>, width: Float) {
                if (width <= 0f) return
                val initial = window
                var dx = 0f
                for (action in actions) {
                    when (action) {
                        is WaterfallGestureAction.Tap -> tap(window.xToHz(action.x, width))
                        WaterfallGestureAction.DoubleTapReset -> window = window.reset()
                        is WaterfallGestureAction.Pan -> dx = action.dxPx
                        is WaterfallGestureAction.Zoom -> {
                            window = window.pinchBy(action.scale, action.focalX, dx, width)
                            dx = 0f
                        }
                    }
                }
                if (dx != 0f) window = window.panBy(dx, width)
                if (initial != window) change(window)
            }
            awaitPointerEventScope {
                while (true) {
                    val changes = awaitPointerEvent().changes
                    if (latest != observed) {
                        observed = latest
                        window = observed
                    }
                    detector.setZoomed(window.isZoomed)
                    val width = size.width.toFloat()
                    val samples = changes.map {
                        val kind = when {
                            it.isConsumed -> PointerSample.Kind.Cancel
                            !it.previousPressed -> PointerSample.Kind.Down
                            !it.pressed -> PointerSample.Kind.Up
                            else -> PointerSample.Kind.Move
                        }
                        PointerSample(it.id.value, it.position.x, it.position.y, it.uptimeMillis, kind)
                    }
                    val cancel = samples.firstOrNull { it.kind == PointerSample.Kind.Cancel }
                    if (cancel != null) {
                        detector.onPointer(cancel)
                        continue
                    }
                    var consume = detector.pinching || detector.dragging
                    for (down in samples.filter { it.kind == PointerSample.Kind.Down }) {
                        applyActions(detector.onPointer(down), width)
                    }
                    consume = consume || detector.pinching
                    val moves = samples.filter { it.kind == PointerSample.Kind.Move }
                    if (detector.pinching) applyActions(detector.movePair(moves), width)
                    else for (move in moves) applyActions(detector.onPointer(move), width)
                    for (up in samples.filter { it.kind == PointerSample.Kind.Up }) {
                        applyActions(detector.onPointer(up), width)
                        if (detector.hasPendingTap) launch {
                            delay(timeout)
                            applyActions(detector.poll(up.timeMs + timeout), width)
                        }
                    }
                    if (consume || detector.dragging) changes.forEach { it.consume() }
                }
            }
        }
    }
}
