// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdifLogTest {
    @Test
    fun manualFt8LogUsesDialBandAndReceivedFields() {
        val heard = HeardDecode("12:34:45", "CQ DX OA4ENG FH17", "OA4ENG", "FH17", null)
        val qso = qsoFromHeard(heard, band = "20m", dialMhz = "14.074", dateUtc = "20261008")!!
        val adif = qso.toAdif()
        assertEquals("OA4ENG", qso.callsign)
        assertEquals("14.074", qso.freqMhz)
        assertEquals("20m", qso.band)
        assertTrue(adif.contains("<CALL:6>OA4ENG"))
        assertTrue(adif.contains("<MODE:3>FT8"))
        assertTrue(adif.contains("<QSO_DATE:8>20261008"))
        assertFalse(adif.contains("RST_SENT"))
    }

    @Test
    fun manualLogRetainsAReceivedReportButNeverFakesSentReport() {
        val heard = HeardDecode("12:34:45", "SP9UPH F6DQZ +17", "F6DQZ", null, "+17")
        val qso = qsoFromHeard(heard, band = "20m", dialMhz = "14.074", dateUtc = "20261008")!!
        assertEquals("+17", qso.rstRcvd)
        assertTrue(qso.toAdif().contains("<RST_RCVD:3>+17"))
        assertFalse(qso.toAdif().contains("RST_SENT"))
    }

    @Test
    fun cannotLogAnUnparsedDecode() {
        val unknown = HeardDecode("12:34:45", "<...> RR73", null, null, null)
        assertEquals(null, qsoFromHeard(unknown, "20m", "14.074", "20261008"))
    }
}
