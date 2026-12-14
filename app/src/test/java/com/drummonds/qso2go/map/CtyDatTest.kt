// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import java.io.File
import org.junit.Assert.*
import org.junit.Test

internal fun mapAsset(name: String): File =
    File("src/main/assets/map", name).takeIf(File::isFile) ?: File("app/src/main/assets/map", name)

class CtyDatTest {
    @Test fun aliasesExactCallsOverridesAndWaePriority() {
        val cty = CtyDat.parse(
            """
            WAE Region: 1: 2: EU: 10: 20: 0: *WZ:
                WZ,K,=EXACTCALL;
            Official Region: 5: 8: NA: 40: 90: 5: K:
                K,K4,K7(3)[6],K8{OC}~5~,
                =EXACTCALL(4)[7]<12.5/-142.5>{AS}~-9~;
            Other Region: 6: 9: NA: 15: 40: 4: N:
                N;
            """.trimIndent(),
        )
        assertEquals("WZ", cty.entities.first().primaryPrefix)
        assertEquals("WAE Region", cty.lookup("WZ1AB")!!.entity.name)
        assertEquals("Official Region", cty.lookup("K9ABC")!!.entity.name)
        assertEquals("K4", cty.lookup("K4ABC")!!.matched)
        assertEquals("K7", cty.lookup("K4ABC/7")!!.matched)
        assertEquals("K8", cty.lookup("K4ABC/K8")!!.matched)
        assertEquals("K4", cty.lookup("K4ABC/QRP")!!.matched)
        val exact = cty.lookup("<exactcall>")!!
        assertEquals("Official Region", exact.entity.name)
        assertEquals("EXACTCALL", exact.matched)
        assertEquals(12.5, exact.lat, 0.0)
        assertEquals(142.5, exact.lon, 0.0)
        assertEquals(-90.0, cty.lookup("K1ABC")!!.lon, 0.0)
        assertNull(cty.lookup("QQ9ABC"))
    }

    @Test fun bundledEntityNamesAndPortableCalls() {
        val cty = CtyDat.parse(mapAsset("cty.dat").readText())
        val calls = mapOf(
            "K4MBD" to "United States", "VE3ABC" to "Canada", "JA1XYZ" to "Japan",
            "G4ABC" to "England", "DL1ABC" to "Fed. Rep. of Germany", "VK2ABC" to "Australia",
            "KH6/K4MBD" to "Hawaii", "K4MBD/P" to "United States", "ZL2ABC" to "New Zealand",
        )
        calls.forEach { (call, entity) -> assertEquals(call, entity, cty.lookup(call)?.entity?.name) }
        assertTrue(cty.lookup("JA1XYZ")!!.lon > 100)
    }
}
