// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class UsbIqSpanTest {
    @Test fun spanFollowsShiftRateAndIfBandwidth() {
        assertEquals(IqSpan(7_030_000 - 200_000, 1_536_000), usbIqSpan(7_030_000, 200_000, 0, 0, false))
        assertEquals(IqSpan(7_030_000 - 200_000, 1_536_000), usbIqSpan(7_030_000, 200_000, 1_536_000, 3_072_000, true))
        assertEquals(IqSpan(7_030_000 - 50_000, 200_000), usbIqSpan(7_030_000, 50_000, 200_000, 0, true))
        assertEquals(3_072_000, usbIqSpan(14_000_000, 200_000, 0, 0, true).sampleRateHz)
    }

    @Test fun wideSpanWidensTheCwZoomLimitsOnlyWhenEnabledInTheApp() {
        val span = usbIqSpan(7_030_000, 200_000, 0, 0, false)
        val wide = cwZoomLimits(7_030_000, iq = span)
        assertEquals(-30_000.0..30_000.0, wide)
        assertEquals(false, CW_IQ_SPAN_ENABLED)
    }
}
