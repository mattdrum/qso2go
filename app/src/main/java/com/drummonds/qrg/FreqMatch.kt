// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

/**
 * Calling frequencies scraped from HamDeck on 2026-10-07.
 * FT8, FT4, JS8, and WSPR rows are USB dial frequencies.
 * PSK31 and RTTY rows are signal centers, not dials.
 */
data class CallingSpot(
    val band: String,
    val mode: String,
    val hz: Long,
    val dial: Boolean,
)

data class FreqMatch(
    val banner: String,
    val nearby: List<String>,
)

private val spots = listOf(
    spot("160m", "WSPR", 1_836_600, true),
    spot("160m", "PSK31", 1_838_000, false),
    spot("160m", "FT8", 1_840_000, true),
    spot("160m", "JS8", 1_845_000, true),
    spot("80m", "WSPR", 3_568_600, true),
    spot("80m", "FT8", 3_573_000, true),
    spot("80m", "FT4", 3_575_000, true),
    spot("80m", "JS8", 3_578_000, true),
    spot("80m", "PSK31", 3_580_000, false),
    spot("80m", "RTTY", 3_590_000, false),
    spot("40m", "WSPR", 7_038_600, true),
    spot("40m", "PSK31", 7_040_000, false),
    spot("40m", "RTTY", 7_043_000, false),
    spot("40m", "FT4", 7_048_000, true),
    spot("40m", "FT8", 7_074_000, true),
    spot("40m", "JS8", 7_078_000, true),
    spot("30m", "FT8", 10_136_000, true),
    spot("30m", "WSPR", 10_138_700, true),
    spot("30m", "FT4", 10_140_000, true),
    spot("30m", "JS8", 10_140_000, true),
    spot("30m", "PSK31", 10_141_000, false),
    spot("30m", "RTTY", 10_143_000, false),
    spot("20m", "PSK31", 14_070_000, false),
    spot("20m", "FT8", 14_074_000, true),
    spot("20m", "JS8", 14_078_000, true),
    spot("20m", "FT4", 14_080_000, true),
    spot("20m", "RTTY", 14_083_000, false),
    spot("20m", "WSPR", 14_095_600, true),
    spot("17m", "FT8", 18_100_000, true),
    spot("17m", "PSK31", 18_103_000, false),
    spot("17m", "FT4", 18_104_000, true),
    spot("17m", "JS8", 18_104_000, true),
    spot("17m", "WSPR", 18_104_600, true),
    spot("17m", "RTTY", 18_106_000, false),
    spot("15m", "PSK31", 21_070_000, false),
    spot("15m", "FT8", 21_074_000, true),
    spot("15m", "JS8", 21_078_000, true),
    spot("15m", "RTTY", 21_080_000, false),
    spot("15m", "WSPR", 21_094_600, true),
    spot("15m", "FT4", 21_140_000, true),
    spot("12m", "FT8", 24_915_000, true),
    spot("12m", "FT4", 24_919_000, true),
    spot("12m", "PSK31", 24_920_000, false),
    spot("12m", "JS8", 24_922_000, true),
    spot("12m", "WSPR", 24_924_600, true),
    spot("12m", "RTTY", 24_925_000, false),
    spot("10m", "PSK31", 28_070_000, false),
    spot("10m", "FT8", 28_074_000, true),
    spot("10m", "JS8", 28_078_000, true),
    spot("10m", "RTTY", 28_080_000, false),
    spot("10m", "WSPR", 28_124_600, true),
    spot("10m", "FT4", 28_180_000, true),
    spot("6m", "WSPR", 50_293_000, true),
    spot("6m", "PSK31", 50_305_000, false),
    spot("6m", "FT8", 50_313_000, true),
    spot("6m", "FT4", 50_318_000, true),
    spot("6m", "JS8", 50_318_000, true),
    spot("6m", "RTTY", 50_600_000, false),
)

private fun spot(band: String, mode: String, hz: Long, dial: Boolean) =
    CallingSpot(band, mode, hz, dial)

fun parseFrequency(text: String): Long? {
    val cleaned = text.trim().replace(" ", "").replace(",", "")
    if (cleaned.isEmpty()) return null
    if ('.' in cleaned) {
        val parts = cleaned.split('.')
        if (parts.size != 2) return null
        val mhz = parts[0].toLongOrNull() ?: return null
        val frac = parts[1].padEnd(6, '0').take(6).toLongOrNull() ?: return null
        return mhz * 1_000_000 + frac
    }
    val n = cleaned.toLongOrNull() ?: return null
    return if (n < 100_000) n * 1_000 else n
}

fun matchFrequency(text: String): FreqMatch {
    val hz = parseFrequency(text) ?: return FreqMatch("No frequency.", emptyList())
    val onDial = spots.filter { it.dial && kotlin.math.abs(hz - it.hz) <= 1_000 }
    if (onDial.isNotEmpty()) {
        val first = onDial.first()
        val names = onDial.joinToString(" and ") { it.mode }
        val banner = if (onDial.size == 1) {
            "${first.band} $names · USB dial ${fmtMhz(first.hz)} · signals are in the passband, not on the dial."
        } else {
            "${first.band} $names share ${fmtMhz(first.hz)}. Dial match, not a waterfall guess."
        }
        return FreqMatch(banner, nearby(hz, onDial.toSet()))
    }
    val inside = spots.filter { it.dial && hz - it.hz in 200..2_700 }
    if (inside.isNotEmpty()) {
        val dial = inside.minBy { kotlin.math.abs(hz - it.hz) }
        return FreqMatch(
            "Inside the ${dial.band} ${dial.mode} window. Set the dial to ${fmtMhz(dial.hz)} USB, not to this frequency.",
            nearby(hz, setOf(dial)),
        )
    }
    val signal = spots.filter { !it.dial && kotlin.math.abs(hz - it.hz) <= 2_000 }
    if (signal.isNotEmpty()) {
        val hit = signal.first()
        return FreqMatch(
            "${hit.band} ${hit.mode} activity center ${fmtMhz(hit.hz)}. That is the signal, not the dial. Set the dial about 1.5 kHz lower and tap the trace.",
            nearby(hz, setOf(hit)),
        )
    }
    return FreqMatch("No standard window within 3 kHz.", nearby(hz, emptySet()))
}

private fun nearby(hz: Long, exclude: Set<CallingSpot>): List<String> {
    val band = spots.minByOrNull { kotlin.math.abs(it.hz - hz) }?.band ?: return emptyList()
    return spots.filter { it.band == band && it !in exclude }
        .sortedBy { kotlin.math.abs(it.hz - hz) }
        .take(5)
        .map { spot ->
            val delta = (spot.hz - hz) / 1_000.0
            val dir = if (delta >= 0) "+" else ""
            "${spot.mode} ${dir}${"%.0f".format(delta)} kHz"
        }
}

private fun fmtMhz(hz: Long): String = "%.3f".format(hz / 1_000_000.0)
