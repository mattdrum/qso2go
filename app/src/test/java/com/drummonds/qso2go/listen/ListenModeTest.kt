// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.listen

import org.junit.Assert.*
import org.junit.Test

class ListenModeTest {
    @Test fun kiwiCommands() {
        val commands = mapOf(
            ListenMode.USB to "usb low_cut=300 high_cut=3000",
            ListenMode.LSB to "lsb low_cut=-3000 high_cut=-300",
            ListenMode.AM to "am low_cut=-4500 high_cut=4500",
            ListenMode.NFM to "nbfm low_cut=-4000 high_cut=4000",
            ListenMode.CW to "cw low_cut=350 high_cut=850",
        )
        for ((mode, body) in commands) {
            assertEquals("SET mod=$body freq=14074.000", kiwiTune(mode)?.command(14074.0))
        }
        assertEquals("SET mod=usb low_cut=300 high_cut=2700 freq=14074.125",
            kiwiTune(ListenMode.USB, 2400)?.command(14074.125))
        assertNull(kiwiTune(ListenMode.WFM))
    }

    @Test fun sources() {
        for (mode in ListenMode.values()) {
            assertEquals(mode != ListenMode.USB && mode != ListenMode.CW, requiresDecodersPaused(mode))
            assertTrue(availableOn(ListenSourceKind.USB_IQ, mode))
            assertEquals(mode != ListenMode.WFM, availableOn(ListenSourceKind.KIWI, mode))
            assertEquals(mode in listOf(ListenMode.USB, ListenMode.CW), availableOn(ListenSourceKind.MIC, mode))
        }
    }
}
