// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class IaruRegion { R1, R2, R3 }
val DEFAULT_CW_REGION = IaruRegion.R2

/** RF Hz, lower edge inclusive and upper edge exclusive for band lookup. */
data class CwSegment(val band: String, val loHz: Long, val hiHz: Long)

/**
 * CW-dominant receiver windows, not legal CW privilege limits. Based on the
 * ARRL US band plan (arrl.org/band-plan) and IARU Region 1 HF and VHF band plans.
 * The region parameter defaults to R2. R3 provisionally shares the US choices.
 *
 * In kHz, R2 / R1: 160m 1800–1840 / 1810–1838 and 80m 3500–3600 / 3500–3570
 * use the lower CW areas. On 40m use the CW-heavy 7000–7060 / 7000–7040.
 * Shared low-end CW windows are 30m 10100–10130, 20m 14000–14070,
 * 17m 18068–18095, 15m 21000–21070, 12m 24890–24915, 10m 28000–28070
 * and the first 100 kHz on 6m (50000–50100).
 */
private val us = listOf(
    CwSegment("160m", 1_800_000, 1_840_000),
    CwSegment("80m", 3_500_000, 3_600_000),
    CwSegment("40m", 7_000_000, 7_060_000),
    CwSegment("30m", 10_100_000, 10_130_000),
    CwSegment("20m", 14_000_000, 14_070_000),
    CwSegment("17m", 18_068_000, 18_095_000),
    CwSegment("15m", 21_000_000, 21_070_000),
    CwSegment("12m", 24_890_000, 24_915_000),
    CwSegment("10m", 28_000_000, 28_070_000),
    CwSegment("6m", 50_000_000, 50_100_000),
)
private val regionOne = listOf(
    CwSegment("160m", 1_810_000, 1_838_000),
    CwSegment("80m", 3_500_000, 3_570_000),
    CwSegment("40m", 7_000_000, 7_040_000),
) + us.drop(3)

private fun segments(region: IaruRegion) = if (region == IaruRegion.R1) regionOne else us

fun cwSegmentFor(rfHz: Long, region: IaruRegion = DEFAULT_CW_REGION) =
    segments(region).firstOrNull { rfHz in it.loHz until it.hiHz }

fun cwSegmentOf(band: String, region: IaruRegion = DEFAULT_CW_REGION) =
    segments(region).firstOrNull { it.band == band }

/** Complex samples cover centerHz ± sampleRateHz / 2. Audio sources pass null. */
data class IqSpan(val centerHz: Long, val sampleRateHz: Int)

fun cwZoomLimits(
    dialHz: Long,
    region: IaruRegion = DEFAULT_CW_REGION,
    iq: IqSpan? = null,
): ClosedFloatingPointRange<Double> {
    val audio = 0.0..WATERFALL_HZ.toDouble()
    if (iq == null) return audio
    val segment = cwSegmentFor(dialHz, region) ?: cwSegmentFor(dialHz + WATERFALL_HZ, region) ?: return audio
    val half = iq.sampleRateHz / 2.0
    val lo = maxOf(segment.loHz.toDouble(), iq.centerHz - half)
    val hi = minOf(segment.hiHz.toDouble(), iq.centerHz + half)
    return if (hi - lo < WATERFALL_HZ) audio else (lo - dialHz)..(hi - dialHz)
}

fun clampToLimits(offsetHz: Double, limits: ClosedFloatingPointRange<Double>) = offsetHz.coerceIn(limits)
