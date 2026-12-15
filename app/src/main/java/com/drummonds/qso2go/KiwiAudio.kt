// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import java.math.BigDecimal
import java.math.RoundingMode

data class KiwiSeed(val host: String, val port: Int, val label: String)

data class KiwiListing(
    val host: String,
    val port: Int,
    val name: String,
    val country: String,
    val place: String,
    val lat: Double?,
    val lon: Double?,
    val users: Int,
    val usersMax: Int,
    val open: Boolean,
    val bands: String = "",
)

private val bandRange = Regex("""(\d+)\s*-\s*(\d+)""")

fun formatBandCoverage(bands: String): String {
    val match = bandRange.matchEntire(bands.trim()) ?: return ""
    val low = match.groupValues[1].toLongOrNull() ?: return ""
    val high = match.groupValues[2].toLongOrNull() ?: return ""
    if (low >= high) return ""

    fun mhz(hz: Long): String {
        val value = BigDecimal.valueOf(hz, 6)
        // Keep sub-0.1 MHz limits distinct from zero.
        val rounded = if (hz < 100_000) value else value.setScale(1, RoundingMode.HALF_UP)
        return rounded.stripTrailingZeros().toPlainString()
    }
    return "${mhz(low)}-${mhz(high)} MHz"
}

data class ReceiverRow(val listing: KiwiListing, val distanceKm: Double?)

fun sortReceiversByDistance(
    listings: List<KiwiListing>,
    lat: Double?,
    lon: Double?,
): List<ReceiverRow> = listings.map { listing ->
    val distance = if (lat != null && lon != null && listing.lat != null && listing.lon != null) {
        distanceKm(lat, lon, listing.lat, listing.lon).takeIf { it.isFinite() }
    } else null
    ReceiverRow(listing, distance)
}.sortedWith(compareBy<ReceiverRow> { it.distanceKm ?: Double.POSITIVE_INFINITY }.thenBy { it.listing.name })

fun parseReceiverbook(html: String): List<KiwiSeed> {
    val pattern = Regex("""<h5>(.*?)</h5>[\s\S]{0,500}?href="https?://([^"/]+):(\d+)/?"""")
    return pattern.findAll(html).map { match ->
        val label = match.groupValues[1].replace(Regex("<[^>]+>"), "").trim()
        KiwiSeed(match.groupValues[2], match.groupValues[3].toInt(), label)
    }.distinctBy { it.host }.toList()
}

private val usStates = listOf(
    "Alabama", "Alaska", "Arizona", "Arkansas", "California", "Colorado", "Connecticut",
    "Delaware", "Florida", "Georgia", "Hawaii", "Idaho", "Illinois", "Indiana", "Iowa",
    "Kansas", "Kentucky", "Louisiana", "Maine", "Maryland", "Massachusetts", "Michigan",
    "Minnesota", "Mississippi", "Missouri", "Montana", "Nebraska", "Nevada",
    "New Hampshire", "New Jersey", "New Mexico", "New York", "North Carolina",
    "North Dakota", "Ohio", "Oklahoma", "Oregon", "Pennsylvania", "Rhode Island",
    "South Carolina", "South Dakota", "Tennessee", "Texas", "Utah", "Vermont",
    "Virginia", "Washington", "West Virginia", "Wisconsin", "Wyoming", "District of Columbia",
)

fun inUnitedStates(lat: Double, lon: Double): Boolean {
    val conus = lat in 24.0..49.5 && lon in -125.0..-66.0
    val alaska = lat in 51.0..72.0 && lon in -170.0..-129.0
    val hawaii = lat in 18.0..23.0 && lon in -161.0..-154.0
    return conus || alaska || hawaii
}

fun looksLikeUsa(name: String): Boolean {
    if (Regex("""United Kingdom|\bUK\b|Australia|Germany|France|Japan""", RegexOption.IGNORE_CASE).containsMatchIn(name)
        && !Regex("""\bUSA\b|United States""", RegexOption.IGNORE_CASE).containsMatchIn(name)
    ) {
        return false
    }
    if (Regex("""\bUSA\b|U\.S\.A|United States""", RegexOption.IGNORE_CASE).containsMatchIn(name)) return true
    return usStates.any { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(name) }
}

fun placeGroup(name: String): String {
    val tail = name.substringAfterLast(',').substringAfterLast('|').trim()
    return tail.ifBlank { "Unknown" }
}

fun countryOf(name: String, lat: Double?, lon: Double?): String {
    if (lat != null && lon != null && inUnitedStates(lat, lon)) return "USA"
    if (looksLikeUsa(name)) return "USA"
    return placeGroup(name)
}

fun stateOf(name: String): String? =
    usStates.firstOrNull { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(name) }

fun parseGpsValue(value: String): Pair<Double, Double>? {
    val match = Regex("""\(([-\d.]+),\s*([-\d.]+)\)""").find(value) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lon = match.groupValues[2].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return lat to lon
}

fun listingFromStatus(seed: KiwiSeed, fields: Map<String, String>): KiwiListing? {
    if (fields.isEmpty()) return null
    val ext = fields["ext_api"]?.toIntOrNull() ?: 0
    val name = fields["name"]?.takeIf { it.isNotBlank() } ?: seed.label
    val gps = fields["gps"]?.let { parseGpsValue(it) }
    val users = fields["users"]?.toIntOrNull() ?: 0
    val max = fields["users_max"]?.toIntOrNull() ?: 0
    val country = countryOf(name, gps?.first, gps?.second)
    val state = if (country == "USA") stateOf(name) else null
    return KiwiListing(
        host = seed.host,
        port = seed.port,
        name = name,
        country = country,
        place = state ?: placeGroup(name),
        lat = gps?.first,
        lon = gps?.second,
        users = users,
        usersMax = max,
        open = ext > 0 && kiwiSlotOpen(fields),
        bands = fields["bands"].orEmpty(),
    )
}

fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = Math.toRadians(lat2 - lat1)
    val dl = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dp / 2) * kotlin.math.sin(dp / 2) +
        kotlin.math.cos(p1) * kotlin.math.cos(p2) * kotlin.math.sin(dl / 2) * kotlin.math.sin(dl / 2)
    return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
}

