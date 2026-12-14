// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal data class TileKey(val z: Int, val x: Int, val y: Int)
internal data class VisibleTile(val key: TileKey, val unwrappedX: Int) {
    val worldSize: Double get() = 1.0 / (1 shl key.z)
}

internal fun visibleTiles(camera: MapCamera, w: Float, h: Float): List<VisibleTile> {
    if (camera.worldPx < 2048 || w <= 0 || h <= 0) return emptyList()
    val z = floor(log2(camera.worldPx / 256)).toInt().coerceIn(3, 14)
    val count = 1 shl z
    val halfWidth = w / (2 * camera.worldPx)
    val halfHeight = h / (2 * camera.worldPx)
    val left = floor((camera.centerX - halfWidth) * count).toInt()
    val right = ceil((camera.centerX + halfWidth) * count).toInt()
    val top = floor((camera.centerY - halfHeight) * count).toInt().coerceAtLeast(0)
    val bottom = ceil((camera.centerY + halfHeight) * count).toInt().coerceAtMost(count)
    return buildList {
        for (y in top until bottom) for (x in left until right) {
            add(VisibleTile(TileKey(z, Math.floorMod(x, count), y), x))
        }
    }
}

internal object OnlineTiles {
    private val cache = LruCache<TileKey, ImageBitmap>(96)
    private val client by lazy {
        OkHttpClient.Builder().dispatcher(Dispatcher().apply {
            maxRequests = 2
            maxRequestsPerHost = 2
        }).build()
    }

    fun cached(key: TileKey): ImageBitmap? = cache.get(key)

    suspend fun load(key: TileKey, version: String): ImageBitmap? {
        cached(key)?.let { return it }
        return suspendCancellableCoroutine { continuation ->
            val req = Request.Builder()
                .url("https://tile.openstreetmap.org/${key.z}/${key.x}/${key.y}.png")
                .header("User-Agent", "QSO2Go/$version (Android; +https://github.com/mattdrum/qso2go)")
                .build()
            val call = client.newCall(req)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val bitmap = try {
                        response.use {
                            if (!it.isSuccessful || !continuation.isActive) null
                            else it.body?.byteStream()?.let(BitmapFactory::decodeStream)?.asImageBitmap()
                        }
                    } catch (_: IOException) {
                        null
                    }
                    if (bitmap != null) cache.put(key, bitmap)
                    continuation.resume(bitmap)
                }
            })
        }
    }
}
