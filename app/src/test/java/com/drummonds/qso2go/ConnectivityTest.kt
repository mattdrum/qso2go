// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectivityTest {
    @Test fun micSwitchIsOfferedOnlyForRunningOfflineSdr() {
        val connectivity = FixedConnectivity(true)
        val monitor: ConnectivityMonitor = connectivity
        for (online in listOf(true, false, true)) {
            connectivity.online = online
            assertEquals(online, monitor.isOnline())
            for (source in SourcePolicy.all + "unknown") {
                for (running in listOf(false, true)) {
                    assertEquals(
                        source == SourcePolicy.ONLINE_SDR && running && !online,
                        SourcePolicy.shouldOfferMicSwitch(source, running, monitor.isOnline()),
                    )
                }
            }
        }
    }
}
