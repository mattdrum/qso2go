// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.os.Handler
import android.os.Looper
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val utcClockFormat = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
    .withZone(ZoneOffset.UTC)

@Composable
fun UtcClock(modifier: Modifier = Modifier) {
    var time by remember { mutableStateOf(utcClockFormat.format(Instant.now())) }
    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                val now = System.currentTimeMillis()
                time = utcClockFormat.format(Instant.ofEpochMilli(now))
                handler.postDelayed(this, 1000L - Math.floorMod(now, 1000L))
            }
        }
        tick.run()
        onDispose { handler.removeCallbacks(tick) }
    }
    val description = stringResource(R.string.device_clock_utc, time.replace(':', ' '))
    Text(
        stringResource(R.string.utc_clock, time),
        modifier.clearAndSetSemantics { contentDescription = description },
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        maxLines = 1,
    )
}
