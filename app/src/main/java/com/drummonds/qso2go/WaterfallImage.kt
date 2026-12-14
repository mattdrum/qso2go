// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor

/** One pixel per WSJT-X bin, one pixel per time row. Newest row is y = 0. */
class WaterfallImage(private val rows: Int = 240) {
    val bitmap: Bitmap = Bitmap.createBitmap(WATERFALL_BINS, rows, Bitmap.Config.ARGB_8888)
    private val line = IntArray(WATERFALL_BINS)
    private val body = IntArray(WATERFALL_BINS * (rows - 1))

    fun clear() {
        bitmap.eraseColor(AndroidColor.BLACK)
    }

    fun push(row: FloatArray) {
        bitmap.getPixels(body, 0, WATERFALL_BINS, 0, 0, WATERFALL_BINS, rows - 1)
        bitmap.setPixels(body, 0, WATERFALL_BINS, 0, 1, WATERFALL_BINS, rows - 1)
        for (i in 0 until WATERFALL_BINS) {
            line[i] = argb(row[i])
        }
        bitmap.setPixels(line, 0, WATERFALL_BINS, 0, 0, WATERFALL_BINS, 1)
    }

    private fun argb(v: Float): Int {
        val x = v.coerceIn(0f, 1f)
        val r: Int
        val g: Int
        val b: Int
        if (x < 0.33f) {
            r = 0; g = 0; b = (x / 0.33f * 255).toInt()
        } else if (x < 0.66f) {
            r = 0; g = ((x - 0.33f) / 0.33f * 255).toInt(); b = 255
        } else {
            r = ((x - 0.66f) / 0.34f * 255).toInt()
            g = 255
            b = (255 - (x - 0.66f) / 0.34f * 255).toInt()
        }
        return AndroidColor.argb(255, r, g, b)
    }
}
