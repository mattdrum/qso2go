// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import com.drummonds.qso2go.map.GridStatus
import com.drummonds.qso2go.map.MapFilter
import com.drummonds.qso2go.map.buildGridMap
import com.drummonds.qso2go.map.logQsosFromAdif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Ft4ModeTest {
    private val context = ReceiveContext("40m", "FT4", "7.0475", "12:00:07")

    @Test fun parsesFt4MessagesAndNativeDetails() {
        val raw = "CQ K1ABC FN42\nK1ABC W9XYZ R-08"
        val (cq, reply) = attachFt8Details(context.parse(raw), raw, "\t0.2\t1500\n\t-0.1\t1501")
        assertEquals("FT4", cq.mode)
        assertEquals("7.0475", cq.dialMhz)
        assertEquals("K1ABC", cq.callsign)
        assertEquals("FN42", cq.grid)
        assertEquals(1500, cq.audioHz)
        assertNull(cq.snrDb)
        assertEquals(0.2, cq.dtSec!!, 0.0)
        assertEquals("W9XYZ", reply.callsign)
        assertEquals("R-08", reply.report)
        assertTrue(context.parse("no decode").isEmpty())
    }

    @Test fun plotsFt4GridAndFiltersByMode() {
        val row = context.parse("CQ K1ABC FN42").single()
        val gridMap = buildGridMap(listOf(row), "", null, "", MapFilter(mode = "FT4"), 0, null)
        assertEquals(GridStatus.CQ, gridMap.cells["FN42"]?.liveStatus)
        assertEquals("FT4", gridMap.stations.single().mode)
    }

    @Test fun ft4DirectedMessagesMatchRecipientOnly() {
        val row = context.parse("K1ABC W9XYZ -08").single()
        assertTrue(isDirectedToMe(row, "K1ABC/P"))
        assertFalse(isDirectedToMe(row, "W9XYZ"))
        assertFalse(isDirectedToMe(context.parse("CQ K1ABC FN42").single(), "K1ABC"))
    }

    @Test fun adifExportsFt4AsAnMfskSubmodeAndTheMapReadsItAsFt4() {
        val row = context.parse("CQ K1ABC FN42").single()
        val entry = qsoFromHeard(row, "40m", "7.0475", "20261214", "FT4", "12:00:07", "FN42")!!
        val adif = entry.toAdif()
        assertEquals("MFSK", parseAdifFields(adif)["MODE"])
        assertEquals("FT4", parseAdifFields(adif)["SUBMODE"])
        assertEquals("FT4", logQsosFromAdif(adif).single().mode)
    }
}
