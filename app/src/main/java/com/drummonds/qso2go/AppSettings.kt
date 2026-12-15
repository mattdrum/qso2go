// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import java.util.Locale

internal val allJs8Speeds = setOf("Slow", "Normal", "Fast", "Turbo", "Ultra")

internal fun normalizeJs8Speeds(speeds: Set<String>?): Set<String> =
    speeds?.intersect(allJs8Speeds)?.takeIf { it.isNotEmpty() } ?: allJs8Speeds

internal fun toggleJs8Speed(speeds: Set<String>, speed: String): Set<String> = when {
    speed !in allJs8Speeds -> speeds
    speed !in speeds -> speeds + speed
    speeds.size > 1 -> speeds - speed
    else -> speeds
}

internal val skimChannelChoices = listOf(4, 8, 12)
internal val skimTimeoutChoices = listOf(15, 30, 60, 120)

data class AppSettings(
    val callsign: String = "",
    val grid: String = "",
    val gridFromLocation: Boolean = false,
    val defaultInput: String = SourcePolicy.MIC,
    val usbGainTenthsDb: Int = -1,
    val usbPpm: Int = 0,
    val usbBiasTee: Boolean = false,
    val usbAntenna: Int = 0,
    val usbDirectSampling: Int = 0,
    val usbUpconverterMHz: Double = 0.0,
    val defaultBand: String = "20m",
    val defaultMode: String = "FT8",
    val nightMode: Boolean = false,
    val keepScreenOnWhileReceiving: Boolean = true,
    val autoReconnect: Boolean = true,
    val dropAlertSound: Boolean = true,
    val dropAlertVibrate: Boolean = true,
    val historyLimit: Int = 500,
    val firstRunDone: Boolean = false,
    val compactHistory: Boolean = true,
    val groupByCallsign: Boolean = true,
    val js8HideHeartbeats: Boolean = true,
    val js8HideAutoReplies: Boolean = true,
    val js8HideFragments: Boolean = true,
    val rxOffsetHz: Int = 1500,
    val rxFilterOn: Boolean = false,
    val alertToMeSound: Boolean = false,
    val alertToMeVibrate: Boolean = false,
    val js8Speeds: Set<String> = allJs8Speeds,
    val useLocalTime: Boolean = true,
    val waterfallCompact: Boolean = false,
    val pskAutoCenter: Boolean = true,
    val showTxPreview: Boolean? = null,
    val cwAuto: Boolean = true,
    val skimMaxChannels: Int = 8,
    val skimSilenceTimeoutS: Int = 30,
)

object SettingsStore {
    private const val PREFS = "qso2go_settings"

