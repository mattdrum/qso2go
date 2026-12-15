// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.*
import com.drummonds.qso2go.sstv.SstvLiveImage
import com.drummonds.qso2go.sstv.SstvReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

// Serialize gallery mutations even if the activity is recreated during a save.
private val galleryWorker = Executors.newSingleThreadExecutor()

internal class SstvController(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val gallery by lazy { SstvGallery(context.applicationContext) }
    private var live by mutableStateOf<SstvLiveImage?>(null)
    private var entries by mutableStateOf(emptyList<SstvEntry>())
    @Volatile private var sstvReceiver: SstvReceiver? = null
    private var session: Any? = null

    fun open() {
        close()
        val token = Any()
        session = token
        sstvReceiver = SstvReceiver(12000, onLive = { frame ->
            main.post { if (session === token) live = frame }
        }, onFinished = { image ->
            background { if (gallery.save(image) != null) refresh() }
        })
    }

    fun feed(twelve: ShortArray) {
        sstvReceiver?.feed(twelve)
    }

    fun close() {
        session = null
        val old = sstvReceiver
        sstvReceiver = null
        old?.close()
    }

    private fun message(id: Int) {
        main.post { Toast.makeText(context.applicationContext, id, Toast.LENGTH_LONG).show() }
    }

    private fun background(action: () -> Unit) {
        galleryWorker.execute {
            try {
                action()
            } catch (e: Exception) {
                message(R.string.sstv_error)
            }
        }
    }

    private fun refresh() {
        val updated = gallery.list()
        main.post { entries = updated }
    }

    private fun export(item: SstvEntry) {
        if (Build.VERSION.SDK_INT < 29) {
            message(R.string.sstv_legacy)
            return
        }
        background {
            gallery.export(item)
            message(R.string.sstv_saved)
        }
    }

    @Composable
    // Placeholder for future SSTV TX. Production callers leave the action disabled.
    fun Pane(onSendImage: ((SstvEntry) -> Unit)? = null) {
        LaunchedEffect(Unit) { background(::refresh) }
        SstvPane(live, entries, onShare = { item ->
            runCatching { context.startActivity(gallery.share(item)) }
                .onFailure { message(R.string.sstv_error) }
        }, onSave = ::export, onDelete = { item ->
            background {
                gallery.delete(item)
                refresh()
            }
        }, onSendImage = onSendImage, load = ::loadSstvBitmap)
    }

    private suspend fun loadSstvBitmap(entry: SstvEntry, thumbnail: Boolean) =
        withContext(Dispatchers.IO) { entry.decode(thumbnail) }
}
