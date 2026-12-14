// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** Collects overlapping 12 kHz windows using the wall-clock receipt time of each packet. */
class Ft8SlotCollector(
    private val periodMs: Long = 15_000L,
    private val windowSamples: Int = 216_000,
    private val leadSamples: Int = 12_000,
) {
    data class Capture(val utcStartMs: Long, val pcm: ShortArray)

    private data class Pending(val utcStartMs: Long, val start: Long, val end: Long)

    private companion object {
        const val ACQUIRE_MS = 500L
        const val SAMPLES_PER_MS = 12
    }

    private val history = ShortArray(windowSamples + ACQUIRE_MS.toInt() * SAMPLES_PER_MS)
    private val pending = mutableListOf<Pending>()
    private var total = 0L
    private var lastBoundary = Long.MIN_VALUE

    fun reset() {
        pending.clear()
        total = 0
        lastBoundary = Long.MIN_VALUE
    }

    fun push(
        packet: ShortArray,
        receivedAtMs: Long,
        onBoundary: (Long) -> Unit = {},
    ): List<Capture> {
        val elapsedMs = Math.floorMod(receivedAtMs, periodMs)
        val boundary = receivedAtMs - elapsedMs
        val afterPacket = total + packet.size
        if (elapsedMs < ACQUIRE_MS && boundary > lastBoundary) {
            val boundarySample = (afterPacket - elapsedMs * SAMPLES_PER_MS).coerceAtLeast(0)
            val start = boundarySample - leadSamples
            pending += Pending(boundary, start, start + windowSamples)
            pending.sortBy { it.end }
            lastBoundary = boundary
            onBoundary(boundary)
        }

        var copied = 0
        val captures = mutableListOf<Capture>()
        while (copied < packet.size || pending.firstOrNull()?.let { it.end <= total } == true) {
            val next = pending.firstOrNull()
            if (next != null && next.end <= total) {
                pending.removeAt(0)
                val pcm = ShortArray(windowSamples)
                // Missing lead-in immediately after a reset stays silent.
                val start = maxOf(next.start, 0L, total - history.size)
                if (start < next.end) {
                    val index = (start % history.size).toInt()
                    val length = (next.end - start).toInt()
                    val first = minOf(length, history.size - index)
                    val dest = (start - next.start).toInt()
                    history.copyInto(pcm, dest, index, index + first)
                    history.copyInto(pcm, dest + first, 0, length - first)
                }
                captures += Capture(next.utcStartMs, pcm)
            } else {
                val index = (total % history.size).toInt()
                val end = minOf(afterPacket, next?.end ?: afterPacket)
                val length = minOf(end - total, (history.size - index).toLong()).toInt()
                packet.copyInto(history, index, copied, copied + length)
                total += length
                copied += length
            }
        }
        return captures
    }
}
