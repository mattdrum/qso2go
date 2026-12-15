// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

class AndroidConnectivity(context: Context) : ConnectivityMonitor {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    override fun isOnline(): Boolean = manager?.hasValidatedInternet() ?: false
}

private fun ConnectivityManager.hasValidatedInternet(): Boolean {
    return try {
        val network = activeNetwork ?: return false
        val capabilities = getNetworkCapabilities(network) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (_: SecurityException) {
        false
    }
}

/** Call unregisterNetworkCallback(callback) on the same manager when observation ends. */
fun ConnectivityManager.registerOnlineCallback(onChange: (Boolean) -> Unit): ConnectivityManager.NetworkCallback {
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onChange(hasValidatedInternet())

        override fun onLost(network: Network) = onChange(hasValidatedInternet())

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            onChange(hasValidatedInternet())
    }
    registerDefaultNetworkCallback(callback)
    return callback
}
