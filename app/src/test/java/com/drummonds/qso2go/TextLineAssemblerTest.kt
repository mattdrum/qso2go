// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLineAssemblerTest {
    private val assembler = TextLineAssembler(ReceiveContext("20m", "CW", "14.030", ""))
    private val lines = mutableListOf<HeardDecode>()

    @Test fun quietGapUsesLastCharacterAndTimestampsFirstCharacter() {
        assembler.append("  CQ ", 1_000, lines)
        assembler.append("k4mbd", 3_000, lines)
        assembler.flushIfQuiet(5_999, lines)
        assertTrue(lines.isEmpty())
        assembler.append("NEXT", 6_000, lines)
        assertEquals(HeardDecode("00:00:01", "CQ k4mbd", "K4MBD", null, null,
            "20m", "CW", "14.030", utcDate = "19700101"), lines.single())
        assembler.flush(lines)
        assertEquals("NEXT", lines.last().text)
    }

    @Test fun wrapsAtWordBoundaryAndPreservesRemainderTime() {
        assembler.append("A".repeat(60) + " ", 0, lines)
        assembler.append("NEXT\r\n\n  END\n", 2_000, lines)
        assertEquals(listOf("A".repeat(60), "NEXT", "END"), lines.map { it.text })
        assertEquals("00:00:02", lines[1].utc)
    }
}
