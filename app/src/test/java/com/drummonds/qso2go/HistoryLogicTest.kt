// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryLogicTest {
    private fun row(text: String, time: String = "12:00:00", date: String = "20261010", mode: String = "JS8") =
        parseHeardDecode(text, time, mode = mode)!!.copy(utcDate = date)

    @Test fun classifiesJs8Frames() {
        val samples = mapOf(
            Js8Kind.Heartbeat to listOf("K4ABC: HB EM73", "K4ABC: @HB EM73", "K4ABC: N5RML HEARTBEAT SNR -07"),
            Js8Kind.AutoReply to listOf("K4ABC: ACK", "K4ABC: SNR +08", "K4ABC: @N5RML SNR -07",
                "K4ABC: N5RML ACK", "K4ABC: HEARING N5RML", "K4ABC: N5RML SNR -07"),
            Js8Kind.Fragment to listOf("2TREGJ8BOQDU", "K4ABC: X", "K4ABC: HE??O", "K4ABC: HE�LO",
                "K4ABC: HE\u0000LO", "K4ABC: HELLO (incomplete)", "JS8 frame (unverified): K4ABC: HELLO"),
            Js8Kind.BareCq to listOf("K4ABC: CQ", "K4ABC: CQ CQ CQ AP90"),
            Js8Kind.Message to listOf("K4ABC: N5RML HELLO", "K4ABC: CQ ANYONE AROUND?", "K4ABC: N5RML SNR?"),
        )
        samples.forEach { (kind, frames) -> frames.forEach { assertEquals(it, kind, classifyJs8(it)) } }
    }

    @Test fun filtersOnlyJs8AndCountsBareCqAsNonMessage() {
        val heartbeat = row("K4ABC: HB EM73")
        val ack = row("K4ABC: ACK")
        val fragment = row("2TREGJ8BOQDU")
        val bareCq = row("K4ABC: CQ EM73")
        val message = row("K4ABC: N5RML HELLO")
        val ft8 = row("CQ K4ABC EM73", mode = "FT8")
        val rows = listOf(heartbeat, ack, fragment, bareCq, message, ft8)
        assertEquals(listOf(message, ft8) to 4, applyJs8Filter(rows, HistoryFilter(true, true, true)))
        assertEquals(listOf(heartbeat, ack, message, ft8) to 2, applyJs8Filter(rows, HistoryFilter(false, false, true)))
        assertEquals(rows to 0, applyJs8Filter(rows, HistoryFilter(false, false, false)))
    }

    @Test fun stitchesDirectedJs8AcrossMidnightAndGroupsFt8BySender() {
        val first = row("K4ABC: @N5RML HELLO", "23:59:55")
        val reply = row("N5RML: K4ABC HI", "00:00:05", "20261011")
        val allCall = row("K4ABC: @ALLCALL HELLO", "00:00:06", "20261011")
        val groupCall = row("K4ABC: @GROUP1 HELLO", "00:00:07", "20261011")
        val cq = row("CQ K7YXZ EM73", mode = "FT8")
        val ft8Reply = row("K4ABC K7YXZ -07", "12:01:00", mode = "FT8")
        val raw = row("2TREGJ8BOQDU")
        val anotherRaw = row("1TREGJ8BOQDU")
        val groups = groupDecodes(listOf(raw, first, ft8Reply, reply, cq, anotherRaw, allCall, groupCall))

        assertEquals(listOf("K4ABC", "K4ABC ↔ N5RML", "K7YXZ"), groups.take(3).map { it.key })
        assertEquals(listOf(allCall, groupCall), groups[0].thread)
        assertEquals(DecodeGroup("K4ABC ↔ N5RML", "K4ABC ↔ N5RML", reply, 2, reply.utc, listOf(first, reply)), groups[1])
        assertEquals(listOf(cq, ft8Reply), groups[2].thread)
        assertEquals(listOf(listOf(raw), listOf(anotherRaw)), groups.drop(3).map { it.thread })
    }

    @Test fun readsLengthDelimitedAdifCallsAndSkipsTagsInsideComments() {
        val comment = "Wave <CALL:5>W0FAK"
        val adif = "<call:5>k4abc<COMMENT:${comment.length}>${comment}<EOR>\n<CALL:5:S>N5RML<EOR>\n<CALL:500>K7YXZ"
        assertEquals(setOf("K4ABC", "N5RML"), parseWorkedCalls(adif))
    }
}
