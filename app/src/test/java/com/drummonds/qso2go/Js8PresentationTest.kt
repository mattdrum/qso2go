package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class Js8PresentationTest {
    @Test fun encodedFrameIsNotPresentedAsReadableMessage() {
        assertEquals("Raw JS8 frame: 2TREGJ8BOQDU", displayHeardText("2TREGJ8BOQDU", "JS8"))
    }

    @Test fun capturedUtcDateHasNoOffsetSuffix() {
        assertEquals("20261011", utcDateAt(java.time.Instant.parse("2026-10-11T05:50:07Z").toEpochMilli()))
    }

    @Test fun syntacticallyUnpackedJs8IsLabeledUnverified() {
        assertEquals("JS8 frame (unverified): OQ8MPV/P: H36BZB/P SNR? -27",
            displayHeardText("OQ8MPV/P: H36BZB/P SNR? -27", "JS8"))
        assertEquals("unverified call: OQ8MPV/P", displayHeardCall("OQ8MPV/P", "JS8"))
    }

    @Test fun logResultKeepsNoDecodeAndLabelsEachFrame() {
        assertEquals("no decode", displayJs8DecodeResult("no decode"))
        assertEquals("JS8 frame (unverified): KN4CRD: @ALLCALL 73\nRaw JS8 frame: 2TREGJ8BOQDU",
            displayJs8DecodeResult("KN4CRD: @ALLCALL 73\n2TREGJ8BOQDU"))
    }

    @Test fun readableMessageIsUnchanged() {
        assertEquals("JS8 frame (unverified): N5RML: HB EM40", displayHeardText("N5RML: HB EM40", "JS8"))
        assertEquals("TESTTEST1234", displayHeardText("TESTTEST1234", "FT8"))
    }
}
