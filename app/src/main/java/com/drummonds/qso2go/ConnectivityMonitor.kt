// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

interface ConnectivityMonitor {
    /** True only when the active network has both INTERNET and VALIDATED capabilities. */
    fun isOnline(): Boolean
}

class FixedConnectivity(@Volatile var online: Boolean) : ConnectivityMonitor {
    override fun isOnline(): Boolean = online
}
