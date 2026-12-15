// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

data class ReceiveGrid(val grid: String, val fromReceiver: Boolean)

object ReceiveGridPolicy {
    fun resolve(source: String, operatorGrid: String, receiver: KiwiListing?): ReceiveGrid? {
        if (source == SourcePolicy.ONLINE_SDR && receiver?.lat != null && receiver.lon != null) {
            return ReceiveGrid(maidenhead(receiver.lat, receiver.lon), fromReceiver = true)
        }
        if (!isValidGrid(operatorGrid)) return null
        return ReceiveGrid(SetupValidation.normalizeGridInput(operatorGrid), fromReceiver = false)
    }
}

fun displayGrid(grid: String): String = grid.take(4).uppercase()
