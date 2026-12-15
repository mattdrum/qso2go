// SPDX-License-Identifier: GPL-3.0-or-later AND 0BSD
// Based on the design of Robot36 (https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl), 0BSD:
// FM demodulation, sync-pulse grouping, VIS detection and the mode tables follow Robot36.
// Copyright 2024 Ahmet Inan <xdsopl@gmail.com> (Robot36); Kotlin implementation (c) QSO2Go contributors.
package com.drummonds.qso2go.sstv

import kotlin.math.*

/** Single-threaded streaming decoder. Feed mono signed 16-bit PCM at [sampleRate]. */
class SstvDecoder(val sampleRate: Int, private val listener: SstvListener) {
    init { require(sampleRate >= 8000) }
    private var fm = Demodulator(sampleRate)
    private val ms = fm.rate / 1000
    private fun samples(duration: Double) = (duration * ms).roundToInt()
    private val history = FloatArray(samples(7000.0))
    private var time = 0L
    private fun hz(t: Long) = history[(t % history.size).toInt()]
    private val window = samples(2.5) or 1
    private var sum = 0.0
    private var low = 0
    private val headerDelay = samples(SstvVis.LEADER_MS + SstvVis.FRAME_MS - 2)
    private var leaderDue = Long.MAX_VALUE
    private var headerDue = Long.MAX_VALUE
    private var mode: SstvModeSpec? = null
    private var scan: ScanLine? = null
    private var anchor = 0.0
    private var period = 0.0
    private var offset = 0.0
    private var deadline = Long.MAX_VALUE
    private var lastCarrier = 0L
    /** Consecutive scan periods delivered without a sync pulse (coasting through a fade or burst of QRM). */
    private var missed = 0
    private val pulses = Array(3) { LongArray(5) }
    private val offsets = Array(3) { DoubleArray(5) }

    val currentMode: SstvModeInfo? get() = mode?.info
    var linesReceived = 0
        private set
    /** Retained after image end until reset or the next acquisition. */
    val measuredLineSeconds: Double get() = period / fm.rate

    fun feed(pcm: ShortArray, n: Int = pcm.size) {
        require(n in 0..pcm.size)
        for (i in 0 until n) {
            val value = fm.push(pcm[i])
            if (!value.isNaN()) accept(value)
        }
    }

    private fun accept(value: Float) {
        time++
        if (value != 0f) lastCarrier = time
        history[(time % history.size).toInt()] = value
        sum += value.toDouble()
        if (time > window) sum -= hz(time - window)
        val mean = sum / window
        if (mean < 1275 || low > 0 && mean < 1350) {
            if (low < window * 12) low++
        } else if (low > 0) {
            val duration = low / ms
            low = 0
            if (duration in 2.5..25.0 && time > 2 * window) sync(duration)
        }
        // A scan pulse with 1900 Hz video before it can look like a break. Wait
        // for the second leader before reserving the VIS bit sampling window.
        if (time == leaderDue) {
            leaderDue = Long.MAX_VALUE
            val edge = time - samples(240.0)
            if (abs(average(edge + samples(5.0), samples(230.0)) - SstvVis.LEADER_HZ) < 50) {
                headerDue = edge + headerDelay
            }
        }
        if (time == headerDue) {
            headerDue = Long.MAX_VALUE
            header(time - headerDelay)
        }
        if (time >= deadline) timeout()
    }

    private fun sync(duration: Double) {
        var edge = time - window / 2
        // Estimate tuning error inside the pulse, clear of the porch transition.
        val error = average(edge - window - samples(.85), window) - SstvVis.SYNC_HZ
        if (abs(error) > 50) return
        // Refine the Schmitt trigger crossing with a shorter window. Martin's
        // .572 ms porch is shorter than the trigger filter.
        val half = samples(.25)
        edge -= samples(.65)
        while (edge + half < time && average(edge - half, 2 * half + 1) < 1350 + error) edge++
        val width = when {
            duration < 7 -> 5
            duration < 14.5 -> 9
            else -> 20
        }
        if (width != 5 && edge > samples(100.0) &&
            abs(average(edge - samples(90.0), samples(60.0)) - SstvVis.LEADER_HZ) < 50
        ) leaderDue = edge + samples(240.0)
        pulse(width, edge, error)
    }

    private fun average(start: Long, count: Int): Double {
        var total = 0.0
        for (i in 0 until count) total += hz(start + i)
        return total / count
    }

    private fun header(breakEnd: Long) {
        val bias = average(breakEnd + samples(5.0), samples(230.0)) - SstvVis.LEADER_HZ
        if (abs(bias) > 50) return
        var start = breakEnd + samples(240.0)
        val limit = breakEnd + samples(SstvVis.LEADER_MS + 5)
        while (start < limit && average(start - window / 2, window) > 1550 + bias) start++
        if (start == limit) return
        val tones = DoubleArray(SstvVis.BIT_COUNT) { bit ->
            average(start + samples(SstvVis.BIT_MS * bit + 8), samples(14.0)) - bias
        }
        val code = SstvVis.decode(tones) ?: return
        val next = SstvModes.byVis(code) ?: return
        // The stop bit runs directly into the first sync. Scottie's regular sync is mid-row.
        val first = start + (SstvVis.FRAME_MS + next.syncMs + next.firstOffsetMs) * ms
        begin(next, true, first, next.periodMs * ms, bias)
    }