    fun load(context: Context): AppSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaults = AppSettings()
        return AppSettings(
            callsign = prefs.getString("callsign", defaults.callsign) ?: defaults.callsign,
            grid = prefs.getString("grid", defaults.grid) ?: defaults.grid,
            gridFromLocation = prefs.getBoolean("gridFromLocation", defaults.gridFromLocation),
            defaultInput = SourcePolicy.defaultSource(prefs.getString("defaultInputChoice", null), online = true),
            usbGainTenthsDb = prefs.getInt("usbGainTenthsDb", defaults.usbGainTenthsDb),
            usbPpm = prefs.getInt("usbPpm", defaults.usbPpm),
            usbBiasTee = prefs.getBoolean("usbBiasTee", defaults.usbBiasTee),
            usbAntenna = prefs.getInt("usbAntenna", defaults.usbAntenna).coerceIn(0, 3),
            usbDirectSampling = prefs.getInt("usbDirectSampling", defaults.usbDirectSampling),
            usbUpconverterMHz = parseUpconverterMHz(prefs.getString("usbUpconverterMHz", null).orEmpty())
                ?: defaults.usbUpconverterMHz,
            defaultBand = prefs.getString("defaultBand", defaults.defaultBand) ?: defaults.defaultBand,
            defaultMode = prefs.getString("defaultMode", defaults.defaultMode) ?: defaults.defaultMode,
            nightMode = prefs.getBoolean("nightMode", defaults.nightMode),
            keepScreenOnWhileReceiving = prefs.getBoolean("keepScreenOnWhileReceiving", defaults.keepScreenOnWhileReceiving),
            autoReconnect = prefs.getBoolean("autoReconnect", defaults.autoReconnect),
            dropAlertSound = prefs.getBoolean("dropAlertSound", defaults.dropAlertSound),
            dropAlertVibrate = prefs.getBoolean("dropAlertVibrate", defaults.dropAlertVibrate),
            alertToMeSound = prefs.getBoolean("alertToMeSound", defaults.alertToMeSound),
            alertToMeVibrate = prefs.getBoolean("alertToMeVibrate", defaults.alertToMeVibrate),
            historyLimit = prefs.getInt("historyLimit", defaults.historyLimit),
            firstRunDone = prefs.getBoolean("firstRunDone", defaults.firstRunDone),
            compactHistory = prefs.getBoolean("compactHistory", defaults.compactHistory),
            useLocalTime = prefs.getBoolean("useLocalTime", defaults.useLocalTime),
            waterfallCompact = prefs.getBoolean("waterfallCompact", defaults.waterfallCompact),
            pskAutoCenter = prefs.getBoolean("pskAutoCenter", defaults.pskAutoCenter),
            cwAuto = prefs.getBoolean("cwAuto", defaults.cwAuto),
            skimMaxChannels = prefs.getInt("skimMaxChannels", defaults.skimMaxChannels)
                .takeIf { it in skimChannelChoices } ?: defaults.skimMaxChannels,
            skimSilenceTimeoutS = prefs.getInt("skimSilenceTimeoutS", defaults.skimSilenceTimeoutS)
                .takeIf { it in skimTimeoutChoices } ?: defaults.skimSilenceTimeoutS,
            groupByCallsign = prefs.getBoolean("groupByCallsign", defaults.groupByCallsign),
            js8Speeds = normalizeJs8Speeds(prefs.getStringSet("js8Speeds", null)),
            js8HideHeartbeats = prefs.getBoolean("js8HideHeartbeats", defaults.js8HideHeartbeats),
            js8HideAutoReplies = prefs.getBoolean("js8HideAutoReplies", defaults.js8HideAutoReplies),
            js8HideFragments = prefs.getBoolean("js8HideFragments", defaults.js8HideFragments),
            showTxPreview = if (prefs.contains("showTxPreview")) prefs.getBoolean("showTxPreview", false) else null,
            rxOffsetHz = prefs.getInt("rxOffsetHz", defaults.rxOffsetHz).coerceIn(100, 2900),
            rxFilterOn = prefs.getBoolean("rxFilterOn", defaults.rxFilterOn),
        )
    }

    fun save(context: Context, settings: AppSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("callsign", settings.callsign)
            .putString("grid", settings.grid)
            .putBoolean("gridFromLocation", settings.gridFromLocation)
            .putString("defaultInputChoice", settings.defaultInput)
            .putInt("usbGainTenthsDb", settings.usbGainTenthsDb)
            .putInt("usbPpm", settings.usbPpm)
            .putBoolean("usbBiasTee", settings.usbBiasTee)
            .putInt("usbAntenna", settings.usbAntenna)
            .putInt("usbDirectSampling", settings.usbDirectSampling)
            .putString("usbUpconverterMHz", settings.usbUpconverterMHz.toString())
            .putString("defaultBand", settings.defaultBand)
            .putString("defaultMode", settings.defaultMode)
            .putBoolean("nightMode", settings.nightMode)
            .putBoolean("keepScreenOnWhileReceiving", settings.keepScreenOnWhileReceiving)
            .putBoolean("autoReconnect", settings.autoReconnect)
            .putBoolean("dropAlertSound", settings.dropAlertSound)
            .putBoolean("dropAlertVibrate", settings.dropAlertVibrate)
            .putBoolean("alertToMeSound", settings.alertToMeSound)
            .putBoolean("alertToMeVibrate", settings.alertToMeVibrate)
            .putInt("historyLimit", settings.historyLimit)
            .putBoolean("firstRunDone", settings.firstRunDone)
            .putBoolean("compactHistory", settings.compactHistory)
            .putBoolean("useLocalTime", settings.useLocalTime)
            .putBoolean("waterfallCompact", settings.waterfallCompact)
            .putBoolean("pskAutoCenter", settings.pskAutoCenter)
            .putBoolean("cwAuto", settings.cwAuto)
            .putInt("skimMaxChannels", settings.skimMaxChannels)
            .putInt("skimSilenceTimeoutS", settings.skimSilenceTimeoutS)
            .putBoolean("groupByCallsign", settings.groupByCallsign)
            .putStringSet("js8Speeds", normalizeJs8Speeds(settings.js8Speeds))
            .putBoolean("js8HideHeartbeats", settings.js8HideHeartbeats)
            .putBoolean("js8HideAutoReplies", settings.js8HideAutoReplies)
            .putBoolean("js8HideFragments", settings.js8HideFragments)
            .putInt("rxOffsetHz", settings.rxOffsetHz)
            .putBoolean("rxFilterOn", settings.rxFilterOn)
            .apply { settings.showTxPreview?.let { putBoolean("showTxPreview", it) } }
            .apply()
    }
}

internal fun normalizeCallsign(value: String): String =
    value.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' || it == '/' }.take(12)

private val maidenheadGrid = Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?")

internal fun isValidGrid(value: String): Boolean =
    maidenheadGrid.matches(value.trim().uppercase(Locale.ROOT))

internal fun isAddressedToStation(item: HeardDecode, callsign: String): Boolean =
    isDirectedToMe(item, callsign)

internal fun AppSettings.migrateUsb() = UsbDeviceSettings(
    gainTenthsDb = usbGainTenthsDb, ppm = usbPpm, biasTee = usbBiasTee, antenna = usbAntenna,
    directSampling = usbDirectSampling, upconverterMHz = usbUpconverterMHz,
)
