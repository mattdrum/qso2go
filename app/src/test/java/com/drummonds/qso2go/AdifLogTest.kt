// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdifLogTest {
    @Test
    fun manualFt8LogUsesDialBandAndReceivedFields() {
        val heard = HeardDecode("12:34:45", "CQ DX OA4ENG FH17", "OA4ENG", "FH17", null)
        val qso = qsoFromHeard(heard, band = "20m", dialMhz = "14.074", dateUtc = "20261008", timeUtc = "12:35:00")!!
        val adif = qso.toAdif()
        assertEquals("OA4ENG", qso.callsign)
        assertEquals("14.074", qso.freqMhz)
        assertEquals("20m", qso.band)
        assertTrue(adif.contains("<CALL:6>OA4ENG"))
        assertTrue(adif.contains("<MODE:3>FT8"))
        assertTrue(adif.contains("<QSO_DATE:8>20261008"))
        assertTrue(adif.contains("<APP_QSO2GO_MANUAL_UTC:1>Y"))
        assertFalse(adif.contains("RST_SENT"))
    }

    @Test
    fun decodedReportIsNotOurReceivedReport() {
        val heard = HeardDecode("12:34:45", "SP9UPH F6DQZ +17", "F6DQZ", null, "+17")
        val qso = qsoFromHeard(heard, band = "20m", dialMhz = "14.074", dateUtc = "20261008", timeUtc = "12:35:00")!!
        assertEquals(null, qso.rstRcvd)
        assertFalse(qso.toAdif().contains("RST_RCVD"))
        assertFalse(qso.toAdif().contains("RST_SENT"))
    }

    @Test
    fun js8QsoCommentRetainsUnverifiedFrameWarning() {
        val heard = HeardDecode("12:34:45", "OQ8MPV/P: H36BZB/P SNR? -27", "OQ8MPV/P", "EM40", "-27", mode = "JS8")
        val qso = qsoFromHeard(heard, "40m", "7.078", "20261011", "JS8", timeUtc = "12:36:00")!!
        val adif = qso.toAdif()
        assertTrue(adif.contains("<TIME_ON:6>123600"))
        assertFalse(adif.contains("GRIDSQUARE"))
        assertTrue(adif.contains("JS8 frame (unverified): OQ8MPV/P: H36BZB/P SNR? -27"))
        assertFalse(adif.contains("RST_RCVD"))
    }

    @Test
    fun confirmedGridOnlyAndUtcDateTimeAreExplicit() {
        val heard = HeardDecode("23:59:55", "N5RML: HB EM40", "N5RML", "EM40", null, mode = "JS8")
        val qso = qsoFromHeard(heard, "40m", "7.078", "20261012", "JS8", timeUtc = "00:01:00", gridConfirmed = "EM40")!!
        val adif = qso.toAdif()
        assertTrue(adif.contains("<QSO_DATE:8>20261012<TIME_ON:6>000100"))
        assertTrue(adif.contains("<GRIDSQUARE:4>EM40"))
        assertEquals(null, qsoFromHeard(heard, "40m", "7.078", "20261012", "JS8", timeUtc = ""))
        assertEquals(null, qsoFromHeard(heard, "40m", "7.078", "20261032", "JS8", timeUtc = "00:01:00"))
        assertEquals(null, qsoFromHeard(heard, "40m", "7.078", "20261012", "JS8", timeUtc = "25:01:00"))
        assertEquals(null, qsoFromHeard(heard, "40m", "7.078", "20261012", "JS8", timeUtc = "00:01:00", gridConfirmed = "ZZ99"))
    }

    @Test
    fun legacyCommentCannotSpoofManualUtcMarker() {
        val legacy = "<CALL:5>N5RML<COMMENT:26><APP_QSO2GO_MANUAL_UTC:1>Y"
        assertFalse(hasAdifManualUtcMarker(legacy))
        val newer = qsoFromHeard(
            HeardDecode("23:59:55", "N5RML: HB EM40", "N5RML", "EM40", null),
            "40m", "7.078", "20261012", "JS8", timeUtc = "00:01:00",
        )!!.toAdif().removeSuffix("<EOR>")
        assertTrue(hasAdifManualUtcMarker(newer))
    }

    @Test
    fun eorInsideLegacyCommentCannotCreateConfirmedRecord() {
        val legacy = "<CALL:5>N5RML<COMMENT:31><EOR><APP_QSO2GO_MANUAL_UTC:1>Y<EOR>"
        val records = splitAdifRecords(legacy)
        assertEquals(1, records.size)
        assertFalse(hasAdifManualUtcMarker(records.single()))
        val second = qsoFromHeard(
            HeardDecode("00:00:00", "N5RML: HB EM40", "N5RML", null, null),
            "40m", "7.078", "20261012", "JS8", timeUtc = "00:01:00",
        )!!.toAdif()
        val mixed = splitAdifRecords(legacy + second)
        assertEquals(2, mixed.size)
        assertFalse(hasAdifManualUtcMarker(mixed[0]))
        assertTrue(hasAdifManualUtcMarker(mixed[1]))
    }

    @Test
    fun cannotLogAnUnparsedDecode() {
        val unknown = HeardDecode("12:34:45", "<...> RR73", null, null, null)
        assertEquals(null, qsoFromHeard(unknown, "20m", "14.074", "20261008", timeUtc = "12:35:00"))
    }
}
