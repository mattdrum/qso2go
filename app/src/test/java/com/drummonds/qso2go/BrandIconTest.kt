package com.drummonds.qso2go

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the launcher and splash vectors and checks the artwork stays inside the adaptive-icon / splash safe circle. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xxhdpi")
class BrandIconTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private fun render(res: Int, px: Int): Bitmap {
        val d = ctx.getDrawable(res)!!.mutate()
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(Canvas(bmp))
        return bmp
    }

    private fun outsideCircleOpaque(bmp: Bitmap, radiusFraction: Double): Int {
        val c = bmp.width / 2.0; val r = bmp.width * radiusFraction; var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val dx = x + 0.5 - c; val dy = y + 0.5 - c
            if (dx * dx + dy * dy > r * r && (bmp.getPixel(x, y) ushr 24) > 16) n++
        }
        return n
    }

    private fun opaque(bmp: Bitmap): Int {
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if ((bmp.getPixel(x, y) ushr 24) > 200) n++
        return n
    }

    @Test fun foregroundAndMonochromeStayInSafeZone() {
        for (res in listOf(R.drawable.ic_launcher_foreground, R.drawable.ic_launcher_monochrome)) {
            val bmp = render(res, 432)
            assertTrue("artwork drew nothing", opaque(bmp) > 4000)
            // 72 dp visible circle = radius 36/108 of the canvas
            assertTrue("artwork leaves the 72dp mask circle", outsideCircleOpaque(bmp, 36.0 / 108) == 0)
        }
        File("build/outputs/brand").mkdirs()
        val bg = render(R.drawable.ic_launcher_background, 432)
        val fg = render(R.drawable.ic_launcher_foreground, 432)
        Canvas(bg).drawBitmap(fg, 0f, 0f, null)
        File("build/outputs/brand/launcher.png").outputStream().use { bg.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Pre-Android 12 path: core-splashscreen draws the static icon (API 31+ swaps in the animated vector with the same paths). */
    @Test @Config(sdk = [30], qualifiers = "xxhdpi")
    fun splashIconStaysInsideSplashCircle() {
        val bmp = render(R.drawable.ic_splash_logo, 480)
        assertTrue("splash icon drew nothing", opaque(bmp) > 4000)
        // splash mask: 2/3 of the icon width, i.e. radius 36/108
        assertTrue(outsideCircleOpaque(bmp, 36.0 / 108) == 0)
    }
}
