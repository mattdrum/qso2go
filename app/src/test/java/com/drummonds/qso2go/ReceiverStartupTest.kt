// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiverStartupTest {
    @Test
    fun choosingAnOpenReceiverStartsItFromEveryUiState() {
        EarState.entries.forEach { state ->
            assertTrue("$state should start the selected SDR", receiverSelectionPlan(state, hasSdr = false).startSelected)
        }
    }

    @Test
    fun startupUsesTheAlreadyGrantedOneShotLocationPermission() {
        assertTrue(requestStartupFix(permissionGranted = true))
    }
}