    private fun pulse(width: Int, edge: Long, error: Double) {
        val active = mode
        if (active != null) {
            if (active.family.pulse != width) return
            val distance = edge - anchor
            if (abs(distance) < ms * 4) {
                missed = 0
                anchor = edge.toDouble()
                schedule()
                return
            }
            val count = (distance / period).roundToInt()
            val deviation = abs(distance - count * period)
            // After coasting through a dropout, take a pulse that is off by a few ms as a resync
            // (keep the tracked period, it is the pulse phase that slipped).
            val resync = missed > 0 && count in 1..3 && deviation <= period * .02
            if (!resync && (count !in 1..2 || deviation > ms * 5)) return
            if (!resync) {
                period += .25 * (distance / count - period)
                offset += .2 * (error - offset)
            }
            missed = 0
            repeat(count) {
                deliver()
                anchor += distance / count
            }
            anchor = edge.toDouble()
            schedule()
            return
        }

        // Robot36's four consecutive intervals, kept separately by pulse width.
        val group = if (width == 5) 0 else if (width == 9) 1 else 2
        val p = pulses[group]
        val errors = offsets[group]
        p.copyInto(p, 0, 1)
        errors.copyInto(errors, 0, 1)
        p[4] = edge
        errors[4] = error
        if (p[0] == 0L) return
        val mean = (p[4] - p[0]) / 4.0
        for (i in 1..4) if (abs(p[i] - p[i - 1] - mean) > ms * 1.5) return
        val match = SstvModes.all.firstOrNull {
            it.family.pulse == width && abs(it.periodMs * ms - mean) <= ms * 1.5
        } ?: return
        val first = p[0] - match.firstOffsetMs * mean / match.periodMs
        if (first < -ms * 2) return
        // A stream beginning in silence can hide the first sync's leading edge.
        val previous = p[0] - mean
        val recover = previous > match.firstOffsetMs * mean / match.periodMs + ms * 3 && abs(average(previous.toLong() - window, window) - SstvVis.SYNC_HZ) < 60
        begin(match, false, p[0].toDouble(), mean, errors.average())
        if (recover) {
            anchor -= period
            deliver()
        }
        for (i in 0..3) {
            anchor = p[i].toDouble()
            deliver()
        }
        anchor = edge.toDouble()
        schedule()
    }

    private fun begin(next: SstvModeSpec, vis: Boolean, first: Double, length: Double, bias: Double) {
        end()
        mode = next
        scan = ScanLine(next, history)
        anchor = first
        period = length
        offset = bias
        linesReceived = 0
        listener.onImageStart(next.info, vis)
        schedule()
    }

    private fun deliver() {
        val info = currentMode ?: return
        scan!!.decode(anchor, period, offset) { row ->
            listener.onLine(info, linesReceived++, row)
        }
        if (linesReceived == info.height) end()
    }

    private fun scanEnd(m: SstvModeSpec) = anchor + m.endMs * period / m.periodMs

    private fun schedule() {
        val m = mode ?: return
        val remaining = m.info.height - linesReceived
        val last = remaining == scan!!.rowsOnNextScan
        deadline = if (last) ceil(scanEnd(m)).toLong() else (anchor + 2 * period + ms * 8).toLong()
    }

    private fun timeout() {
        val m = mode ?: return
        val last = m.info.height - linesReceived == scan!!.rowsOnNextScan
        // Real signals fade and take QRM bursts. Robot36 keeps clocking lines at the tracked period,
        // and so do we, for a bounded number of periods, so the image survives and resyncs on the next pulse.
        if (!last && missed < MAX_COASTED_PERIODS && lastCarrier > time - samples(1000.0)) {
            missed++
            deliver()
            anchor += period
            if (mode != null) schedule()
            return
        }
        if (lastCarrier >= scanEnd(m) - ms) deliver()
        end()
    }

    private fun end() {
        val info = currentMode ?: return
        mode = null
        scan = null
        missed = 0
        deadline = Long.MAX_VALUE
        pulses.forEach { it.fill(0) }
        listener.onImageEnd(info, linesReceived, linesReceived == info.height)
    }

    /** Drain the FIR delay without treating padding as received audio. */
    fun flush() {
        val through = lastCarrier + samples(1.0)
        repeat((sampleRate * .0015).roundToInt()) {
            val value = fm.push(0)
            if (!value.isNaN()) accept(value)
        }
        val m = mode
        if (m != null && through + ms * .5 >= scanEnd(m)) deliver()
        end()
    }

    /** Close any open image and forget all signal history. */
    fun reset() {
        end()
        fm = Demodulator(sampleRate)
        history.fill(0f)
        pulses.forEach { it.fill(0) }
        time = 0
        lastCarrier = 0
        leaderDue = Long.MAX_VALUE
        headerDue = Long.MAX_VALUE
        low = 0
        sum = 0.0
        period = 0.0
        linesReceived = 0
    }
}

private const val MAX_COASTED_PERIODS = 12
