// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import com.drummonds.qso2go.PointerSample.Kind
import com.drummonds.qso2go.WaterfallGestureAction.DoubleTapReset
import com.drummonds.qso2go.WaterfallGestureAction.Pan
import com.drummonds.qso2go.WaterfallGestureAction.Tap
import com.drummonds.qso2go.WaterfallGestureAction.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterfallGestureTest {
    private val detector = WaterfallGestureDetector(10f, doubleTapRadiusPx = 40f)
    private fun send(kind: Kind, x: Float, time: Long, id: Long = 1, y: Float = 0f) =
        detector.onPointer(PointerSample(id, x, y, time, kind))

    @Test fun immediateIncludingDoubleTapAndJitter() {
        for (time in listOf(0L, 100L)) {
            send(Kind.Down, 50f, time)
            assertTrue(send(Kind.Move, 55f, time + 20).isEmpty())
            assertEquals(listOf(Tap(52f)), send(Kind.Up, 52f, time + 50))
        }
    }

    @Test fun deferredTap() {
        detector.setZoomed(true)
        send(Kind.Down, 50f, 0)
        assertTrue(send(Kind.Up, 50f, 40).isEmpty())
        assertTrue(detector.poll(339).isEmpty())
        assertEquals(listOf(Tap(50f)), detector.poll(340))
        assertTrue(detector.poll(500).isEmpty())
    }

    @Test fun distantTapsKeepSeparateDeadlines() {
        detector.setZoomed(true)
        send(Kind.Down, 50f, 0)
        send(Kind.Up, 50f, 40)
        assertTrue(send(Kind.Down, 250f, 100).isEmpty())
        assertTrue(send(Kind.Up, 250f, 140).isEmpty())
        assertEquals(listOf(Tap(50f)), detector.poll(340))
        assertEquals(listOf(Tap(250f)), detector.poll(440))
    }

    @Test fun doubleTapStartsBeforeDeadline() {
        detector.setZoomed(true)
        send(Kind.Down, 50f, 0)
        assertTrue(send(Kind.Up, 50f, 40).isEmpty())
        assertTrue(send(Kind.Down, 52f, 320).isEmpty())
        assertTrue(detector.poll(340).isEmpty())
        assertEquals(listOf(DoubleTapReset), send(Kind.Up, 52f, 400))
        assertTrue(detector.poll(900).isEmpty())
    }

    @Test fun longPressAndVerticalScroll() {
        send(Kind.Down, 0f, 0)
        assertTrue(send(Kind.Up, 0f, 301).isEmpty())
        send(Kind.Down, 0f, 400)
        assertTrue(send(Kind.Move, 5f, 430, y = 30f).isEmpty())
        assertTrue(send(Kind.Up, 5f, 500).isEmpty())
    }

    @Test fun dragIncludesSlopThenUsesDeltas() {
        send(Kind.Down, 12f, 0)
        assertTrue(send(Kind.Move, 16f, 20).isEmpty())
        assertEquals(listOf(Pan(20f)), send(Kind.Move, 32f, 40))
        assertEquals(listOf(Pan(-3f)), send(Kind.Move, 29f, 60))
        assertTrue(send(Kind.Up, 29f, 80).isEmpty())
    }

    @Test fun pinchCentroidThirdFingerAndLift() {
        send(Kind.Down, 50f, 0)
        send(Kind.Down, 150f, 10, 2)
        assertTrue(send(Kind.Down, 250f, 20, 3).isEmpty())
        assertTrue(send(Kind.Move, 300f, 25, 3).isEmpty())
        assertEquals(listOf(Pan(25f), Zoom(1.5, 125f)), send(Kind.Move, 200f, 30, 2))
        assertTrue(send(Kind.Up, 300f, 35, 3).isEmpty())
        assertEquals(listOf(Pan(-37.5f), Zoom(0.5, 87.5f)), send(Kind.Move, 125f, 40, 2))
        assertTrue(send(Kind.Up, 125f, 50, 2).isEmpty())
        assertTrue(send(Kind.Up, 50f, 60).isEmpty())
    }

    @Test fun remainingFingerNeedsNewMotionToPan() {
        send(Kind.Down, 50f, 0)
        send(Kind.Down, 150f, 10, 2)
        send(Kind.Move, 200f, 20, 2)
        send(Kind.Up, 200f, 30, 2)
        assertTrue(send(Kind.Up, 65f, 40).isEmpty())

        send(Kind.Down, 50f, 50)
        send(Kind.Down, 150f, 60, 2)
        send(Kind.Move, 200f, 70, 2)
        send(Kind.Up, 50f, 80)
        assertEquals(listOf(Pan(15f)), send(Kind.Move, 215f, 90, 2))
        assertTrue(send(Kind.Up, 215f, 100, 2).isEmpty())
    }

    @Test fun simultaneousMotionAndVerticalPinch() {
        send(Kind.Down, 10f, 0)
        send(Kind.Down, 110f, 5, 2)
        assertEquals(listOf(Pan(20f), Zoom(1.2, 80f)), detector.movePair(listOf(
            PointerSample(1, 20f, 0f, 10, Kind.Move), PointerSample(2, 140f, 0f, 10, Kind.Move))))
        val full = WaterfallViewport.full(0.0, 3000.0)
        val result = full.pinchBy(1.2, 180f, 20f, 300f)
        assertEquals(full.xToHz(160f, 300f), result.xToHz(180f, 300f), 0.001)
        send(Kind.Cancel, 0f, 20)
        send(Kind.Down, 10f, 30)
        send(Kind.Down, 10f, 40, 2, 30f)
        assertEquals(listOf(Zoom(2.0, 10f)), send(Kind.Move, 10f, 50, 2, 60f))
    }

    @Test fun cancelClearsDeferredAndActiveTouches() {
        detector.setZoomed(true)
        send(Kind.Down, 0f, 0)
        send(Kind.Up, 0f, 40)
        send(Kind.Down, 0f, 80)
        send(Kind.Cancel, 0f, 90)
        assertTrue(send(Kind.Up, 0f, 100).isEmpty())
        assertTrue(detector.poll(500).isEmpty())
    }
}
