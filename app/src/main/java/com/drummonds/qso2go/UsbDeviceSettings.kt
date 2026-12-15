// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import kotlin.math.abs

// Flat object with scalar values and one-dimensional arrays only.
private class UsbJson(private val text: String) {
    private var pos = 0
    private val fields = mutableMapOf<String, Any>()

    private fun take(c: Char): Boolean {
        while (text.getOrNull(pos)?.isWhitespace() == true) pos++
        if (text.getOrNull(pos) != c) return false
        pos++
        return true
    }

    private fun string(): String = buildString {
        require(take('"'))
        while (true) {
            val ch = text[pos++]
            if (ch == '"') break
            require(ch >= ' ')
            if (ch != '\\') append(ch) else when (val escape = text[pos++]) {
                'u' -> {
                    append(text.substring(pos, pos + 4).toInt(16).toChar())
                    pos += 4
                }
                else -> append("\"\\/\b\u000c\n\r\t"["\"\\/bfnrt".indexOf(escape)])
            }
        }
    }

    private fun scalar(): String {
        if (take('"')) {
            pos--
            return string()
        }
        val start = pos
        while (pos < text.length && text[pos] !in ",]} \n\r\t") pos++
        return text.substring(start, pos).also {
            require(it in listOf("true", "false", "null") || it.toDoubleOrNull()?.isFinite() == true)
        }
    }

    init {
        require(take('{'))
        if (!take('}')) {
            do {
                val key = string()
                require(take(':'))
                fields[key] = if (take('[')) buildList {
                    if (!take(']')) {
                        do { add(scalar()) } while (take(','))
                        require(take(']'))
                    }
                } else scalar()
            } while (take(','))
            require(take('}'))
        }
        require(text.substring(pos).isBlank())
    }

    fun text(key: String) = fields[key] as? String ?: ""
    fun list(key: String) = (fields[key] as? List<*>)?.filterIsInstance<String>().orEmpty()
}

data class UsbSdrInfo(
    val kind: String,
    val model: String,
    val tuner: String = "",
    val serial: String = "",
    val manufacturer: String = "",
    val product: String = "",
    val gains: List<Int> = emptyList(),
    val sampleRates: List<Int> = emptyList(),
    val antennas: List<String> = emptyList(),
    val capabilities: Set<String> = emptySet(),
) {
    companion object {
        fun parse(json: String): UsbSdrInfo = with(UsbJson(json)) {
            require(text("model").isNotBlank() && text("kind").isNotBlank())
            UsbSdrInfo(
                text("kind"), text("model"), text("tuner"), text("serial").trim(),
                text("manufacturer"), text("product"), list("gains").map(String::toInt).distinct().sorted(),
                list("sampleRates").map(String::toInt), list("antennas"), list("capabilities").toSet(),
            )
        }
    }
}

enum class Control {
    tunerGain, digitalAgc, ppm, biasTee, directSampling, offsetTuning, upconverter, sampleRate,
    lnaState, ifGain, ifBandwidth, ifMode, antenna, notchBroadcast, notchDab, hiZ, dcRemoval, iqBalance
}

fun visibleControls(info: UsbSdrInfo): Set<Control> = Control.entries.filterTo(mutableSetOf()) {
    it.name in info.capabilities && when (it) {
        Control.tunerGain -> info.gains.size > 1
        Control.antenna -> info.antennas.size > 1
        Control.sampleRate -> info.sampleRates.size > 1
        else -> true
    }
}

fun usbDeviceKey(type: String, serial: String, usbPath: String, serials: List<String>): String {
    val id = serial.trim()
    return "$type:" + if (id.isEmpty() || serials.count { it.trim() == id } > 1) usbPath else id
}

internal fun usbBandwidths(mode: Int) = when (mode) {
    450000 -> listOf(200000, 300000, 600000)
    1620000, 2048000 -> listOf(600000, 1536000)
    else -> listOf(1536000, 5000000, 6000000, 7000000, 8000000, 14000000)
}

