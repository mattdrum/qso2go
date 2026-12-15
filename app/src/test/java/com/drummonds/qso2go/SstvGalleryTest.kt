// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.sstv.SstvFinishedImage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SstvGalleryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val gallery = SstvGallery(context)
    private val full = SstvFinishedImage("Robot 36", 8, true, 32, 20, 1700000000000L,
        20, true, IntArray(640) { -0x10000 })

    @Test fun filenamesThresholdAndDelete() {
        val first = checkNotNull(gallery.save(full))
        val partial = full.copy(viaVis = false, startedAtMs = full.startedAtMs + 1000,
            complete = false, linesReceived = 2)
        assertNull(gallery.save(partial.copy(linesReceived = 1)))
        assertEquals(1, gallery.list().size)
        val second = checkNotNull(gallery.save(partial))
        val items = SstvGallery(context).list()
        assertEquals(listOf(second, first), items)
        assertEquals("Robot 36", items.first().modeName)
        assertEquals(partial.startedAtMs, items.first().startedAtMs)
        assertFalse(items.first().complete)
        assertNull(items.first().visCode)
        assertTrue(second.file.name.endsWith("_novis_p.png"))
        assertEquals(8, items.last().visCode)
        assertTrue(items.last().complete)
        assertEquals(16, first.decode(true)!!.width)
        assertEquals(32, first.decode(false)!!.width)
        gallery.delete(first)
        assertFalse(first.file.exists())
        assertEquals(listOf(second), gallery.list())
    }

    @Test fun sharesOnlyTheSelectedPng() {
        val item = checkNotNull(gallery.save(full))
        val chooser = gallery.share(item)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = checkNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = checkNotNull(send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("${context.packageName}.sstvshare", uri.authority)
        assertEquals(item.file.name, uri.lastPathSegment)
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        checkNotNull(context.contentResolver.query(uri, columns, null, null, null)).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(item.file.name, cursor.getString(0))
            assertEquals(item.file.length(), cursor.getLong(1))
        }
    }

    @Test fun evictsOldest() {
        repeat(201) { gallery.save(full.copy(startedAtMs = full.startedAtMs + it * 1000L)) }
        val items = gallery.list()
        assertEquals(200, items.size)
        assertEquals(full.startedAtMs + 200000, items.first().startedAtMs)
        assertEquals(full.startedAtMs + 1000, items.last().startedAtMs)
    }
}
