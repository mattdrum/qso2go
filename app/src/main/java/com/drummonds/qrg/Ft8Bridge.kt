// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

// Debug WAV hook only. ft8_lib is the bridge while the WSJT-X Fortran
// Android build is stuck. This is not the shipped decoder.
object Ft8Bridge {
    init {
        System.loadLibrary("qrgft8")
    }

    external fun decodeWav(path: String): String
}
