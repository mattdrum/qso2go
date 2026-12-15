// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** One stream of text, timestamped at the first character of each decoded line. */
class TextLineAssembler(private val context: ReceiveContext) {
    private val partial = StringBuilder()
    private val receivedTimes = mutableListOf<Long>()

    fun flush(lines: MutableList<HeardDecode>) = finish(partial.length, lines)

    fun flushIfQuiet(now: Long, lines: MutableList<HeardDecode>) {
        if (receivedTimes.lastOrNull()?.let { now - it >= 3_000 } == true) flush(lines)
    }

    fun append(text: String, time: Long, lines: MutableList<HeardDecode>) {
        flushIfQuiet(time, lines)
        for (char in text) {
            if (char == '\n') {
                finish(partial.length, lines)
            } else if (!char.isISOControl() && (partial.isNotEmpty() || !char.isWhitespace())) {
                partial.append(char)
                receivedTimes.add(time)
                if (partial.length > 64) {
                    val space = partial.lastIndexOf(' ')
                    finish(if (space > 0) space else 64, lines)
                }
            }
        }
    }

    private fun finish(end: Int, lines: MutableList<HeardDecode>) {
        val text = partial.substring(0, end).trim()
        if (text.isNotBlank()) {
            val start = receivedTimes.first()
            val callsign = text.uppercase().split(Regex("\\s+")).firstOrNull(::looksLikeCallsign)
            lines += HeardDecode(utcAt(start), text, callsign, null, null, context.band, context.mode,
                context.dialMhz, utcDate = utcDateAt(start))
        }
        var consumed = end
        while (consumed < partial.length && partial[consumed].isWhitespace()) consumed++
        partial.delete(0, consumed)
        receivedTimes.subList(0, consumed).clear()
    }
}
