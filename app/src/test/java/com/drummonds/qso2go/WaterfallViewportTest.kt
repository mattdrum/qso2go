// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterfallViewportTest {
    private val full = WaterfallViewport.full(0.0, 3000.0)

    @Test fun mappingAndAnchor() {
        for (width in listOf(300f, 723f, 1200f)) {
            for (scale in listOf(1.0, 2.7, 15.0, 40.0)) {
                val view = full.zoomBy(scale, 777.0)
                assertEquals(full.hzToX(777.0, width), view.hzToX(777.0, width), 0.001f)
                for (i in 0..10) {
                    val hz = view.lo + i * view.spanHz / 10
                    assertEquals(hz, view.xToHz(view.hzToX(hz, width), width), 0.001)
                }
                assertEquals(view.lo, view.xToHz(-1f, width), 0.0)
                assertEquals(view.hi, view.xToHz(width + 1, width), 0.0)
            }
        }
    }

    @Test fun clampingAndLimits() {
        val view = full.zoomBy(100.0, 1500.0)
        assertEquals(200.0, view.spanHz, 0.0)
        assertEquals(15.0, view.zoomFactor, 0.0)
        assertEquals(1300.0, view.panBy(50f, 100f).lo, 0.0)
        assertEquals(0.0, view.panBy(5000f, 100f).lo, 0.0)
        assertEquals(3000.0, view.panBy(-5000f, 100f).hi, 0.0)
        assertEquals(full, view.reset())
        assertEquals(full, view.zoomBy(0.01, 1410.0))
        val iq = WaterfallViewport.full(-500.0, 500.0)
        assertEquals(iq, full.withLimits(-500.0, 500.0))
        assertEquals(iq.zoomBy(5.0, 500.0), view.withLimits(-500.0, 500.0))
        assertEquals(view.copy(limitLo = -500.0), view.withLimits(-500.0, 3000.0))
        assertEquals(-250.0, iq.xToHz(25f, 100f), 0.0)
        val tiny = WaterfallViewport.full(-50.0, 50.0)
        assertEquals(tiny, tiny.zoomBy(20.0, 0.0))
    }

    @Test fun tickSpacingAndLabels() {
        assertEquals(100, full.tickPlan(360f).ticks.step)
        assertEquals(500, full.tickPlan(360f).labelStepHz)
        assertEquals(full.tickPlan(360f), full.tickPlan(1080f, density = 3f))
        assertEquals(10, full.zoomBy(15.0, 1500.0).tickPlan(360f).ticks.step)
        for (width in 300..1200 step 30) for (span in 200..3000 step 25) {
            val view = full.zoomBy(3000.0 / span, 1500.0)
            val plan = view.tickPlan(width.toFloat())
            assertTrue(plan.ticks.step * width / view.spanHz >= 5.99)
            assertTrue(plan.labelStepHz * width / view.spanHz >= 47.99)
            assertEquals(0, plan.labelStepHz % plan.ticks.step)
            assertTrue(plan.ticks.all { it.toDouble() in view.lo..view.hi })
            assertTrue(plan.ticks.zipWithNext().all { (a, b) -> b > a })
        }
        assertEquals("0.2–0.4 kHz · 15×", full.zoomBy(15.0, 3000.0 / 14).formatSpanLabel())
    }
}
