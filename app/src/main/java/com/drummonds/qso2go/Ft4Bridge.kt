// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

object Ft4Bridge {
    init {
        System.loadLibrary("qso2goft8")
    }

    external fun decodeWav(path: String): String
    // Read on the decode thread, immediately after decodeWav.
    external fun lastDetails(): String
}
