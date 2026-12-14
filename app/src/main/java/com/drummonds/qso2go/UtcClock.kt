// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun UtcClock(modifier: Modifier = Modifier) {
    StatusClock(local = false, onToggle = {}, modifier = modifier)
}

@Composable
fun StatusClock(local: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        val handler = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                val epochMs = System.currentTimeMillis()
                now = epochMs
                handler.postDelayed(this, 1000L - Math.floorMod(epochMs, 1000L))
            }
        }
        tick.run()
        onDispose { handler.removeCallbacks(tick) }
    }
    val label = clockLabel(now, local)
    val description = stringResource(
        if (local) R.string.clock_local_description else R.string.clock_utc_description,
        label.substringBefore(' ').replace(':', ' '),
    )
    Box(
        modifier
            .clickable(role = Role.Button, onClick = onToggle)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            label,
            Modifier.clearAndSetSemantics {},
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            maxLines = 1,
        )
    }
}
