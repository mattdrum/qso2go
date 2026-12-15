// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeFamiliesTest {
    private val wsjt = ModeFamilies.all.first()

    @Test fun listsOnlyDecodedModesInPickerOrder() {
        assertEquals(listOf("WSJT-X", "JS8", "PSK", "CW"), ModeFamilies.all.map { it.id })
        assertEquals(
            listOf(listOf("FT8", "FT4"), listOf("JS8"), listOf("PSK31"), listOf("CW")),
            ModeFamilies.all.map { it.modes },
        )
        for (family in ModeFamilies.all) {
            for (mode in family.modes) assertEquals(family, ModeFamilies.familyOf(mode))
        }
        assertNull(ModeFamilies.familyOf("WSPR"))
        assertNull(ModeFamilies.familyOf("RTTY"))
    }

    @Test fun allFamiliesRemainAvailableWhenOnlyFt4IsMissing() {
        assertEquals(ModeFamilies.all, ModeFamilies.available("20m"))
        assertEquals(ModeFamilies.all, ModeFamilies.available("160m"))
        assertTrue(ModeFamilies.available("unknown").isEmpty())
    }

    @Test fun filtersModesInFamilyOrderAndFallsBackWhenBandIsUnknown() {
        assertEquals(listOf("FT8", "FT4"), ModeFamilies.modesIn(wsjt, "40m"))
        assertEquals(listOf("FT8"), ModeFamilies.modesIn(wsjt, "160m"))
        assertEquals(wsjt.modes, ModeFamilies.modesIn(wsjt, "unknown"))
    }

    @Test fun usesPreferredModeOnlyWhenAvailable() {
        val prefersFt4 = wsjt.copy(defaultMode = "FT4")
        assertEquals("FT4", ModeFamilies.defaultModeFor(prefersFt4, "20m"))
        assertEquals("FT8", ModeFamilies.defaultModeFor(prefersFt4, "160m"))
    }

    @Test fun showsModePickerOnlyForMultipleOfferedModes() {
        assertEquals(listOf(wsjt), ModeFamilies.all.filter { ModeFamilies.showsModePicker(it, "20m") })
        assertFalse(ModeFamilies.showsModePicker(wsjt, "160m"))
    }

    @Test fun changingFamilySelectsItsBandDefault() {
        assertEquals(
            listOf("FT8", "JS8", "PSK31", "CW"),
            ModeFamilies.all.map { ModeFamilies.modeAfterFamilyChange(it, "20m") },
        )
        assertEquals("FT8", ModeFamilies.modeAfterFamilyChange(wsjt.copy(defaultMode = "FT4"), "160m"))
    }

    @Test fun speedChoicesRoundTrip() {
        assertEquals(
            listOf("All speeds", "Normal", "Fast", "Turbo", "Slow", "Ultra"),
            ModeFamilies.js8Choices,
        )
        for (choice in ModeFamilies.js8Choices) {
            val speeds = ModeFamilies.js8SpeedsFor(choice)
            assertEquals(if (choice == "All speeds") allJs8Speeds else setOf(choice), speeds)
            assertEquals(choice, ModeFamilies.js8ChoiceFor(speeds))
        }
    }

    @Test fun customIsALabelAndUnknownChoicesEnableAllSpeeds() {
        assertEquals("Custom", ModeFamilies.js8ChoiceFor(setOf("Normal", "Fast")))
        assertEquals(allJs8Speeds, ModeFamilies.js8SpeedsFor("unknown"))
    }
}
