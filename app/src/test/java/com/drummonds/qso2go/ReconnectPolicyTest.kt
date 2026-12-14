// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReconnectPolicyTest {
    @Test
    fun doublesUntilTheCapAndStopsAfterEightAttempts() {
        val policy = ReconnectPolicy()
        assertEquals(
            listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L, 60_000L),
            (1..8).map(policy::delayFor),
        )
        assertNull(policy.delayFor(0))
        assertNull(policy.delayFor(9))
    }

    @Test
    fun honorsCustomLimitsWithoutOverflow() {
        val policy = ReconnectPolicy(baseMs = Long.MAX_VALUE / 2 + 1, maxMs = Long.MAX_VALUE, maxAttempts = 2)
        assertEquals(Long.MAX_VALUE, checkNotNull(policy.delayFor(2)))
        assertNull(policy.delayFor(3))
        assertEquals(3L, checkNotNull(ReconnectPolicy(baseMs = 5, maxMs = 3).delayFor(1)))
    }
}
