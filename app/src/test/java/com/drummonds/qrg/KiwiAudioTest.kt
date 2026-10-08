// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KiwiAudioTest {
    @Test
    fun closedApiOrLastSlotIsNotTaken() {
        assertFalse(kiwiSlotOpen(mapOf("ext_api" to "0", "users" to "0", "users_max" to "4")))
        assertFalse(kiwiSlotOpen(mapOf("users" to "0", "users_max" to "4")))
        assertFalse(kiwiSlotOpen(mapOf("ext_api" to "1", "users" to "2", "users_max" to "3")))
        assertTrue(kiwiSlotOpen(mapOf("ext_api" to "3", "users" to "0", "users_max" to "3")))
    }

    @Test
    fun sndPayloadIsBigEndianAndCompressedIsRefused() {
        val msg = byteArrayOf(
            'S'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(),
            0, 0, 0, 0, 0, 0, 0,
            0x12, 0x34,
        )
        assertEquals(0x1234.toShort(), parseKiwiSnd(msg)!!.single())
        val compressed = msg.copyOf()
        compressed[3] = 0x10
        assertNull(parseKiwiSnd(compressed))
    }

    @Test
    fun dialHzBecomesKiwiKhz() {
        assertEquals(14074.0, dialKhz(14_074_000), 0.001)
        assertEquals(7074.0, dialKhz(7_074_000), 0.001)
    }
}
