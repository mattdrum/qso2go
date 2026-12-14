// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToMeTest {
    private val myCall = "K4MBD"

    private fun decode(text: String, mode: String = "FT8") =
        HeardDecode("12:00:00", text, null, null, null, mode = mode)

    @Test fun ft8MatchesOnlyTheFirstCallsignField() {
        for (message in listOf(
            "K4MBD W9XYZ -10",
            "<K4MBD> W9XYZ RR73",
            "K4MBD/P W9XYZ FN42",
            "DL/K4MBD W9XYZ -05",
            "K4MBD/QRP W9XYZ FN42",
            "<K4MBD> PJ4/KA1ABC RR73",
            "K4MBD <W9XYZ> -09",
            "k4mbd w9xyz",
        )) {
            assertTrue(message, isDirectedToMe(decode(message), myCall))
        }
        for (message in listOf("W9XYZ K4MBD -10", "CQ K4MBD FN42", "CQ DX K4MBD", "QRZ K4MBD", "DE K4MBD")) {
            assertFalse(message, isDirectedToMe(decode(message), myCall))
        }
        assertTrue(isDirectedToMe(decode("<PJ4/K1ABC> W9XYZ RR73"), "K1ABC"))
        assertTrue(isDirectedToMe(decode("K4MBD W9XYZ -10", "FT4"), "dl/k4mbd/p"))
        assertFalse(isDirectedToMe(decode("K4MBD W9XYZ -10"), "  "))
    }

    @Test fun js8MatchesOnlyTheRecipient() {
        for (message in listOf("KN4CRD: K4MBD HOW COPY?", "KN4CRD: @K4MBD TNX", "KN4CRD: K4MBD>HELLO")) {
            assertTrue(message, isDirectedToMe(decode(message, "JS8"), myCall))
        }
        for (message in listOf(
            "K4MBD: KN4CRD TNX",
            "KN4CRD: @ALLCALL HELLO K4MBD",
            "VE7NHW: @HB HEARTBEAT EM44",
            "KN4CRD: W9XYZ TELL K4MBD HELLO",
        )) {
            assertFalse(message, isDirectedToMe(decode(message, "JS8"), myCall))
        }
    }

    @Test fun freeTextMatchesWholeCallOutsideTheSenderPosition() {
        for (mode in listOf("CW", "PSK31")) {
            assertTrue(isDirectedToMe(decode("Hello, k4mbd/p! de W9XYZ", mode), myCall))
            assertFalse(isDirectedToMe(decode("HELLO XK4MBD de k4mbd", mode), myCall))
            assertTrue(isSentByMe(decode("W9XYZ DE K4MBD/P", mode), myCall))
        }
    }

    @Test fun filterKeepsOwnMessagesInMatchingConversations() {
        val js8Incoming = decode("KN4CRD: K4MBD HOW COPY?", "JS8")
        val js8Reply = decode("K4MBD/P: KN4CRD TNX", "JS8")
        val ft8Incoming = decode("K4MBD W9XYZ -10")
        val ft8Reply = decode("<W9XYZ/QRP> K4MBD R-08")
        val otherOutgoing = decode("W1AW K4MBD -09")
        val cq = decode("CQ K4MBD FN42")
        assertTrue(isSentByMe(js8Reply, myCall))
        assertTrue(isSentByMe(ft8Reply, myCall))
        assertFalse(isSentByMe(ft8Incoming, myCall))
        assertEquals(
            listOf(js8Reply, ft8Incoming, js8Incoming, ft8Reply),
            filterToMe(listOf(otherOutgoing, js8Reply, cq, ft8Incoming, js8Incoming, ft8Reply), myCall),
        )
    }
}
