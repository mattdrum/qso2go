// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class AdifEditTest {
    private val first = "<call:4>K1AA<comment:14:S>See <EOR> here<APP_QSO2GO_MANUAL_UTC:1>Y<EOR>"
    private val second = "<CALL:4>K2BB<MODE:3>FT8<EOR>"

    @Test
    fun parsesTypedFieldsAndRoundTripsLiteralEndMarkerInComment() {
        val fields = parseAdifFields(first)
        assertEquals(listOf("CALL", "COMMENT", "APP_QSO2GO_MANUAL_UTC"), fields.keys.toList())
        assertEquals("See <EOR> here", fields["COMMENT"])
        assertEquals(
            "<CALL:4>K1AA<COMMENT:14>See <EOR> here<APP_QSO2GO_MANUAL_UTC:1>Y<EOR>",
            buildAdifRecord(fields + ("GRIDSQUARE" to " ")),
        )
        assertEquals(fields, parseAdifFields(buildAdifRecord(fields)))
    }

    @Test
    fun replacesAndDeletesByStoredOrder() {
        val stored = first + "\n" + second
        val fields = parseAdifFields(splitAdifRecords(stored)[0])
        fields["CALL"] = "K3CC"
        val updated = replaceAdifRecord(stored, 0, buildAdifRecord(fields))
        val records = splitAdifRecords(updated)
        assertEquals(2, records.size)
        assertEquals(fields, parseAdifFields(records[0]))
        assertEquals("Y", parseAdifFields(records[0])["APP_QSO2GO_MANUAL_UTC"])
        assertEquals(second, records[1].trimStart() + "<EOR>")
        assertEquals(second, deleteAdifRecord(updated, 0).trimStart())
        assertEquals(stored, replaceAdifRecord(stored, -1, second))
        assertEquals(stored, deleteAdifRecord(stored, 2))
    }

    @Test
    fun exportsHeaderAndOneTerminatorPerRecord() {
        val exported = adifExportFile(splitAdifRecords(first + "\n" + second), "1.2.3", "20261214 123456")
        val header = "QSO2Go ADIF export\n<ADIF_VER:5>3.1.4\n<PROGRAMID:6>QSO2Go\n" +
            "<PROGRAMVERSION:5>1.2.3\n<CREATED_TIMESTAMP:15>20261214 123456\n<EOH>\n"
        assertEquals(header + first + "\n" + second + "\n", exported)
        val records = splitAdifRecords(exported.removePrefix(header))
        assertEquals(listOf("K1AA", "K2BB"), records.map { parseAdifFields(it)["CALL"] })
        assertEquals("See <EOR> here", parseAdifFields(records.first())["COMMENT"])
        assertEquals(header, adifExportFile(emptyList(), "1.2.3", "20261214 123456"))
    }
}