data class UsbDeviceSettings(
    val gainTenthsDb: Int = -1,
    val digitalAgc: Boolean = false,
    val ppm: Int = 0,
    val biasTee: Boolean = false,
    val directSampling: Int = 0,
    val offsetTuning: Boolean = false,
    val upconverterMHz: Double = 0.0,
    val sampleRate: Int = 0,
    val lnaState: Int = -1,
    val ifGain: Int = -1,
    val ifBandwidth: Int = 1536000,
    val ifMode: Int = 0,
    val antenna: Int = 0,
    val notchBroadcast: Boolean = false,
    val notchDab: Boolean = false,
    val hiZ: Boolean = false,
    val dcRemoval: Boolean = true,
    val iqBalance: Boolean = true,
) {
    fun forDevice(info: UsbSdrInfo): UsbDeviceSettings {
        val controls = visibleControls(info)
        val port = antenna.takeIf { Control.antenna in controls && it in 1..info.antennas.size } ?: 0
        val mode = ifMode.takeIf { Control.ifMode in controls && it in listOf(450000, 1620000, 2048000) } ?: 0
        val widths = usbBandwidths(mode)
        return copy(
            ifMode = mode,
            ifBandwidth = ifBandwidth.takeIf { it in widths } ?: widths.first(),
            lnaState = lnaState.takeIf { Control.lnaState in controls && it in 0..1 } ?: -1,
            ifGain = ifGain.takeIf { Control.ifGain in controls && it in 0..59 } ?: -1,
            gainTenthsDb = if (gainTenthsDb == -1 || Control.tunerGain !in controls) -1
                else info.gains.minBy { abs(it.toLong() - gainTenthsDb) },
            biasTee = biasTee && Control.biasTee in controls,
            directSampling = directSampling.takeIf { it in 0..2 && Control.directSampling in controls } ?: 0,
            antenna = port,
            hiZ = Control.hiZ in controls && (hiZ || info.antennas.getOrNull(port - 1) == "Hi-Z"),
            upconverterMHz = upconverterMHz.takeIf { Control.upconverter in controls && it in -10000.0..10000.0 } ?: 0.0,
            sampleRate = sampleRate.takeIf { it in info.sampleRates }
                ?: if (info.kind == "sdrplay") info.sampleRates.lastOrNull() ?: 0 else info.sampleRates.firstOrNull() ?: 0,
        )
    }

    fun encode(): String = listOf(
        "\"gainTenthsDb\":$gainTenthsDb",
        "\"digitalAgc\":$digitalAgc",
        "\"ppm\":$ppm",
        "\"biasTee\":$biasTee",
        "\"directSampling\":$directSampling",
        "\"offsetTuning\":$offsetTuning",
        "\"upconverterMHz\":$upconverterMHz",
        "\"sampleRate\":$sampleRate",
        "\"lnaState\":$lnaState",
        "\"ifGain\":$ifGain",
        "\"ifBandwidth\":$ifBandwidth",
        "\"ifMode\":$ifMode",
        "\"antenna\":$antenna",
        "\"notchBroadcast\":$notchBroadcast",
        "\"notchDab\":$notchDab",
        "\"hiZ\":$hiZ",
        "\"dcRemoval\":$dcRemoval",
        "\"iqBalance\":$iqBalance",
    ).joinToString(",", "{", "}")

    companion object {
        fun decode(json: String): UsbDeviceSettings = runCatching {
            with(UsbJson(json)) {
                UsbDeviceSettings(
                    gainTenthsDb = text("gainTenthsDb").toIntOrNull() ?: -1,
                    digitalAgc = text("digitalAgc").toBooleanStrictOrNull() ?: false,
                    ppm = text("ppm").toIntOrNull() ?: 0,
                    biasTee = text("biasTee").toBooleanStrictOrNull() ?: false,
                    directSampling = text("directSampling").toIntOrNull() ?: 0,
                    offsetTuning = text("offsetTuning").toBooleanStrictOrNull() ?: false,
                    upconverterMHz = text("upconverterMHz").toDoubleOrNull() ?: 0.0,
                    sampleRate = text("sampleRate").toIntOrNull() ?: 0,
                    lnaState = text("lnaState").toIntOrNull() ?: -1,
                    ifGain = text("ifGain").toIntOrNull() ?: -1,
                    ifBandwidth = text("ifBandwidth").toIntOrNull() ?: 1536000,
                    ifMode = text("ifMode").toIntOrNull() ?: 0,
                    antenna = text("antenna").toIntOrNull() ?: 0,
                    notchBroadcast = text("notchBroadcast").toBooleanStrictOrNull() ?: false,
                    notchDab = text("notchDab").toBooleanStrictOrNull() ?: false,
                    hiZ = text("hiZ").toBooleanStrictOrNull() ?: false,
                    dcRemoval = text("dcRemoval").toBooleanStrictOrNull() ?: true,
                    iqBalance = text("iqBalance").toBooleanStrictOrNull() ?: true,
                )
            }
        }.getOrDefault(UsbDeviceSettings())
    }
}