fun nearestOpen(listings: List<KiwiListing>, lat: Double?, lon: Double?): KiwiListing? {
    val open = listings.filter { it.open }
    if (lat == null || lon == null) return open.firstOrNull()
    return open.filter { it.lat != null && it.lon != null }
        .minByOrNull { distanceKm(lat, lon, it.lat!!, it.lon!!) }
        ?: open.firstOrNull()
}

fun filterReceivers(listings: List<KiwiListing>, query: String): List<KiwiListing> {
    val needle = query.trim()
    if (needle.isEmpty()) return listings
    return listings.filter { row ->
        listOf(row.name, row.place, row.country, row.host).any { it.contains(needle, ignoreCase = true) }
    }
}

fun receiverRegion(row: KiwiListing): String {
    if (row.country != "USA") return row.country
    val lat = row.lat ?: return "Central USA"
    val lon = row.lon ?: return "Central USA"
    val north = lat >= 37.5
    return when {
        lon <= -108.0 && north -> "Northwest USA"
        lon <= -108.0 -> "Southwest USA"
        lon >= -90.0 && north -> "Northeast USA"
        lon >= -90.0 -> "Southeast USA"
        else -> "Central USA"
    }
}

fun groupByPlace(listings: List<KiwiListing>, lat: Double?, lon: Double?): List<Pair<String, List<KiwiListing>>> {
    val userInUsa = lat != null && lon != null && inUnitedStates(lat, lon)
    return listings.groupBy { it.country }
        .map { (country, rows) ->
            country to rows.sortedBy { row ->
                if (lat != null && lon != null && row.lat != null && row.lon != null) {
                    distanceKm(lat, lon, row.lat, row.lon)
                } else {
                    Double.MAX_VALUE
                }
            }
        }
        .sortedWith(compareBy<Pair<String, List<KiwiListing>>> { (country, _) ->
            if (userInUsa && country == "USA") 0 else 1
        }.thenBy { (_, rows) ->
            rows.firstOrNull()?.let { row ->
                if (lat != null && lon != null && row.lat != null && row.lon != null) {
                    distanceKm(lat, lon, row.lat, row.lon)
                } else {
                    Double.MAX_VALUE
                }
            } ?: Double.MAX_VALUE
        })
}

fun parseKiwiStatus(text: String): Map<String, String> {
    val fields = mutableMapOf<String, String>()
    for (line in text.split('\n')) {
        val cut = line.indexOf('=')
        if (cut > 0) fields[line.substring(0, cut).trim()] = line.substring(cut + 1).trim()
    }
    return fields
}

fun kiwiSlotOpen(fields: Map<String, String>): Boolean {
    val ext = fields["ext_api"]?.toIntOrNull() ?: 0
    val users = fields["users"]?.toIntOrNull() ?: 99
    val max = fields["users_max"]?.toIntOrNull() ?: 0
    return ext > 0 && max > 1 && users < max - 1
}

fun dialKhz(hz: Long): Double = hz / 1_000.0

