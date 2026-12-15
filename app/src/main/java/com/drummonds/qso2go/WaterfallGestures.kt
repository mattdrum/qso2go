// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.abs
import kotlin.math.hypot

data class PointerSample(val id: Long, val x: Float, val y: Float, val timeMs: Long, val kind: Kind) {
    enum class Kind { Down, Move, Up, Cancel }
    fun distance(other: PointerSample) = hypot(x - other.x, y - other.y)
}

sealed interface WaterfallGestureAction {
    data class Tap(val x: Float) : WaterfallGestureAction
    object DoubleTapReset : WaterfallGestureAction
    data class Pan(val dxPx: Float) : WaterfallGestureAction
    data class Zoom(val scale: Double, val focalX: Float) : WaterfallGestureAction
}

class WaterfallGestureDetector(
    private val touchSlopPx: Float,
    private val tapTimeoutMs: Long = 300,
    private val doubleTapMs: Long = 300,
    private val doubleTapRadiusPx: Float = touchSlopPx * 4,
) {
    private val fingers = mutableMapOf<Long, PointerSample>()
    private var origin: PointerSample? = null
    private val pending = ArrayDeque<PointerSample>()
    private var canTap = false
    private var secondTap = false
    private var zoomed = false
    private enum class Motion { Waiting, Horizontal, Vertical, Pinch }
    private var motion = Motion.Waiting

    fun setZoomed(value: Boolean) { zoomed = value }

    fun poll(nowMs: Long): List<WaterfallGestureAction> = buildList {
        // Only the most recent tap can still become a reset.
        while (pending.isNotEmpty() && !(secondTap && pending.size == 1)) {
            if (nowMs - pending.first().timeMs < doubleTapMs) break
            add(WaterfallGestureAction.Tap(pending.removeFirst().x))
        }
    }

    fun onPointer(event: PointerSample): List<WaterfallGestureAction> {
        if (event.kind == PointerSample.Kind.Cancel) {
            fingers.clear()
            origin = null
            motion = Motion.Waiting
            pending.clear()
            secondTap = false
            return emptyList()
        }
        val actions = poll(event.timeMs).toMutableList()
        when (event.kind) {
            PointerSample.Kind.Down -> {
                if (fingers.size >= 2) return actions
                if (fingers.isEmpty()) {
                    origin = event
                    canTap = true
                    motion = Motion.Waiting
                    val first = pending.lastOrNull()
                    secondTap = first != null && zoomed && first.distance(event) <= doubleTapRadiusPx
                } else {
                    canTap = false
                    motion = Motion.Pinch
                    pending.clear()
                    secondTap = false
                }
                fingers[event.id] = event
            }
            PointerSample.Kind.Move, PointerSample.Kind.Up -> {
                val previous = fingers[event.id] ?: return actions
                val start = origin ?: return actions
                if (fingers.size == 2 && event.kind == PointerSample.Kind.Move) {
                    actions += movePair(listOf(event))
                } else if (motion != Motion.Pinch) {
                    fingers[event.id] = event
                    val waiting = motion == Motion.Waiting
                    val canStartDrag = canTap || event.kind == PointerSample.Kind.Move
                    if (waiting && canStartDrag && start.distance(event) >= touchSlopPx) {
                        motion = if (abs(event.x - start.x) > abs(event.y - start.y))
                            Motion.Horizontal else Motion.Vertical
                        pending.clear()
                        secondTap = false
                    }
                    if (motion == Motion.Horizontal) {
                        val dx = event.x - if (waiting) start.x else previous.x
                        if (dx != 0f) actions += WaterfallGestureAction.Pan(dx)
                    } else if (motion == Motion.Waiting && event.kind == PointerSample.Kind.Up) {
                        if (canTap && event.timeMs - start.timeMs <= tapTimeoutMs) {
                            when {
                                secondTap -> {
                                    pending.removeLast()
                                    actions += WaterfallGestureAction.DoubleTapReset
                                }
                                zoomed -> pending.addLast(event)
                                else -> actions += WaterfallGestureAction.Tap(event.x)
                            }
                        }
                        secondTap = false
                        actions += poll(event.timeMs)
                    }
                }
                if (event.kind == PointerSample.Kind.Up) {
                    fingers.remove(event.id)
                    // Rebase the remaining finger. It can pan again, but can never tap.
                    if (fingers.size == 1) {
                        origin = fingers.values.first()
                        motion = Motion.Waiting
                    }
                }
            }
            PointerSample.Kind.Cancel -> Unit
        }
        return actions
    }

    /** Apply simultaneous moves together so a two-finger translation cannot change scale. */
    internal fun movePair(moves: List<PointerSample>): List<WaterfallGestureAction> {
        val (a, b) = fingers.values.toList()
        val c = moves.firstOrNull { it.id == a.id } ?: a
        val d = moves.firstOrNull { it.id == b.id } ?: b
        fingers[a.id] = c
        fingers[b.id] = d
        val oldX = abs(a.x - b.x)
        val newX = abs(c.x - d.x)
        val horizontal = minOf(oldX, newX) >= 24f
        val before = if (horizontal) oldX else a.distance(b)
        val after = if (horizontal) newX else c.distance(d)
        val center = (c.x + d.x) / 2
        val dx = center - (a.x + b.x) / 2
        return buildList {
            if (dx != 0f) add(WaterfallGestureAction.Pan(dx))
            if (before > 0 && after > 0 && before != after)
                add(WaterfallGestureAction.Zoom(after.toDouble() / before, center))
        }
    }

    internal val hasPendingTap get() = pending.isNotEmpty()
    internal val pinching get() = fingers.size == 2
    internal val dragging get() = motion == Motion.Horizontal
}
