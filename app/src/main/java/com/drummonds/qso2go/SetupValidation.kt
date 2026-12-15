// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

object SetupValidation {
    private val callsignPattern = Regex("(?:[A-Z0-9]{1,3}/)?[A-Z0-9]{1,3}[0-9][A-Z0-9]{0,4}[A-Z](?:/[A-Z0-9]{1,4})?")

    fun isPlausibleCallsign(raw: String): Boolean {
        val call = normalizeCallsign(raw)
        return call.length in 3..12 && callsignPattern.matches(call)
    }

    fun normalizeGridInput(raw: String): String {
        val grid = raw.trim().take(6)
        return grid.take(4).uppercase() + grid.drop(4).lowercase()
    }

    fun isValidGridInput(raw: String): Boolean = isValidGrid(raw)

    fun canFinish(callsign: String, grid: String): Boolean =
        isPlausibleCallsign(callsign) && isValidGridInput(grid)
}