/** Kiwi SND payload, including the 3-byte SND tag. Big-endian samples. Null if compressed. */
fun parseKiwiSnd(message: ByteArray): ShortArray? {
    if (message.size < 10 || message.size > 10 + 8_192 * 2) return null
    if (message[0] != 'S'.code.toByte() || message[1] != 'N'.code.toByte() || message[2] != 'D'.code.toByte()) {
        return null
    }
    val flags = message[3].toInt() and 0xFF
    if (flags and 0x10 != 0) return null
    val n = (message.size - 10) / 2
    val out = ShortArray(n)
    var p = 10
    for (i in 0 until n) {
        val hi = message[p].toInt() and 0xFF
        val lo = message[p + 1].toInt() and 0xFF
        out[i] = ((hi shl 8) or lo).toShort()
        p += 2
    }
    return out
}

fun acceptedKiwiAudioRate(value: String): Int? = value.toIntOrNull()?.takeIf { it in 8_000..96_000 }

/** Stateful linear resampling: output phase and interpolation span packet boundaries. */
class StreamingPcmResampler(private val inRate: Int, private val outRate: Int) {
    init {
        require(inRate in 8_000..96_000 && outRate in 8_000..48_000)
    }
    private var inputIndex = 0L
    private var nextOutputNumerator = 0L
    private var previous = 0

    fun reset() {
        inputIndex = 0
        nextOutputNumerator = 0
        previous = 0
    }

    fun push(input: ShortArray): ShortArray {
        if (input.isEmpty()) return ShortArray(0)
        val output = ArrayList<Short>((input.size.toLong() * outRate / inRate + 2).toInt())
        for (sample in input) {
            val current = sample.toInt()
            val rightNumerator = inputIndex * outRate
            if (inputIndex == 0L) {
                output.add(sample)
                nextOutputNumerator += inRate
            } else {
                val leftNumerator = (inputIndex - 1) * outRate
                while (nextOutputNumerator <= rightNumerator) {
                    val fraction = (nextOutputNumerator - leftNumerator).toDouble() / outRate
                    output.add((previous + (current - previous) * fraction).toInt().toShort())
                    nextOutputNumerator += inRate
                }
            }
            previous = current
            inputIndex++
        }
        return output.toShortArray()
    }
}

fun resampleShorts(input: ShortArray, inRate: Int, outRate: Int): ShortArray {
    if (input.isEmpty() || inRate <= 0 || outRate <= 0) return ShortArray(0)
    if (inRate == outRate) return input.copyOf()
    val n = (input.size.toLong() * outRate / inRate).toInt()
    if (n <= 0) return ShortArray(0)
    val out = ShortArray(n)
    for (i in 0 until n) {
        val pos = i.toDouble() * inRate / outRate
        val j = pos.toInt().coerceAtMost(input.size - 1)
        val frac = (pos - j).toFloat()
        val a = input[j].toInt()
        val b = input[(j + 1).coerceAtMost(input.size - 1)].toInt()
        out[i] = (a + (b - a) * frac).toInt().toShort()
    }
    return out
}

fun shortsToFloat(input: ShortArray): FloatArray = FloatArray(input.size) { input[it] / 32768f }

fun writePcmWav(path: String, pcm: ShortArray, rate: Int) {
    val dataBytes = pcm.size * 2
    val header = ByteArray(44)
    fun put(at: Int, text: String) {
        text.toByteArray().copyInto(header, at)
    }
    fun putInt(at: Int, value: Int) {
        header[at] = (value and 0xFF).toByte()
        header[at + 1] = ((value shr 8) and 0xFF).toByte()
        header[at + 2] = ((value shr 16) and 0xFF).toByte()
        header[at + 3] = ((value shr 24) and 0xFF).toByte()
    }
    fun putShort(at: Int, value: Int) {
        header[at] = (value and 0xFF).toByte()
        header[at + 1] = ((value shr 8) and 0xFF).toByte()
    }
    put(0, "RIFF")
    putInt(4, 36 + dataBytes)
    put(8, "WAVE")
    put(12, "fmt ")
    putInt(16, 16)
    putShort(20, 1)
    putShort(22, 1)
    putInt(24, rate)
    putInt(28, rate * 2)
    putShort(32, 2)
    putShort(34, 16)
    put(36, "data")
    putInt(40, dataBytes)
    java.io.File(path).outputStream().use { out ->
        out.write(header)
        val raw = ByteArray(dataBytes)
        var p = 0
        for (s in pcm) {
            val v = s.toInt()
            raw[p++] = (v and 0xFF).toByte()
            raw[p++] = ((v shr 8) and 0xFF).toByte()
        }
        out.write(raw)
    }
}
