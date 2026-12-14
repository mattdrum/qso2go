// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import java.util.Locale

data class AppSettings(
    val callsign: String = "",
    val grid: String = "",
    val gridFromLocation: Boolean = false,
    val defaultInput: String = "Public SDR",
    val defaultBand: String = "20m",
    val defaultMode: String = "FT8",
    val nightMode: Boolean = false,
    val keepScreenOn: Boolean = false,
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
            defaultInput = prefs.getString("defaultInput", defaults.defaultInput) ?: defaults.defaultInput,
            defaultBand = prefs.getString("defaultBand", defaults.defaultBand) ?: defaults.defaultBand,
            defaultMode = prefs.getString("defaultMode", defaults.defaultMode) ?: defaults.defaultMode,
            nightMode = prefs.getBoolean("nightMode", defaults.nightMode),
            keepScreenOn = prefs.getBoolean("keepScreenOn", defaults.keepScreenOn),
            autoReconnect = prefs.getBoolean("autoReconnect", defaults.autoReconnect),
            dropAlertSound = prefs.getBoolean("dropAlertSound", defaults.dropAlertSound),
            dropAlertVibrate = prefs.getBoolean("dropAlertVibrate", defaults.dropAlertVibrate),
            historyLimit = prefs.getInt("historyLimit", defaults.historyLimit),
            firstRunDone = prefs.getBoolean("firstRunDone", defaults.firstRunDone),
            compactHistory = prefs.getBoolean("compactHistory", defaults.compactHistory),
            groupByCallsign = prefs.getBoolean("groupByCallsign", defaults.groupByCallsign),
            js8HideHeartbeats = prefs.getBoolean("js8HideHeartbeats", defaults.js8HideHeartbeats),
            js8HideAutoReplies = prefs.getBoolean("js8HideAutoReplies", defaults.js8HideAutoReplies),
            js8HideFragments = prefs.getBoolean("js8HideFragments", defaults.js8HideFragments),
            rxOffsetHz = prefs.getInt("rxOffsetHz", defaults.rxOffsetHz).coerceIn(100, 2900),
        )
    }

    fun save(context: Context, settings: AppSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("callsign", settings.callsign)
            .putString("grid", settings.grid)
            .putBoolean("gridFromLocation", settings.gridFromLocation)
            .putString("defaultInput", settings.defaultInput)
            .putString("defaultBand", settings.defaultBand)
            .putString("defaultMode", settings.defaultMode)
            .putBoolean("nightMode", settings.nightMode)
            .putBoolean("keepScreenOn", settings.keepScreenOn)
            .putBoolean("autoReconnect", settings.autoReconnect)
            .putBoolean("dropAlertSound", settings.dropAlertSound)
            .putBoolean("dropAlertVibrate", settings.dropAlertVibrate)
            .putInt("historyLimit", settings.historyLimit)
            .putBoolean("firstRunDone", settings.firstRunDone)
            .putBoolean("compactHistory", settings.compactHistory)
            .putBoolean("groupByCallsign", settings.groupByCallsign)
            .putBoolean("js8HideHeartbeats", settings.js8HideHeartbeats)
            .putBoolean("js8HideAutoReplies", settings.js8HideAutoReplies)
            .putBoolean("js8HideFragments", settings.js8HideFragments)
            .putInt("rxOffsetHz", settings.rxOffsetHz)
            .apply()
    }
}

internal fun normalizeCallsign(value: String): String =
    value.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' || it == '/' }.take(12)

private val maidenheadGrid = Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?")

internal fun isValidGrid(value: String): Boolean =
    maidenheadGrid.matches(value.trim().uppercase(Locale.ROOT))

internal fun isAddressedToStation(item: HeardDecode, callsign: String): Boolean {
    if (callsign.isBlank()) return false
    val message = item.text.trim()
    val directed = when (item.mode) {
        "FT8" -> message
        "JS8" -> {
            if (!message.substringBefore(' ').endsWith(':')) return false
            message.substringAfter(':').trimStart().substringBefore('>')
        }
        else -> return false
    }
    return directed.takeWhile { !it.isWhitespace() }.trim('<', '>').equals(callsign, ignoreCase = true)
}
