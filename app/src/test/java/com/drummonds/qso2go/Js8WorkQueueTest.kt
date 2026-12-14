// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Js8WorkQueueTest {
    @Test
    fun newestWindowIsKeptWhileBusy() {
        val queue = Js8WorkQueue<String>()
        assertEquals("first", queue.offer("first"))
        assertNull(queue.offer("second"))
        assertNull(queue.offer("third"))
        assertEquals("third", queue.finished())
        assertNull(queue.finished())
    }
}
