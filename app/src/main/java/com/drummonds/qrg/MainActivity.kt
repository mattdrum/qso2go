// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qrg

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val CALLSIGN = "K4MBD"
private const val SAMPLE_RATE = 48_000

private enum class EarState { Idle, Listening, Playing }

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var listenThread: Thread? = null
    @Volatile private var stopListen = false

    private var state by mutableStateOf(EarState.Idle)
    private var status by mutableStateOf("Idle. Mic and speaker do not run together.")
    private var sourceLabel by mutableStateOf("mic source not opened")
    private var peak by mutableFloatStateOf(0f)
    private val peaks = mutableStateListOf<Float>()
    private var grid by mutableStateOf("")
    private var gridNote by mutableStateOf("Type a grid, or use one GPS fix.")

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListen() else status = "Mic permission denied."
    }

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestOneFix() else gridNote = "Location permission denied. Type the grid."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Screen() }
    }

    override fun onStop() {
        stopAll()
        super.onStop()
    }

    @Composable
    private fun Screen() {
        val colors = darkColorScheme(
            background = Color(0xFF0E1114),
            surface = Color(0xFF1A1F24),
            primary = Color(0xFFE0A100),
            onBackground = Color(0xFFE8EEF2),
            onSurface = Color(0xFFE8EEF2),
        )
        MaterialTheme(colorScheme = colors) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E1114))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("QRG  $CALLSIGN", color = Color(0xFFE0A100), fontFamily = FontFamily.Monospace)
                Text(state.name, color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                Text(sourceLabel, color = Color(0xFF9AA6AE))
                Text(status, color = Color(0xFF9AA6AE))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Color(0xFF1A1F24))
                ) {
                    val bars = peaks.toList()
                    if (bars.isEmpty()) return@Canvas
                    val w = size.width / bars.size
                    bars.forEachIndexed { i, v ->
                        val h = (v.coerceIn(0f, 1f) * size.height)
                        drawRect(
                            color = Color(0xFFE0A100),
                            topLeft = androidx.compose.ui.geometry.Offset(i * w, size.height - h),
                            size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(1f), h),
                        )
                    }
                }
                Text("peak ${(peak * 100).toInt()}%", color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { askMic() }, enabled = state != EarState.Listening) { Text("Listen") }
                    Button(onClick = { stopAll() }, enabled = state != EarState.Idle) { Text("Stop") }
                    Button(onClick = { playTone() }, enabled = state == EarState.Idle) { Text("Speaker") }
                }
                OutlinedTextField(
                    value = grid,
                    onValueChange = { grid = it.uppercase().take(6) },
                    label = { Text("Grid") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Button(onClick = { askGrid() }) { Text("Use GPS once") }
                Text(gridNote, color = Color(0xFF9AA6AE))
            }
        }
    }

    private fun askMic() {
        if (state == EarState.Playing) stopAll()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) startListen() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun askGrid() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) requestOneFix() else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun requestOneFix() {
        val manager = getSystemService(LocationManager::class.java)
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> {
                gridNote = "No location provider. Type the grid."
                return
            }
        }
        gridNote = "Waiting for one fix from $provider."
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                manager.removeUpdates(this)
                val computed = maidenhead(location.latitude, location.longitude)
                grid = computed
                gridNote = "GPS ${location.latitude.format()} ${location.longitude.format()} → $computed"
            }
        }
        try {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, mainLooper)
            manager.getLastKnownLocation(provider)?.let { last ->
                val computed = maidenhead(last.latitude, last.longitude)
                grid = computed
                gridNote = "Last fix ${last.latitude.format()} ${last.longitude.format()} → $computed. Waiting for a fresh one."
            }
        } catch (security: SecurityException) {
            gridNote = "Location permission denied. Type the grid."
        }
    }

    private fun startListen() {
        stopPlayback()
        val audioManager = getSystemService(AudioManager::class.java)
        val unprocessedOk = audioManager.getProperty(
            AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED
        ) == "true"
        val source = if (unprocessedOk) {
            MediaRecorder.AudioSource.UNPROCESSED
        } else {
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        }
        sourceLabel = if (unprocessedOk) "mic source requested: unprocessed" else "mic source requested: voice recognition"
        val min = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (min <= 0) {
            status = "This phone rejected 48 kHz mono capture."
            return
        }
        val recorder = AudioRecord(
            source,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            min * 2,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            status = "Mic did not open."
            return
        }
        record = recorder
        stopListen = false
        state = EarState.Listening
        status = "Listening. Speaker is off."
        recorder.startRecording()
        listenThread = Thread {
            val buf = ShortArray(min)
            while (!stopListen) {
                val n = recorder.read(buf, 0, buf.size)
                if (n <= 0) continue
                var max = 0
                for (i in 0 until n) {
                    val a = abs(buf[i].toInt())
                    if (a > max) max = a
                }
                val level = max / 32768f
                mainHandler.post {
                    peak = level
                    peaks.add(level)
                    while (peaks.size > 48) peaks.removeAt(0)
                }
            }
        }.also { it.start() }
    }

    private fun playTone() {
        if (state == EarState.Listening) stopListenNow()
        stopPlayback()
        val count = SAMPLE_RATE
        val pcm = ShortArray(count) { i ->
            (sin(2.0 * PI * 1000.0 * i / SAMPLE_RATE) * 6000.0).toInt().toShort()
        }
        val player = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track = player
        state = EarState.Playing
        status = "Playing a 1 kHz tone. Mic is off."
        player.write(pcm, 0, pcm.size)
        player.setNotificationMarkerPosition(pcm.size)
        player.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: AudioTrack?) {
                mainHandler.post { stopPlayback() }
            }
            override fun onPeriodicNotification(track: AudioTrack?) = Unit
        })
        player.play()
    }

    private fun stopAll() {
        stopListenNow()
        stopPlayback()
        state = EarState.Idle
        status = "Idle. Mic and speaker do not run together."
        peak = 0f
    }

    private fun stopListenNow() {
        stopListen = true
        listenThread?.join(500)
        listenThread = null
        record?.run {
            try {
                stop()
            } catch (_: IllegalStateException) {
            }
            release()
        }
        record = null
        if (state == EarState.Listening) state = EarState.Idle
    }

    private fun stopPlayback() {
        track?.run {
            try {
                stop()
            } catch (_: IllegalStateException) {
            }
            release()
        }
        track = null
        if (state == EarState.Playing) {
            state = EarState.Idle
            status = "Tone finished. Mic is still off."
        }
    }
}

private fun Double.format(): String = "%.4f".format(this)
