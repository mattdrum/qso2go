// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

/** JS8 Normal only. Not a relabeled FT8 decoder. */
object Js8Bridge {
    init { System.loadLibrary("qrgft8") }
    external fun decodeWav(path: String): String
}
