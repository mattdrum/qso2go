// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.os.Handler
import android.os.Looper

interface ReceiveController {
    fun stopFromService()
    fun isReceiving(): Boolean
}

/** Registration and controller calls are confined to the main thread. */
object ReceiveSession {
    private var controller: ReceiveController? = null

    fun register(controller: ReceiveController) {
        this.controller = controller
    }

    fun unregister(controller: ReceiveController) {
        if (this.controller === controller) this.controller = null
    }

    fun stop() {
        val main = Looper.getMainLooper()
        if (Looper.myLooper() == main) {
            controller?.stopFromService()
        } else {
            Handler(main).post { controller?.stopFromService() }
        }
    }
}

class ReconnectPolicy(
    private val baseMs: Long = 2_000,
    private val maxMs: Long = 60_000,
    val maxAttempts: Int = 8,
) {
    init {
        require(baseMs > 0 && maxMs > 0 && maxAttempts >= 0)
    }

    /** Attempts are numbered from one. */
    fun delayFor(attempt: Int): Long? {
        if (attempt !in 1..maxAttempts) return null
        var delay = minOf(baseMs, maxMs)
        for (step in 1 until attempt) {
            if (delay > maxMs / 2) return maxMs
            delay *= 2
        }
        return delay
    }
}
