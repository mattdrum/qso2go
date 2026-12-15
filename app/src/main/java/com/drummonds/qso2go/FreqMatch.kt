// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/**
 * Calling frequencies scraped from HamDeck on 2026-10-07.
 * FT8, FT4, JS8, and WSPR rows are USB dial frequencies.
 * CW rows are USB dials in common calling and QRP areas.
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
    spot("160m", "CW", 1_810_000, true),
    spot("160m", "WSPR", 1_836_600, true),
    spot("160m", "PSK31", 1_838_000, false),
    spot("160m", "FT8", 1_840_000, true),
    spot("160m", "JS8", 1_845_000, true),
    spot("80m", "CW", 3_530_000, true),
    spot("80m", "WSPR", 3_568_600, true),
    spot("80m", "FT8", 3_573_000, true),
    spot("80m", "FT4", 3_575_000, true),
    spot("80m", "JS8", 3_578_000, true),
    spot("80m", "PSK31", 3_580_000, false),
    spot("80m", "RTTY", 3_590_000, false),
    spot("80m", "SSTV", 3_845_000, true),
    spot("40m", "CW", 7_030_000, true),
    spot("40m", "WSPR", 7_038_600, true),
    spot("40m", "PSK31", 7_040_000, false),
    spot("40m", "RTTY", 7_043_000, false),
    spot("40m", "FT4", 7_047_500, true),
    spot("40m", "FT8", 7_074_000, true),
    spot("40m", "JS8", 7_078_000, true),
    spot("40m", "SSTV", 7_171_000, true),
    spot("30m", "CW", 10_115_000, true),
    spot("30m", "FT8", 10_136_000, true),
    spot("30m", "WSPR", 10_138_700, true),
    spot("30m", "FT4", 10_140_000, true),
    spot("30m", "JS8", 10_140_000, true),
    spot("30m", "PSK31", 10_141_000, false),
    spot("30m", "RTTY", 10_143_000, false),
    spot("20m", "CW", 14_030_000, true),
    spot("20m", "PSK31", 14_070_000, false),
    spot("20m", "FT8", 14_074_000, true),
    spot("20m", "JS8", 14_078_000, true),
    spot("20m", "FT4", 14_080_000, true),
    spot("20m", "RTTY", 14_083_000, false),
    spot("20m", "WSPR", 14_095_600, true),
    spot("20m", "SSTV", 14_230_000, true),
    spot("20m", "SSTV", 14_233_000, true),
    spot("17m", "CW", 18_080_000, true),
    spot("17m", "FT8", 18_100_000, true),
    spot("17m", "PSK31", 18_103_000, false),
    spot("17m", "FT4", 18_104_000, true),
    spot("17m", "JS8", 18_104_000, true),
    spot("17m", "WSPR", 18_104_600, true),
    spot("17m", "RTTY", 18_106_000, false),
    spot("15m", "CW", 21_030_000, true),
    spot("15m", "PSK31", 21_070_000, false),
    spot("15m", "FT8", 21_074_000, true),
    spot("15m", "JS8", 21_078_000, true),
    spot("15m", "RTTY", 21_080_000, false),
    spot("15m", "WSPR", 21_094_600, true),
    spot("15m", "FT4", 21_140_000, true),
    spot("15m", "SSTV", 21_340_000, true),
    spot("12m", "CW", 24_900_000, true),
    spot("12m", "FT8", 24_915_000, true),
    spot("12m", "FT4", 24_919_000, true),
    spot("12m", "PSK31", 24_920_000, false),
    spot("12m", "JS8", 24_922_000, true),
    spot("12m", "WSPR", 24_924_600, true),
    spot("12m", "RTTY", 24_925_000, false),
    spot("10m", "CW", 28_030_000, true),
    spot("10m", "PSK31", 28_070_000, false),
    spot("10m", "FT8", 28_074_000, true),
    spot("10m", "JS8", 28_078_000, true),
    spot("10m", "RTTY", 28_080_000, false),
    spot("10m", "WSPR", 28_124_600, true),
    spot("10m", "FT4", 28_180_000, true),
    spot("10m", "SSTV", 28_680_000, true),
    spot("6m", "CW", 50_090_000, true),
    spot("6m", "WSPR", 50_293_000, true),
    spot("6m", "PSK31", 50_305_000, false),
    spot("6m", "FT8", 50_313_000, true),
    spot("6m", "FT4", 50_318_000, true),
    spot("6m", "JS8", 50_318_000, true),
    spot("6m", "RTTY", 50_600_000, false),
    spot("2m", "SSTV", 145_800_000, true), // ISS FM downlink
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

