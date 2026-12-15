// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.drummonds.qso2go.sstv.SstvFinishedImage
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class SstvEntry(
    val file: File, val modeName: String, val startedAtMs: Long,
    val visCode: Int?, val complete: Boolean,
) {
    fun decode(thumbnail: Boolean): Bitmap? {
        val options = BitmapFactory.Options().apply { inSampleSize = if (thumbnail) 2 else 1 }
        return BitmapFactory.decodeFile(file.path, options)
    }
}

// UTC keeps filenames sortable across daylight saving changes. Display uses the local zone.
private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

internal class SstvGallery(private val context: Context) {
    private val directory = File(context.filesDir, "sstv")

    private fun entry(file: File): SstvEntry? {
        if (file.extension != "png") return null
        val fields = file.nameWithoutExtension.split('_')
        if (fields.size != 4 || fields[3] !in listOf("c", "p")) return null
        val time = runCatching { LocalDateTime.parse(fields[0], stamp) }.getOrNull() ?: return null
        val vis = if (fields[2] == "novis") null else fields[2].toIntOrNull() ?: return null
        return SstvEntry(file, fields[1].replace('+', ' '), time.toInstant(ZoneOffset.UTC).toEpochMilli(),
            vis, fields[3] == "c")
    }

    fun list(): List<SstvEntry> = directory.listFiles().orEmpty().mapNotNull(::entry)
        .sortedByDescending { it.startedAtMs }

    fun save(image: SstvFinishedImage): SstvEntry? {
        if (!image.complete && image.linesReceived * 10 < image.height) return null
        check(directory.isDirectory || directory.mkdirs())
        val time = stamp.format(Instant.ofEpochMilli(image.startedAtMs).atOffset(ZoneOffset.UTC))
        val slug = image.modeName.replace(Regex("[^A-Za-z0-9-]"), "+")
        val vis = image.visCode.takeIf { image.viaVis } ?: "novis"
        val suffix = if (image.complete) "c" else "p"
        val file = File(directory, "${time}_${slug}_${vis}_$suffix.png")
        val bitmap = Bitmap.createBitmap(image.pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
        val temp = File.createTempFile("image", ".tmp", directory)
        try {
            temp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            check(temp.renameTo(file))
        } finally {
            temp.delete()
        }
        list().drop(200).forEach { delete(it) }
        return entry(file)
    }

    fun delete(item: SstvEntry) {
        check(item.file.delete())
    }

    fun share(item: SstvEntry): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.sstvshare", item.file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, context.getString(R.string.sstv_share))
    }

    @RequiresApi(29)
    fun export(item: SstvEntry) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, item.file.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QSO2Go")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { out ->
                item.file.inputStream().use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) > 0)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}
