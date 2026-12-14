// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

internal object Js8Stats {
    private data class Counts(
        var windows: Int = 0,
        var started: Int = 0,
        var finished: Int = 0,
        var frames: Int = 0,
        var errors: Int = 0,
        var lastError: String? = null,
        var lastDecodeUtc: String? = null,
    )

    private val bySpeed = mutableMapOf<String, Counts>()

    @Synchronized
    fun offered(speed: String) {
        bySpeed.getOrPut(speed) { Counts() }.windows++
    }

    @Synchronized
    fun started(speed: String) {
        bySpeed.getOrPut(speed) { Counts() }.started++
    }

    @Synchronized
    fun finished(speed: String, frames: Int, utc: String) {
        val counts = bySpeed.getOrPut(speed) { Counts() }
        counts.finished++
        counts.frames += frames
        if (frames > 0) counts.lastDecodeUtc = utc
    }

    @Synchronized
    fun failed(speed: String, message: String) {
        val counts = bySpeed.getOrPut(speed) { Counts() }
        counts.errors++
        counts.lastError = message
    }

    @Synchronized
    fun reset() {
        bySpeed.clear()
    }

    @Synchronized
    fun compactSummary(enabled: Set<String>): String {
        if (bySpeed.values.none { it.windows > 0 }) return "JS8 · no windows yet"

        val total = bySpeed.values.sumOf { it.frames }
        val frameLabel = if (total == 1) "frame" else "frames"
        val speeds = listOf("Normal", "Fast", "Turbo", "Ultra", "Slow")
            .filter { it in enabled }
            .joinToString(" ") { speed ->
                val frames = bySpeed[speed]?.frames ?: 0
                if (frames > 0) "${speed.first()}$frames" else speed.first().toString()
            }
        val summary = "JS8 · $total $frameLabel"
        return if (speeds.isEmpty()) summary else "$summary · $speeds"
    }

    @Synchronized
    fun summary(): String {
        if (bySpeed.isEmpty()) return "JS8: no audio windows yet"
        return bySpeed.entries.joinToString("\n") { (speed, counts) ->
            val line = "$speed: ${counts.windows} windows, ${counts.finished} finished, " +
                "${counts.frames} frames, ${counts.errors} errors"
            counts.lastError?.let { "$line, last error: ${it.lineSequence().joinToString(" ")}" } ?: line
        }
    }
}
