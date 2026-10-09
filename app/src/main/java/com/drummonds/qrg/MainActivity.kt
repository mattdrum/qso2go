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
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
private const val HEARD_PREFS = "heard_history"
private const val HEARD_KEY = "entries"
private const val HEARD_HISTORY_LIMIT = 500
private const val ADIF_PREFS = "adif_log"
private const val ADIF_KEY = "records"

enum class EarState { Idle, Listening, Playing }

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
    private val waterfall = WaterfallImage()
    private var waterfallTick by mutableStateOf(0)
    private var showStrip by mutableStateOf(true)
    private var showTunePicker by mutableStateOf(false)
    private var showHeardWindow by mutableStateOf(false)
    private var showTools by mutableStateOf(false)
    private var heard by mutableStateOf(emptyList<HeardDecode>())
    private var selectedHeard by mutableStateOf<HeardDecode?>(null)
    private var adifCount by mutableStateOf(0)
    private var userLat: Double? = null
    private var userLon: Double? = null
    private var listings by mutableStateOf(emptyList<KiwiListing>())
    private var showReceivers by mutableStateOf(false)
    private var receiversLoading by mutableStateOf(false)
    private var receiverNote by mutableStateOf("Receivers appear after they answer.")
    private var selectedHost by mutableStateOf("")
    private var kiwi: KiwiClient? = null
    private var sdrGen = 0
    private val sdrRing = FloatArray(FFT_N)
    private var sdrWrite = 0
    private var sdrHave = 0
    private var sdrHop = 0
    private val slot12 = ShortArray(15 * 12_000)
    private var slotFill = 0
    private var collecting = false
    @Volatile private var decodeBusy = false
    private var mode by mutableStateOf("FT8")
    private var band by mutableStateOf("20m")
    private var dial by mutableStateOf("14.074")
    private var dialBanner by mutableStateOf(tuneFor("FT8", "20m")!!.banner)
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
        heard = loadHeardHistory()
        adifCount = loadAdifCount()
        setContent { Screen() }
        if (intent.getBooleanExtra("decode_fixture", false)) decodeFixture()
        val locationGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (requestStartupFix(locationGranted)) requestOneFix()
        else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        intent.getStringExtra("sdr_dial")?.let {
            dial = it
            parseFrequency(it)?.let { hz -> bandNear(hz)?.let { found -> band = found } }
        }
        if (intent.getBooleanExtra("sdr", false)) startSdr()
    }

    override fun onStop() {
        // Receive is user-started and held by QrgListeningService; closing the UI is not Stop.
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
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("QRG  $CALLSIGN", color = Color(0xFFE0A100), fontFamily = FontFamily.Monospace)
                    Text(state.name.uppercase(), color = if (state == EarState.Listening) Color(0xFFE0A100) else Color(0xFF9AA6AE), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Band · mode · dial", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                        Text("$band · $mode · $dial MHz", color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                    }
                    Button(onClick = { showTunePicker = true }) { Text("Change") }
                }
                OutlinedTextField(
                    value = dial,
                    onValueChange = {
                        dial = it
                        dialBanner = matchFrequency(it).banner
                        parseFrequency(it)?.let { hz -> bandNear(hz)?.let { found -> band = found } }
                        retuneIfListening()
                    },
                    label = { Text("Dial MHz") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Text(dialBanner, color = Color(0xFFE8EEF2))
                Text(state.name, color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                Text(sourceLabel, color = Color(0xFF9AA6AE))
                Text(status, color = Color(0xFF9AA6AE))
                Text("0–3000 Hz, 2.9 Hz bins, same as WSJT-X and JS8Call. New at the top.", color = Color(0xFF9AA6AE))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(Color(0xFF000000))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            waterfallTick
                            drawImage(
                                image = waterfall.bitmap.asImageBitmap(),
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                            )
                        }
                        FrequencyTicks()
                    }
                    if (showStrip) BandStrip(band, dial)
                }
                Text("peak ${(peak * 100).toInt()}%", color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Heard · ${heard.size} saved · bridge, not WSJT-X", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                    Button(onClick = { showHeardWindow = true }) { Text("History") }
                }
                if (heard.isEmpty()) {
                    Text("No decodes yet.", color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace)
                } else {
                    val headerColor = Color(0xFF9AA6AE)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("UTC", Modifier.weight(1.0f), color = headerColor, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("CALL", Modifier.weight(1.15f), color = headerColor, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("GRID", Modifier.weight(0.8f), color = headerColor, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("RPT", Modifier.weight(0.65f), color = headerColor, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("MESSAGE", Modifier.weight(2.4f), color = headerColor, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    heard.take(6).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selectedHeard == item) Color(0xFF25303A) else Color.Transparent)
                                .clickable { selectedHeard = item },
                        ) {
                            Text(item.utc, Modifier.weight(1.0f), color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                            Text(item.callsign ?: "", Modifier.weight(1.15f), color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                            Text(item.grid ?: "", Modifier.weight(0.8f), color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                            Text(item.report ?: "", Modifier.weight(0.65f), color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                            Text(item.text, Modifier.weight(2.4f), color = Color(0xFFE8EEF2), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                    val selected = selectedHeard
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            selected?.let { "Selected ${it.callsign ?: "decode"} · confirm a completed QSO before logging." }
                                ?: "Tap a decode, then confirm a completed QSO to log it.",
                            modifier = Modifier.weight(1f),
                            color = Color(0xFF9AA6AE),
                            fontSize = 11.sp,
                        )
                        Button(onClick = { logSelectedDecode() }, enabled = selected?.callsign != null) { Text("Log QSO") }
                    }
                    Text("ADIF log · $adifCount manual QSO${if (adifCount == 1) "" else "s"}", color = Color(0xFF9AA6AE), fontSize = 11.sp)
                }
                val selectedReceiver = listings.firstOrNull { it.host == selectedHost }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Public SDR", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                        Text(
                            selectedReceiver?.name ?: "Automatic nearest receiver",
                            color = Color(0xFFE8EEF2),
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                    Button(onClick = {
                        showReceivers = true
                        refreshReceivers()
                    }) { Text("Choose") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { askMic() }, enabled = state != EarState.Listening) { Text("Mic") }
                    Button(onClick = { startSdr() }, enabled = state == EarState.Idle) { Text("SDR") }
                    Button(onClick = { stopAll() }, enabled = state != EarState.Idle) { Text("Stop") }
                    Button(onClick = { showTools = !showTools }) { Text(if (showTools) "Close tools" else "Tools") }
                }
                if (showTools) {
                    Text("Diagnostic tools", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { playTone() }, enabled = state == EarState.Idle) { Text("Speaker test") }
                        Button(onClick = { showStrip = !showStrip }) { Text(if (showStrip) "Hide strip" else "Show strip") }
                        Button(onClick = { decodeFixture() }) { Text("FT8 fixture") }
                    }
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
            if (showHeardWindow) HeardWindow()
            if (showTunePicker) TunePickerWindow()
            if (showReceivers) ReceiverPickerWindow()
        }
    }

    @Composable
    private fun TunePickerWindow() {
        AlertDialog(
            onDismissRequest = { showTunePicker = false },
            title = { Text("Band · mode · dial") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Band", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        bands().forEach { name ->
                            Button(onClick = { pickBand(name) }, colors = chipColors(name == band)) { Text(name) }
                        }
                    }
                    Text("Mode", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        modesOn(band).forEach { candidate ->
                            Button(onClick = { mode = candidate }, colors = chipColors(candidate == mode)) { Text(candidate) }
                        }
                    }
                    val dials = dialsFor(band, mode)
                    Text(if (dials.size > 1) "Dial frequency — choose one" else "Dial frequency", color = Color(0xFF9AA6AE), fontSize = 12.sp)
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                        items(dials, key = { "${it.band}-${it.mode}-${it.dialHz}" }) { tune ->
                            Button(
                                onClick = { showTune(tune); showTunePicker = false },
                                colors = chipColors(mhzText(tune.dialHz) == dial),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            ) { Text(tune.label, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showTunePicker = false }) { Text("Close") } },
        )
    }

    @Composable
    private fun ReceiverPickerWindow() {
        var query by remember { mutableStateOf("") }
        val available = filterReceivers(listings.filter { it.open }, query)
        val order = listOf("Northwest USA", "Northeast USA", "Southwest USA", "Southeast USA", "Central USA")
        val groups = available.groupBy(::receiverRegion).toList().sortedWith(
            compareBy<Pair<String, List<KiwiListing>>> { order.indexOf(it.first).let { index -> if (index < 0) Int.MAX_VALUE else index } }
                .thenBy { it.first },
        )
        AlertDialog(
            onDismissRequest = { showReceivers = false },
            title = { Text("Public SDR receivers · ${available.size} available") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (receiversLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                        Text(receiverNote, color = Color(0xFF9AA6AE), fontSize = 11.sp)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search receiver, place, country") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                        groups.forEach { (region, rows) ->
                            item(key = "region-$region") { Text(region, color = Color(0xFFE0A100), fontSize = 12.sp) }
                            items(rows, key = { it.host }) { row ->
                                val km = if (userLat != null && userLon != null && row.lat != null && row.lon != null) {
                                    " · ${distanceKm(userLat!!, userLon!!, row.lat, row.lon).toInt()} km"
                                } else ""
                                Button(
                                    onClick = { chooseReceiver(row); showReceivers = false },
                                    colors = chipColors(row.host == selectedHost),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                ) { Text("${row.name} · ${row.users}/${row.usersMax}$km", fontSize = 11.sp, maxLines = 1) }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showReceivers = false }) { Text("Close") } },
        )
    }

    @Composable
    private fun HeardWindow() {
        var query by remember { mutableStateOf("") }
        val rows = heard.filter { item ->
            query.isBlank() || listOfNotNull(item.callsign, item.grid, item.report, item.text)
                .any { it.contains(query, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showHeardWindow = false },
            title = { Text("Heard history · ${rows.size} matches") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search callsign, grid, report, message") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                        items(rows, key = { "${it.utc}-${it.text}" }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selectedHeard == item) Color(0xFF25303A) else Color.Transparent)
                                    .clickable { selectedHeard = item; showHeardWindow = false }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(item.utc, Modifier.weight(0.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.band ?: "?", Modifier.weight(0.55f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.mode ?: "?", Modifier.weight(0.7f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.dialMhz ?: "?", Modifier.weight(0.9f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.callsign ?: "", Modifier.weight(1.0f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.grid ?: item.report.orEmpty(), Modifier.weight(0.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(item.text, Modifier.weight(1.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showHeardWindow = false }) { Text("Close") } },
        )
    }

    private fun pickBand(name: String) {
        band = name
        if (mode !in modesOn(name)) mode = modesOn(name).firstOrNull() ?: mode
        dialBanner = "Select a $name $mode dial, or enter one manually."
    }

    private fun showTune(tune: DecodeTune) {
        mode = tune.mode
        band = tune.band
        dial = mhzText(tune.dialHz)
        dialBanner = tune.banner
        retuneIfListening()
    }

    @Composable
    private fun chipColors(selected: Boolean) = if (selected) {
        ButtonDefaults.buttonColors(
            containerColor = Color(0xFFE0A100),
            contentColor = Color(0xFF0E1114),
        )
    } else {
        ButtonDefaults.buttonColors(
            containerColor = Color(0xFF1A1F24),
            contentColor = Color(0xFFE8EEF2),
        )
    }

    @Composable
    private fun FrequencyTicks() {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 11.sp.toPx()
                color = android.graphics.Color.parseColor("#C5D0D6")
            }
            drawIntoCanvas { canvas ->
                listOf(0L, 1_000L, 2_000L, 3_000L).forEach { hz ->
                    val x = size.width * hz / WATERFALL_HZ.toFloat()
                    val label = hz.toString()
                    val drawn = if (hz == WATERFALL_HZ) x - paint.measureText(label) else x
                    canvas.nativeCanvas.drawText(label, drawn, size.height - 6f, paint)
                }
            }
        }
    }

    @Composable
    private fun BandStrip(bandName: String, dialText: String) {
        val dialHz = parseFrequency(dialText)
        val spans = if (dialHz == null) emptyList() else waterfallSpans(bandName, dialHz)
        val rows = (spans.maxOfOrNull { it.row } ?: -1) + 1
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height((28 * rows.coerceAtLeast(1) + 4).dp)
                .background(Color(0xFF12161A)),
        ) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 11.sp.toPx()
                color = android.graphics.Color.WHITE
            }
            if (dialHz != null) {
                spans.forEach { item ->
                    val left = size.width * waterfallFraction(item.startHz, dialHz)
                    val right = size.width * waterfallFraction(item.endHz, dialHz)
                    val top = 4f + item.row * 28f
                    drawRect(
                        color = if (item.signal) Color(0xFF1E4F86) else Color(0xFF8A6410),
                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                        size = androidx.compose.ui.geometry.Size((right - left).coerceAtLeast(3f), 22f),
                    )
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(item.label, left + 4f, top + 15f, paint)
                    }
                }
            }
        }
        Text(
            "Same 0–3000 Hz window as the waterfall. Gold is a dial window. Blue is a signal.",
            color = Color(0xFF9AA6AE),
            fontSize = 12.sp,
        )
    }

    private fun decodeFixture() {
        Thread {
            val file = java.io.File(cacheDir, "ft8-k1abc-w9xyz.wav")
            if (!file.exists()) {
                assets.open("ft8-k1abc-w9xyz.wav").use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
            }
            val text = Ft8Bridge.decodeWav(file.absolutePath)
            Log.i("QRG", "fixture bridge: $text")
            runOnUiThread {
                status = "Fixture bridge, not WSJT-X: $text"
            }
        }.start()
    }

    private fun retuneIfListening() {
        val hz = parseFrequency(dial) ?: return
        if (bandNear(hz) == null) return
        collecting = false
        slotFill = 0
        kiwi?.tune(dialKhz(hz))
    }

    private fun refreshReceivers() {
        receiversLoading = true
        receiverNote = "Reading the KiwiSDR directory, then checking who answers. USA first."
        Thread {
            val lookup = KiwiClient.loadLive()
            val live = lookup.listings
            val nearest = nearestOpen(live, userLat, userLon)
            mainHandler.post {
                receiversLoading = false
                listings = live
                if (selectedHost.isEmpty()) selectedHost = nearest?.host ?: ""
                val usa = live.count { it.country == "USA" }
                receiverNote = when {
                    live.isEmpty() && lookup.directoryPages == 0 ->
                        "Kiwi directory did not answer. Checked ${lookup.seeds} fallback receivers; ${lookup.statusReplies} replied."
                    live.isEmpty() && lookup.statusReplies == 0 ->
                        "Directory loaded ${lookup.seeds} receivers, but no receiver status page answered. Network may block port 8073."
                    live.isEmpty() ->
                        "${lookup.statusReplies} receiver status pages answered, but none permit the public API."
                    userLat == null -> "$usa USA answered, ${live.size} total. No fix, so the default is not nearest."
                    nearest == null -> "$usa USA answered, ${live.size} total. None have an open slot."
                    else -> "$usa USA answered, ${live.size} total. Default is the nearest open receiver."
                }
            }
        }.start()
    }

    private fun chooseReceiver(row: KiwiListing) {
        if (!row.open) return
        selectedHost = row.host
        val plan = receiverSelectionPlan(state, kiwi != null)
        if (plan.stopCurrent) {
            sdrGen++
            kiwi?.stop()
            kiwi = null
            stopListenNow()
            stopPlayback()
        }
        if (plan.startSelected) {
            state = EarState.Listening
            status = "Connecting ${row.name}"
            connectSdr(row)
        }
    }

    private fun startSdr() {
        if (state != EarState.Idle) return
        val hz = parseFrequency(dial)
        if (hz == null) {
            status = "Set a dial first."
            return
        }
        stopListenNow()
        val gen = ++sdrGen
        state = EarState.Listening
        status = "Checking which receivers answer."
        sourceLabel = "SDR · bridge, not WSJT-X"
        Thread {
            val lookup = if (listings.isEmpty()) KiwiClient.loadLive() else KiwiLookup(listings, 0, listings.size, listings.size)
            val live = lookup.listings
            val chosen = live.firstOrNull { it.host == selectedHost && it.open }
                ?: nearestOpen(live, userLat, userLon)
            if (gen != sdrGen) return@Thread
            mainHandler.post {
                if (gen != sdrGen) return@post
                listings = live
                if (chosen == null) {
                    status = "No public receiver with an open API slot."
                    state = EarState.Idle
                    return@post
                }
                selectedHost = chosen.host
                connectSdr(chosen)
            }
        }.start()
    }

    private fun connectSdr(listing: KiwiListing) {
        val hz = parseFrequency(dial) ?: return
        sourceLabel = "SDR ${listing.place} · bridge, not WSJT-X"
        status = "Connecting ${listing.name}"
        QrgListeningService.start(this, "SDR", dial)
        sdrWrite = 0
        sdrHave = 0
        sdrHop = 0
        collecting = false
        val gen = sdrGen
        kiwi = KiwiClient(
            onPcm = { rate, samples -> onSdrPcm(rate, samples) },
            onText = { line -> mainHandler.post { if (gen == sdrGen) status = line } },
        ).also { it.start(listing, dialKhz(hz)) }
    }

    private fun onSdrPcm(rate: Int, pcm: ShortArray) {
        pushSdrWaterfall(shortsToFloat(resampleShorts(pcm, rate, SAMPLE_RATE)))
        val into = System.currentTimeMillis() % 15_000
        if (!collecting) {
            if (into < 500) {
                collecting = true
                slotFill = 0
            }
            return
        }
        val twelve = resampleShorts(pcm, rate, 12_000)
        val n = minOf(slot12.size - slotFill, twelve.size)
        if (n > 0) {
            twelve.copyInto(slot12, slotFill, 0, n)
            slotFill += n
        }
        if (slotFill >= slot12.size) {
            collecting = false
            decodeSlot(slot12.copyOf())
        }
    }

    private fun pushSdrWaterfall(samples: FloatArray) {
        var max = 0f
        for (sample in samples) {
            val level = kotlin.math.abs(sample)
            if (level > max) max = level
            sdrRing[sdrWrite] = sample
            sdrWrite = (sdrWrite + 1) % FFT_N
            if (sdrHave < FFT_N) sdrHave++
            sdrHop++
            if (sdrHave == FFT_N && sdrHop >= WATERFALL_HOP) {
                sdrHop = 0
                val frame = FloatArray(FFT_N)
                var k = sdrWrite
                for (j in frame.indices) {
                    frame[j] = sdrRing[k]
                    k = (k + 1) % FFT_N
                }
                val row = waterfallRow(frame)
                mainHandler.post {
                    peak = max
                    waterfall.push(row)
                    waterfallTick++
                }
            }
        }
    }

    private fun decodeSlot(pcm: ShortArray) {
        if (decodeBusy) {
            mainHandler.post { status = "Bridge busy. Slot skipped." }
            return
        }
        decodeBusy = true
        Thread {
            val file = java.io.File(cacheDir, "sdr-slot.wav")
            writePcmWav(file.absolutePath, pcm, 12_000)
            val text = Ft8Bridge.decodeWav(file.absolutePath)
            Log.i("QRG", "sdr bridge: $text")
            decodeBusy = false
            mainHandler.post {
                status = "Bridge, not WSJT-X. $text"
                val capturedBand = band
                val capturedMode = mode
                val capturedDial = dial
                val incoming = text.lineSequence().mapNotNull { parseHeardDecode(it, utcNow(), capturedBand, capturedMode, capturedDial) }.toList()
                if (incoming.isNotEmpty()) {
                    heard = mergeHeardDecodes(heard, incoming, limit = HEARD_HISTORY_LIMIT)
                    saveHeardHistory(heard)
                }
            }
        }.start()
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
                userLat = location.latitude
                userLon = location.longitude
                gridNote = "GPS ${location.latitude.format()} ${location.longitude.format()} → $computed"
            }
        }
        try {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, mainLooper)
            manager.getLastKnownLocation(provider)?.let { last ->
                val computed = maidenhead(last.latitude, last.longitude)
                grid = computed
                userLat = last.latitude
                userLon = last.longitude
                gridNote = "Last fix ${last.latitude.format()} ${last.longitude.format()} → $computed. Waiting for a fresh one."
            }
        } catch (security: SecurityException) {
            gridNote = "Location permission denied. Type the grid."
        }
    }

    private fun startListen() {
        stopPlayback()
        val opened = openMic()
        if (opened == null) {
            status = "Mic did not open."
            return
        }
        val (recorder, label) = opened
        sourceLabel = label
        record = recorder
        stopListen = false
        state = EarState.Listening
        status = "Listening. Speaker is off. 2.9 Hz bins."
        recorder.startRecording()
        QrgListeningService.start(this, "Mic", dial)
        listenThread = Thread {
            val ring = FloatArray(FFT_N)
            var write = 0
            var have = 0
            var sinceHop = 0
            val buf = ShortArray(4096)
            while (!stopListen) {
                val n = recorder.read(buf, 0, buf.size)
                if (n <= 0) continue
                var max = 0
                for (i in 0 until n) {
                    val a = abs(buf[i].toInt())
                    if (a > max) max = a
                    ring[write] = buf[i] / 32768f
                    write = (write + 1) % FFT_N
                    if (have < FFT_N) have++
                    sinceHop++
                    if (have == FFT_N && sinceHop >= WATERFALL_HOP) {
                        sinceHop = 0
                        val frame = FloatArray(FFT_N)
                        var k = write
                        for (j in frame.indices) {
                            frame[j] = ring[k]
                            k = (k + 1) % FFT_N
                        }
                        val row = waterfallRow(frame)
                        val level = max / 32768f
                        mainHandler.post {
                            peak = level
                            waterfall.push(row)
                            waterfallTick++
                        }
                    }
                }
            }
        }.also { it.start() }
    }

    private fun openMic(): Pair<AudioRecord, String>? {
        val min = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (min <= 0) return null
        val audioManager = getSystemService(AudioManager::class.java)
        val tryUnprocessed = audioManager.getProperty(
            AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED
        ) == "true"
        val choices = buildList {
            if (tryUnprocessed) add(MediaRecorder.AudioSource.UNPROCESSED to "unprocessed")
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "voice recognition")
            add(MediaRecorder.AudioSource.MIC to "mic")
        }
        for ((src, name) in choices) {
            val recorder = AudioRecord(
                src,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                min * 4,
            )
            if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                return recorder to "mic source: $name · 2.9 Hz bins"
            }
            recorder.release()
        }
        return null
    }

    private fun playTone() {
        if (state == EarState.Listening) {
            stopListenNow()
            QrgListeningService.stop(this)
        }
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

    private fun loadHeardHistory(): List<HeardDecode> =
        decodeHeardHistory(getSharedPreferences(HEARD_PREFS, MODE_PRIVATE).getString(HEARD_KEY, "").orEmpty())

    private fun saveHeardHistory(entries: List<HeardDecode>) {
        getSharedPreferences(HEARD_PREFS, MODE_PRIVATE).edit()
            .putString(HEARD_KEY, encodeHeardHistory(entries, HEARD_HISTORY_LIMIT))
            .apply()
    }

    private fun loadAdifCount(): Int = getSharedPreferences(ADIF_PREFS, MODE_PRIVATE)
        .getString(ADIF_KEY, "").orEmpty().split("<EOR>").count { it.isNotBlank() }

    private fun logSelectedDecode() {
        val selected = selectedHeard ?: return
        val qso = qsoFromHeard(selected, selected.band ?: band, selected.dialMhz ?: dial, utcDateNow(), selected.mode ?: mode)
        if (qso == null) {
            status = "That decode has no callsign to log."
            return
        }
        val prefs = getSharedPreferences(ADIF_PREFS, MODE_PRIVATE)
        val current = prefs.getString(ADIF_KEY, "").orEmpty()
        prefs.edit().putString(ADIF_KEY, current + qso.toAdif()).apply()
        adifCount++
        status = "Logged ${qso.callsign} to local ADIF."
    }

    private fun stopAll() {
        QrgListeningService.stop(this)
        sdrGen++
        kiwi?.stop()
        kiwi = null
        collecting = false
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
private fun utcNow(): String = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.now())

private fun utcDateNow(): String = java.time.format.DateTimeFormatter.BASIC_ISO_DATE
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.now())

private fun waterfallColor(v: Float): Color {
    val x = v.coerceIn(0f, 1f)
    return when {
        x < 0.33f -> Color(0f, 0f, x / 0.33f)
        x < 0.66f -> Color(0f, (x - 0.33f) / 0.33f, 1f)
        else -> Color((x - 0.66f) / 0.34f, 1f, 1f - (x - 0.66f) / 0.34f)
    }
}
