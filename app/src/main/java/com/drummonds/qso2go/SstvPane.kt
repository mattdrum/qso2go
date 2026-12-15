// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drummonds.qso2go.sstv.SstvLiveImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")
private fun localTime(ms: Long) = timeFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SstvPane(
    live: SstvLiveImage?,
    entries: List<SstvEntry>,
    onShare: (SstvEntry) -> Unit,
    onSave: (SstvEntry) -> Unit,
    onDelete: (SstvEntry) -> Unit,
    onSendImage: ((SstvEntry) -> Unit)? = null,
    load: suspend (SstvEntry, Boolean) -> Bitmap?,
) {
    var selected by remember { mutableStateOf<SstvEntry?>(null) }
    Column(Modifier.fillMaxSize().testTag("sstv-pane"),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (live == null) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.sstv_waiting), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.sstv_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(live.modeName, style = MaterialTheme.typography.titleSmall)
                val vis = live.visCode
                Text(if (live.viaVis && vis != null) stringResource(R.string.sstv_vis, vis)
                    else stringResource(R.string.sstv_no_vis), style = MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.sstv_percent, live.percent), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.sstv_started, localTime(live.startedAtMs)),
                    style = MaterialTheme.typography.labelMedium)
            }
            val bitmap = remember(live) {
                Bitmap.createBitmap(live.pixels, live.width, live.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
            Image(bitmap, live.modeName, Modifier.weight(1f).fillMaxWidth().background(Color.Black)
                .testTag("sstv-live-image"), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
            LinearProgressIndicator(progress = { live.linesReceived.toFloat() / live.height },
                modifier = Modifier.fillMaxWidth().height(3.dp))
        }
        LazyRow(Modifier.fillMaxWidth().testTag("sstv-gallery"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.file.name }) { entry ->
                Column(Modifier.width(122.dp).clickable(role = Role.Button) { selected = entry },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    GalleryImage(entry, true, load, Modifier.fillMaxWidth().height(72.dp))
                    Text(entry.label(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    selected?.let { item ->
        Dialog(onDismissRequest = { selected = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.Black).testTag("sstv-viewer"),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.sstv_caption, item.label(), localTime(item.startedAtMs)),
                    Modifier.padding(8.dp), color = Color.White)
                GalleryImage(item, false, load, Modifier.weight(1f).fillMaxWidth())
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ViewerButton(R.string.sstv_share) { onShare(item) }
                    if (onSendImage != null) {
                        ViewerButton(R.string.sstv_send) { onSendImage(item) }
                    }
                    ViewerButton(R.string.sstv_save) { onSave(item) }
                    ViewerButton(R.string.sstv_delete) {
                        selected = null
                        onDelete(item)
                    }
                    ViewerButton(R.string.sstv_close) { selected = null }
                }
            }
        }
    }
}

@Composable
private fun SstvEntry.label() = if (complete) modeName else stringResource(R.string.sstv_partial, modeName)

@Composable
private fun GalleryImage(
    item: SstvEntry, thumbnail: Boolean, load: suspend (SstvEntry, Boolean) -> Bitmap?, modifier: Modifier,
) {
    val bitmap by produceState<Bitmap?>(null, item, thumbnail) {
        value = load(item, thumbnail)
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(it.asImageBitmap(), stringResource(R.string.sstv_caption, item.label(), localTime(item.startedAtMs)),
                Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Low)
        }
    }
}

@Composable
private fun ViewerButton(id: Int, action: () -> Unit) {
    val label = stringResource(id)
    TextButton(onClick = action, modifier = Modifier.sizeIn(minWidth = MinTouch, minHeight = MinTouch)
        .semantics { contentDescription = label }) {
        Text(label)
    }
}