private const val AUDIO_HZ = 1_500L

data class DecodeTune(
    val mode: String,
    val band: String,
    val dialHz: Long,
    val signalHz: Long?,
    val label: String,
    val banner: String,
) {
    val shortBanner: String
        get() = if (signalHz == null) {
            "$band $mode · Look for signals above the ${mhzText(dialHz)} MHz dial."
        } else {
            "$band $mode · Signal ${mhzText(signalHz)} MHz · $AUDIO_HZ Hz on the waterfall."
        }
}

fun tuneFor(mode: String, band: String): DecodeTune? =
    spots.firstOrNull { it.mode == mode && it.band == band }?.let { tuneFrom(it) }

fun tunesOn(band: String): List<DecodeTune> =
    spots.filter { it.band == band }.map { tuneFrom(it) }

fun modesOn(band: String): List<String> = tunesOn(band).map { it.mode }.distinct()

fun dialsFor(band: String, mode: String): List<DecodeTune> =
    tunesOn(band).filter { it.mode == mode }

data class ModeSpan(
    val mode: String,
    val startHz: Long,
    val endHz: Long,
    val signal: Boolean,
    val row: Int,
    val label: String,
)

fun waterfallSpans(band: String, dialHz: Long): List<ModeSpan> {
    val windowStart = dialHz
    val windowEnd = dialHz + WATERFALL_HZ
    val raw = tunesOn(band).mapNotNull { tune ->
        val start: Long
        val end: Long
        val signal: Boolean
        if (tune.signalHz != null) {
            start = tune.signalHz - 200
            end = tune.signalHz + 200
            signal = true
        } else if (tune.mode == "WSPR") {
            start = tune.dialHz + 1_400
            end = tune.dialHz + 1_600
            signal = false
        } else {
            start = tune.dialHz
            end = tune.dialHz + WATERFALL_HZ
            signal = false
        }
        val clipStart = maxOf(start, windowStart)
        val clipEnd = minOf(end, windowEnd)
        if (clipEnd <= clipStart) return@mapNotNull null
        Quad(tune.mode, clipStart, clipEnd, signal, tune.mode)
    }.sortedBy { it.start }
    val rows = mutableListOf<MutableList<Pair<Long, Long>>>()
    return raw.map { item ->
        val row = rows.indexOfFirst { occupied ->
            occupied.none { it.second > item.start && item.end > it.first }
        }.let { found ->
            if (found == -1) {
                rows.add(mutableListOf(item.start to item.end))
                rows.lastIndex
            } else {
                rows[found].add(item.start to item.end)
                found
            }
        }
        ModeSpan(item.mode, item.start, item.end, item.signal, row, item.label)
    }
}

private data class Quad(
    val mode: String,
    val start: Long,
    val end: Long,
    val signal: Boolean,
    val label: String,
)

fun waterfallFraction(hz: Long, dialHz: Long): Float =
    ((hz - dialHz).toFloat() / WATERFALL_HZ).coerceIn(0f, 1f)

fun waterfallTapToHz(x: Float, width: Float): Double =
    if (width > 0f && x.isFinite() && width.isFinite()) {
        (x.toDouble() / width).coerceIn(0.0, 1.0) * WATERFALL_HZ
    } else 0.0

