// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

data class ModeFamily(
    val id: String,
    val label: String,
    val modes: List<String>,
    val defaultMode: String,
)

object ModeFamilies {
    val all: List<ModeFamily> = listOf(
        ModeFamily("WSJT-X", "WSJT-X", listOf("FT8", "FT4"), "FT8"),
        ModeFamily("JS8", "JS8", listOf("JS8"), "JS8"),
        ModeFamily("PSK", "PSK", listOf("PSK31"), "PSK31"),
        ModeFamily("CW", "CW", listOf("CW"), "CW"),
    )

    fun familyOf(mode: String): ModeFamily? = all.firstOrNull { mode in it.modes }

    fun available(band: String): List<ModeFamily> {
        val offered = modesOn(band)
        return all.filter { family -> family.modes.any { it in offered } }
    }

    fun modesIn(family: ModeFamily, band: String): List<String> {
        val offered = modesOn(band)
        return family.modes.filter { it in offered }.ifEmpty { family.modes }
    }

    fun defaultModeFor(family: ModeFamily, band: String): String {
        val offered = modesIn(family, band)
        return if (family.defaultMode in offered) family.defaultMode else offered.first()
    }

    fun showsModePicker(family: ModeFamily, band: String): Boolean =
        modesIn(family, band).size > 1

    fun modeAfterFamilyChange(family: ModeFamily, band: String): String =
        defaultModeFor(family, band)

    private const val ALL_SPEEDS = "All speeds"
    val js8Choices: List<String> = listOf(ALL_SPEEDS, "Normal", "Fast", "Turbo", "Slow", "Ultra")

    fun js8ChoiceFor(speeds: Set<String>): String = when {
        speeds == allJs8Speeds -> ALL_SPEEDS
        speeds.size == 1 && speeds.first() in allJs8Speeds -> speeds.first()
        else -> "Custom"
    }

    fun js8SpeedsFor(choice: String): Set<String> =
        if (choice in allJs8Speeds) setOf(choice) else allJs8Speeds
}
