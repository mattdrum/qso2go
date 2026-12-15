// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiveGridPolicyTest {
    private val receiver = KiwiListing("rx", 8073, "Test", "", "", 42.5, -71.1, 0, 4, open = true)
    private val operator = ReceiveGrid("EM86", fromReceiver = false)

    @Test fun onlineSdrUsesReceiverCoordinates() {
        val result = ReceiveGridPolicy.resolve(SourcePolicy.ONLINE_SDR, "EM86", receiver)
        assertEquals(ReceiveGrid("FN42km", fromReceiver = true), result)
        assertEquals("FN42", displayGrid("fn42km"))
    }

    @Test fun micUsesOperatorEvenWithReceiver() {
        assertEquals(operator, ReceiveGridPolicy.resolve(SourcePolicy.USB_SDR, "em86", receiver))
        assertEquals(operator, ReceiveGridPolicy.resolve(SourcePolicy.MIC, "em86", receiver))
    }

    @Test fun missingReceiverOrCoordinatesUseOperator() {
        for (listing in listOf(null, receiver.copy(lat = null), receiver.copy(lon = null))) {
            assertEquals(operator, ReceiveGridPolicy.resolve(SourcePolicy.ONLINE_SDR, "EM86", listing))
        }
        assertEquals(
            ReceiveGrid("EM86ab", false),
            ReceiveGridPolicy.resolve(SourcePolicy.ONLINE_SDR, " em86AB ", null),
        )
    }

    @Test fun noValidGridReturnsNull() {
        assertEquals(null, ReceiveGridPolicy.resolve(SourcePolicy.ONLINE_SDR, "", null))
        assertEquals(null, ReceiveGridPolicy.resolve(SourcePolicy.MIC, "ZZ99", receiver))
    }
}
