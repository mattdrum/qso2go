// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupValidationTest {
    @Test fun callsignsAllowPrefixesAndPortableSuffixes() {
        for (call in listOf("K4MBD", "W1AW", "2E0ABC", "VE3XYZ/P", "DL/K4MBD", " k4-mbd ")) {
            assertTrue(call, SetupValidation.isPlausibleCallsign(call))
        }
        for (call in listOf("ABC", "1234", "", "K4", "K4MBD/", "W1//AW")) {
            assertTrue(call, !SetupValidation.isPlausibleCallsign(call))
        }
    }

    @Test fun normalizationAllowsPartialInputAndCapsLength() {
        assertEquals("F", SetupValidation.normalizeGridInput(" f "))
        assertEquals("FN42pr", SetupValidation.normalizeGridInput(" fn42PR12 "))
        assertEquals("ZZ99yz", SetupValidation.normalizeGridInput("zz99YZ"))
    }

    @Test fun validatesTheWholeGridBeforeFinishing() {
        for (grid in listOf("EM86", " fn42PR ", "rr99xx")) {
            assertTrue(SetupValidation.isValidGridInput(grid))
            assertTrue(SetupValidation.canFinish("W1AW", grid))
        }
        for (grid in listOf("", "SM73", "FN42p", "FN42yy", "FN42pr12")) {
            assertTrue(!SetupValidation.isValidGridInput(grid))
            assertTrue(!SetupValidation.canFinish("W1AW", grid))
        }
        assertTrue(!SetupValidation.canFinish("K4", "EM86"))
    }
}