fun bandNear(hz: Long): String? {
    val nearest = spots.minByOrNull { kotlin.math.abs(it.hz - hz) } ?: return null
    return if (kotlin.math.abs(nearest.hz - hz) <= 500_000) nearest.band else null
}

fun modes(): List<String> = listOf("FT8", "FT4", "JS8", "CW", "PSK31", "WSPR", "RTTY", "SSTV")

fun bands(): List<String> = listOf("160m", "80m", "40m", "30m", "20m", "17m", "15m", "12m", "10m", "6m")

fun mhzText(hz: Long): String {
    val whole = hz / 1_000_000
    val six = "%06d".format(hz % 1_000_000)
    val trimmed = six.trimEnd('0')
    val digits = if (trimmed.length < 3) six.take(3) else trimmed
    return "$whole.$digits"
}

private fun tuneFrom(spot: CallingSpot): DecodeTune {
    return if (spot.dial) {
        DecodeTune(
            mode = spot.mode,
            band = spot.band,
            dialHz = spot.hz,
            signalHz = null,
            label = "${spot.mode}  dial ${mhzText(spot.hz)}",
            banner = if (spot.band == "2m" && spot.mode == "SSTV") "145.800 MHz · 2m SSTV · ISS FM"
                else "Dial ${mhzText(spot.hz)}. Decode ${spot.band} ${spot.mode} in the waterfall. Transmissions are above the dial, not at ${mhzText(spot.hz)}.",
        )
    } else {
        val dial = spot.hz - AUDIO_HZ
        DecodeTune(
            mode = spot.mode,
            band = spot.band,
            dialHz = dial,
            signalHz = spot.hz,
            label = "${spot.mode}  signal ${mhzText(spot.hz)} · dial ${mhzText(dial)}",
            banner = "Dial ${mhzText(dial)}. Signal ${mhzText(spot.hz)}. Decode ${spot.band} ${spot.mode} at 1500 Hz on the waterfall.",
        )
    }
}

fun matchFrequency(text: String): FreqMatch {
    val hz = parseFrequency(text) ?: return FreqMatch("No frequency.", emptyList())
    val asDial = spots.map { tuneFrom(it) }.filter { kotlin.math.abs(it.dialHz - hz) <= 250 }
    if (asDial.isNotEmpty()) {
        return FreqMatch(asDial.joinToString(" ") { it.banner }, emptyList())
    }
    val asSignal = spots.filter { !it.dial && kotlin.math.abs(it.hz - hz) <= 250 }
    if (asSignal.isNotEmpty()) {
        val hit = asSignal.first()
        return FreqMatch(
            "Signal ${mhzText(hit.hz)} is ${hit.band} ${hit.mode}. That is not the dial. Dial ${mhzText(hit.hz - AUDIO_HZ)}.",
            emptyList(),
        )
    }
    val above = spots.filter { it.dial && hz - it.hz in 251..2_700 }
    if (above.isNotEmpty()) {
        val dial = above.minBy { hz - it.hz }
        val khz = (hz - dial.hz) / 1_000.0
        return FreqMatch(
            "Dial ${mhzText(hz)} is ${"%.1f".format(khz)} kHz above the ${dial.band} ${dial.mode} dial (${mhzText(dial.hz)}).",
            emptyList(),
        )
    }
    return FreqMatch("Dial ${mhzText(hz)}. No standard window on this dial.", emptyList())
}

/** Same dial-first lookup as matchFrequency, retaining the canonical USB dial. */
fun spotsNear(dialHz: Long, toleranceHz: Long = 250): List<DecodeTune> {
    val dials = spots.filter {
        val dial = if (it.dial) it.hz else it.hz - AUDIO_HZ
        kotlin.math.abs(dial - dialHz) <= toleranceHz
    }
    return dials.ifEmpty {
        spots.filter { !it.dial && kotlin.math.abs(it.hz - dialHz) <= toleranceHz }
    }.map { tuneFrom(it) }
}
