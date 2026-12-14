// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** One worker per speed. A window that arrives while decoding replaces the pending window. */
class Js8WorkQueue<T> {
    private var busy = false
    private var pending: T? = null

    fun offer(item: T): T? = synchronized(this) {
        if (!busy) {
            busy = true
            item
        } else {
            pending = item
            null
        }
    }

    fun clearPending() = synchronized(this) { pending = null }

    fun finished(): T? = synchronized(this) {
        val next = pending
        pending = null
        if (next == null) busy = false
        next
    }
}
