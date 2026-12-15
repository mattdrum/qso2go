// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.sstv

internal object SstvTestImage {
    const val width = 320
    const val height = 256
    val pixels = IntArray(width * height) {
        val x = it % width
        val y = it / width
        val ramp = x * 255 / (width - 1)
        when {
            y < 64 -> intArrayOf(0xff2828, 0x26db38, 0x3030ff, 0xffdf35, 0x20ddee)[x / 64]
            y >= 208 -> ramp * 0x10101
            else -> (ramp shl 16) or ((y - 64) * 255 / 144 shl 8) or (255 - ramp)
        } or -0x1000000
    }

    fun resized(w: Int, h: Int) = IntArray(w * h) {
        pixels[(it / w * height / h) * width + it % w * width / w]
    }
}
