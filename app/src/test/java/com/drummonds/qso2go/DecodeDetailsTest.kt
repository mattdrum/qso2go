// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class DecodeDetailsTest {
    @Test fun matchesMeasurementsByTextAndOccurrence() {
        val cq = parseHeardDecode("CQ K4ABC EM73", "12:00:00", mode = "FT8")!!
        val directed = parseHeardDecode("K4ABC N5RML -07", "12:00:00", mode = "FT8")!!
        val js8 = parseHeardDecode("K4ABC: N5RML HELLO", "12:00:00", mode = "JS8")!!
        val raw = "cq k4abc em73\nK4ABC N5RML -07\nCQ K4ABC EM73\n"
        val details = "-19\t0.3\t1421\n-8\t-0.1\t577\n-22\tbad\t1423"

        assertEquals(
            listOf(directed.copy(snrDb = -8, dtSec = -0.1, audioHz = 577),
                cq.copy(snrDb = -19, dtSec = 0.3, audioHz = 1421),
                cq.copy(snrDb = -22, audioHz = 1423), js8),
            attachFt8Details(listOf(directed, cq, cq, js8), raw, details),
        )
    }

    @Test fun leavesMeasurementsUnknownWhenLineCountsDisagree() {
        val decode = parseHeardDecode("CQ K4ABC EM73", "12:00:00", mode = "FT8")!!
        assertEquals(listOf(decode), attachFt8Details(listOf(decode), "${decode.text}\nCQ N5RML EM40", "-7\t0.1\t452"))
    }
}
