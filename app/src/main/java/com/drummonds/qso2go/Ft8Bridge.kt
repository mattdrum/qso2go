// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

// Decodes 12 kHz mono PCM WAV slots with the native ft8mon decoder.
object Ft8Bridge {
    init {
        System.loadLibrary("qso2goft8")
    }

    external fun decodeWav(path: String): String
    // Read on the same thread as decodeWav.
    external fun lastMedianDt(): Double
    external fun lastDtCount(): Int
    // Read on the decode thread, immediately after decodeWav.
    external fun lastDetails(): String
}
