// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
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

private const val SAMPLE_RATE = 48_000
private const val HEARD_PREFS = "heard_history"
private const val HEARD_KEY = "entries"
private const val ADIF_PREFS = "adif_log"
private const val ADIF_KEY = "records"
private val MinTouch = 48.dp
private var askedNotificationPermission = false
private const val LOCATION_PERMISSION_DENIED =
    "Location permission denied. Type the grid, or allow Location in Android Settings > Apps > QSO2Go."

enum class EarState { Idle, Listening, Playing }

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var listenThread: Thread? = null
    @Volatile private var stopListen = false

    private var settings by mutableStateOf(AppSettings())
    private var showSettings by mutableStateOf(false)
    private var state by mutableStateOf(EarState.Idle)
    private var status by mutableStateOf("Idle. Mic and speaker do not run together.")
    private var sourceLabel by mutableStateOf("mic source not opened")
    private var peak by mutableFloatStateOf(0f)
    private val waterfall = WaterfallImage()
    private var waterfallTick by mutableStateOf(0)
    private var waterfallExpanded by mutableStateOf(true)
    private var showTunePicker by mutableStateOf(false)
    private var activeTab by mutableStateOf("Main")
    private var inputSource by mutableStateOf("Public SDR")
    private var showSourcePicker by mutableStateOf(false)
    private var tuneSection by mutableStateOf("Band")
    private var confirmLog by mutableStateOf(false)
    private var historyQuery by mutableStateOf("")
    private var receiveQuery by mutableStateOf("")
    private var logQuery by mutableStateOf("")
    private var savedAdif by mutableStateOf("")
    private val mainScroll = ScrollState(0)
    private val historyScroll = LazyListState()
    private val receiveScroll = LazyListState()
    private val logScroll = LazyListState()
    @Volatile private var tuneGeneration = 0
    private var showTools by mutableStateOf(false)
    private var heard by mutableStateOf(emptyList<HeardDecode>())
    private var selectedHeard by mutableStateOf<HeardDecode?>(null)
    private var userLat: Double? = null
    private var userLon: Double? = null
    private var listings by mutableStateOf(emptyList<KiwiListing>())
    private var showReceivers by mutableStateOf(false)
    private var receiversLoading by mutableStateOf(false)
    private var receiverNote by mutableStateOf("Receivers appear after they answer.")
    private var selectedHost by mutableStateOf("")
    private var kiwi: KiwiClient? = null
    private val sdrLock = Any()
    @Volatile private var sdrGen = 0
    @Volatile private var collectAfterMs = 0L
    private val sdrRing = FloatArray(FFT_N)
    private var sdrWrite = 0
    private var sdrHave = 0
    private var sdrHop = 0
    private var sdrInputRate = 0
    private var decodeResampler = StreamingPcmResampler(12_000, 12_000)
    private var waterfallResampler = StreamingPcmResampler(12_000, SAMPLE_RATE)
    private val js8Collectors = listOf("Normal", "Fast", "Turbo", "Slow", "Ultra").map { Js8Collector(it) }
    private val ft8Collector = Ft8SlotCollector()
    private data class Ft8SlotContext(val tuning: Int, val receive: ReceiveContext, val date: String)
    private val ft8Contexts = mutableMapOf<Long, Ft8SlotContext>()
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
        if (granted) startListen()
        else status = "Mic permission denied. Allow Microphone in Android Settings > Apps > QSO2Go > Permissions, then press Start receive."
    }

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestOneFix() else gridNote = LOCATION_PERMISSION_DENIED
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) exportAdif(uri)
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotificationPermission &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotificationPermission = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReceiveSession.register(receiveController)
        settings = SettingsStore.load(this)
        inputSource = settings.defaultInput
        band = settings.defaultBand
        mode = settings.defaultMode
        grid = settings.grid
        applyPrimaryDial()
        heard = loadHeardHistory()
        savedAdif = getSharedPreferences(ADIF_PREFS, MODE_PRIVATE).getString(ADIF_KEY, "").orEmpty()
        setContent { Screen() }
        if (intent.getBooleanExtra("decode_fixture", false)) decodeFixture()
        if (intent.getBooleanExtra("decode_js8_fixture", false)) decodeJs8Fixture()
        if (settings.gridFromLocation) askGrid()
        intent.getStringExtra("sdr_dial")?.let {
            dial = it
            parseFrequency(it)?.let { hz -> bandNear(hz)?.let { found -> band = found } }
        }
        if (intent.getBooleanExtra("sdr", false)) startSdr()
        refreshReceivers()
    }

    override fun onStop() {
        // Receive is user-started and held by Qso2goListeningService; closing the UI is not Stop.
        super.onStop()
    }

    override fun onDestroy() {
        ReceiveSession.unregister(receiveController)
        if (!isChangingConfigurations && state != EarState.Idle) stopAll()
        super.onDestroy()
    }

    private val receiveController = object : ReceiveController {
        override fun stopFromService() = runOnUiThread { stopAll() }
        override fun isReceiving(): Boolean = state == EarState.Listening
    }

    @Composable
    private fun Screen() {
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        BackHandler(enabled = state != EarState.Idle && !showSettings) { moveTaskToBack(true) }
        val keepScreenOn = state != EarState.Idle && settings.keepScreenOn
        LaunchedEffect(keepScreenOn) {
            if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        Qso2goTheme(settings.nightMode) {
            Scaffold(
                modifier = if (showSettings) Modifier.clearAndSetSemantics {} else Modifier,
                topBar = {
                    if (landscape) {
                        LandscapeReceiveHeader(settings, band, mode, dial, state,
                            onNightToggle = { updateSettings(settings.copy(nightMode = !settings.nightMode)) },
                            onSettings = { showSettings = true }, onStop = { stopAll() })
                    } else
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding().padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (settings.callsign.isBlank()) stringResource(R.string.station_title)
                                else stringResource(R.string.station_title_with_callsign, settings.callsign),
                                Modifier.weight(1f).padding(end = 8.dp),
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            UtcClock(Modifier.padding(end = 8.dp))
                            Text(
                                state.name.uppercase(),
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = when (state) {
                                    EarState.Listening -> if (LocalNight.current) MaterialTheme.colorScheme.onSurface else Color(0xFF4CD964)
                                    EarState.Playing -> MaterialTheme.colorScheme.primary
                                    EarState.Idle -> Color.Unspecified
                                },
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$band · $mode · $dial MHz", Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            val nightDescription = stringResource(if (settings.nightMode) R.string.night_mode_on else R.string.night_mode_off)
                            TextButton(
                                onClick = { updateSettings(settings.copy(nightMode = !settings.nightMode)) },
                                modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = nightDescription },
                            ) {
                                Text(stringResource(if (settings.nightMode) R.string.night_toggle_day else R.string.night_toggle_night))
                            }
                            TextButton(onClick = { showSettings = true }, modifier = Modifier.heightIn(min = MinTouch)) {
                                Text(stringResource(R.string.settings_title))
                            }
                        }
                        if (state != EarState.Idle) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sourceLabel, Modifier.weight(1f), fontSize = 12.sp)
                                Button(onClick = { stopAll() }, modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = "Stop receiving" }) { Text("Stop") }
                            }
                        }
                    }
                },
                bottomBar = {
                    NavigationBar {
                        listOf("Main", "Receive", "History", "Log").forEach { name ->
                            NavigationBarItem(selected = activeTab == name, onClick = { activeTab = name },
                                icon = { Text(when (name) { "Main" -> "⌂"; "Receive" -> "≈"; "History" -> "≡"; else -> "✓" }, Modifier.clearAndSetSemantics {}) },
                                label = { Text(name) })
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                    val tabState = rememberSaveableStateHolder()
                    tabState.SaveableStateProvider(activeTab) {
                    when (activeTab) {
                        "Main" -> if (landscape) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) { MainTab() }
                            }
                        } else MainTab()
                        "Receive" -> ReceiveTab()
                        "History" -> HistoryScreen(historyForContext(heard, band, mode), band, mode,
                            historyQuery, { historyQuery = it }, settings, ::updateSettings, settings.callsign,
                            remember(savedAdif) { parseWorkedCalls(savedAdif) }, selectedHeard,
                            { selectedHeard = it }, historyScroll) { DecodeLogBar() }
                        "Log" -> LogTab()
                    }
                    }
                }
            }
            if (showTunePicker) TunePickerWindow()
            if (showReceivers) ReceiverPickerWindow()
            if (showSourcePicker) SourcePicker()
            if (confirmLog) ConfirmLogWindow()
            if (showSettings) SettingsScreen(settings, ::updateSettings, ::askGrid) { showSettings = false }
        }
    }

    @Composable
    private fun MainTab() {
        Column(Modifier.fillMaxSize().verticalScroll(mainScroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!settings.firstRunDone) FirstRunCard(settings.callsign, ::askGrid) { updateSettings(settings.copy(callsign = it, firstRunDone = true)) }
            Text("Station setup", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            Text("Input / source", Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(inputSource)
                    if (inputSource == "Public SDR") Text(listings.firstOrNull { it.host == selectedHost }?.name ?: "Automatic receiver · nearest with GPS", fontSize = 12.sp)
                }
                Button(onClick = { showSourcePicker = true }, modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = "Choose input source" }) { Text("Source") }
                if (inputSource == "Public SDR") Button(onClick = { showReceivers = true }, modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = "Choose public SDR receiver" }) { Text("Receiver") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { tuneSection = "Band"; showTunePicker = true }, Modifier.weight(1f).heightIn(min = MinTouch).semantics { contentDescription = "Choose band, currently $band" }) { Text("Band: $band", fontSize = 12.sp) }
                Button(onClick = { tuneSection = "Mode"; showTunePicker = true }, Modifier.weight(1f).heightIn(min = MinTouch).semantics { contentDescription = "Choose mode, currently $mode" }) { Text("Mode: $mode", fontSize = 12.sp) }
                Button(onClick = { tuneSection = "Dial"; showTunePicker = true }, Modifier.weight(1f).heightIn(min = MinTouch).semantics { contentDescription = "Choose dial frequency" }) { Text("Dials", fontSize = 12.sp) }
            }
            DialField(value = dial, onApply = {
                dial = it; dialBanner = matchFrequency(it).banner
                parseFrequency(it)?.let { hz -> bandNear(hz)?.let { found -> band = found } }
                retuneIfListening()
            }, modifier = Modifier.fillMaxWidth())
            Text(dialBanner, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (inputSource == "Mic") askMic() else startSdr() }, modifier = Modifier.heightIn(min = MinTouch), enabled = state == EarState.Idle && inputSource != "USB audio (unavailable)") { Text("Start receive") }
                Button(onClick = { stopAll() }, modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = "Stop receiving" }, enabled = state != EarState.Idle) { Text("Stop") }
            }
            Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 12.sp)
            OutlinedTextField(value = grid, onValueChange = { updateGrid(it.uppercase().take(6)) }, label = { Text("My grid") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { askGrid() }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Use GPS once") }
                Text(gridNote, Modifier.padding(start = 8.dp), fontSize = 12.sp)
            }
            TextButton(onClick = { showTools = !showTools }, modifier = Modifier.heightIn(min = MinTouch)) { Text(if (showTools) "Hide diagnostics" else "Diagnostics") }
            if (showTools) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { playTone() }, modifier = Modifier.heightIn(min = MinTouch), enabled = state == EarState.Idle) { Text("Speaker test") }
                    Button(onClick = { decodeFixture() }, modifier = Modifier.heightIn(min = MinTouch), enabled = state == EarState.Idle && !decodeBusy) { Text("FT8 fixture") }
                    Button(onClick = { decodeJs8Fixture() }, modifier = Modifier.heightIn(min = MinTouch), enabled = state == EarState.Idle && !decodeBusy) { Text("JS8 fixture") }
                }
                Text("Fixture output is diagnostic only; never saved as heard traffic.", fontSize = 12.sp)
            }
        }
    }

    @Composable
    private fun SourcePicker() {
        AlertDialog(onDismissRequest = { showSourcePicker = false }, title = { Text("Receive input") }, text = {
            Column {
                listOf("Mic", "Public SDR", "USB audio (unavailable)").forEach { source ->
                    Button(onClick = {
                        if (inputSource != source && state != EarState.Idle) stopAll()
                        inputSource = source; showSourcePicker = false
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), enabled = source != "USB audio (unavailable)", colors = chipColors(inputSource == source)) { Text(source) }
                }
                Text("Mic is capture-only.", fontSize = 12.sp)
            }
        }, confirmButton = { TextButton(onClick = { showSourcePicker = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Close") } })
    }

    @Composable
    private fun ReceiveTab() {
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        var rxOnly by rememberSaveable { mutableStateOf(false) }
        val rxOffsetHz = settings.rxOffsetHz
        val entries = remember(heard, band, mode, dial) { decodesForContext(heard, band, mode, dial) }
        val markers = remember(entries, settings.callsign) {
            val latest = entries.firstOrNull() ?: return@remember emptyList()
            entries.asSequence()
                .takeWhile { it.utcDate == latest.utcDate && it.utc == latest.utc }
                .mapNotNull { item ->
                    item.audioHz?.let { WaterfallMarker(it, item.callsign.orEmpty(), decodeAddressedToMe(item, settings.callsign)) }
                }
                .take(30)
                .toList()
        }
        val visible = remember(entries, rxOnly, rxOffsetHz) {
            if (rxOnly) entries.filter { item ->
                item.audioHz?.let { it in (rxOffsetHz - 100)..(rxOffsetHz + 100) } == true
            } else entries
        }
        val waterfallControls: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { waterfallExpanded = !waterfallExpanded }, modifier = Modifier.heightIn(min = MinTouch)) {
                    Text(if (waterfallExpanded) "Collapse waterfall" else "Expand waterfall")
                }
                RxFilterChip(rxOnly) { rxOnly = !rxOnly }
            }
        }
        val waterfallPanel: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.fillMaxWidth()) {
                if (waterfallExpanded) {
                    WaterfallView(
                        waterfall.bitmap, waterfallTick, rxOffsetHz, markers, LocalNight.current,
                        state == EarState.Listening,
                        onSetOffset = { if (it != settings.rxOffsetHz) updateSettings(settings.copy(rxOffsetHz = it)) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state == EarState.Idle) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!landscape) Text("Not receiving")
                            Button(
                                onClick = { if (inputSource == "Mic") askMic() else startSdr() },
                                modifier = Modifier.heightIn(min = MinTouch),
                            ) { Text("Start receive") }
                        }
                    }
                }
            }
        }
        val receiveStatus: @Composable () -> Unit = {
            Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 12.sp,
                maxLines = if (landscape) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            if (inputSource == "Mic") {
                Text("Mic input is waterfall-only for now. Decoding needs the Public SDR source.",
                    color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
            if (!landscape && state == EarState.Listening) Text(sourceLabel, fontSize = 12.sp)
        }
        val decoderAvailability: @Composable () -> Unit = {
            if (mode != "FT8" && mode != "JS8") {
                Text("$mode decoder unavailable", color = MaterialTheme.colorScheme.primary)
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    waterfallControls()
                    receiveStatus()
                    if (waterfallExpanded) waterfallPanel(Modifier.weight(1f))
                    BandStrip(band, dial)
                }
                Column(Modifier.weight(1f)) {
                    decoderAvailability()
                    Box(Modifier.weight(1f)) { DecodeList(visible, false) }
                }
            }
            return
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$mode receive", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            receiveStatus()
            waterfallControls()
            waterfallPanel(Modifier.height(if (waterfallExpanded) 160.dp else 0.dp))
            BandStrip(band, dial)
            decoderAvailability()
            Box(Modifier.weight(1f)) { DecodeList(visible, false) }
        }
    }

    @Composable
    private fun DecodeList(entries: List<HeardDecode>, history: Boolean) {
        val query = if (history) historyQuery else receiveQuery
        val queryLabel = if (history) "Search history · call, grid, band, mode, dial" else "Search active $mode decodes"
        DecodeResults(entries, mode, query, { if (history) historyQuery = it else receiveQuery = it },
            queryLabel, settings, settings.callsign, remember(savedAdif) { parseWorkedCalls(savedAdif) },
            selectedHeard, { selectedHeard = it }, if (history) historyScroll else receiveScroll) { DecodeLogBar() }
    }

    @Composable
    private fun DecodeLogBar() {
        selectedHeard?.let { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(displayHeardCall(item.callsign, item.mode), Modifier.weight(1f), fontSize = 12.sp)
                Button(onClick = { confirmLog = true }, modifier = Modifier.heightIn(min = MinTouch), enabled = item.callsign != null && item.band != null && item.mode != null && item.dialMhz != null) { Text("Log QSO…") }
            }
        }
    }

    @Composable
    private fun LogTab() {
        LogScreen(
            savedAdif,
            logQuery,
            { logQuery = it },
            onSave = { saveAdif(it) },
            onShare = { shareAdif() },
            onExport = {
                val date = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
                    .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
                exportLauncher.launch(getString(R.string.log_export_filename, date))
            },
            listState = logScroll,
        )
    }

    @Composable
    private fun ConfirmLogWindow() {
        var date by remember { mutableStateOf("") }
        var time by remember { mutableStateOf("") }
        var confirmedGrid by remember { mutableStateOf("") }
        val item = selectedHeard ?: return
        val validDate = runCatching { java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }.isSuccess && date.length == 8
        val validTime = Regex("\\d{2}:\\d{2}:\\d{2}").matches(time) && runCatching { java.time.LocalTime.parse(time) }.isSuccess
        val normalizedGrid = confirmedGrid.trim().uppercase()
        val validGrid = normalizedGrid.isEmpty() || Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?").matches(normalizedGrid)
        AlertDialog(onDismissRequest = { confirmLog = false }, title = { Text("Confirm completed QSO") }, text = {
            Column(Modifier.verticalScroll(remember { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (item.mode == "JS8") "JS8 frame and callsign are unverified. Only log if you independently completed this contact." else "Only log if you completed this contact. A decode is not a QSO.")
                Text("${displayHeardCall(item.callsign, item.mode)} · ${item.band} · ${item.mode} · ${item.dialMhz} MHz")
                Text("Captured near ${localClock(item.utc, item.utcDate)} local; this is not the confirmed contact time.", fontSize = 12.sp)
                if (item.mode == "JS8") Text(displayHeardText(item.text, item.mode), fontSize = 12.sp)
                Text("Enter the actual completed contact date and time in UTC.", fontSize = 12.sp)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Contact date UTC · YYYYMMDD") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Contact time UTC · HH:mm:ss") }, singleLine = true)
                OutlinedTextField(value = confirmedGrid, onValueChange = { confirmedGrid = it.uppercase() }, label = { Text("Confirmed contact grid · optional") }, singleLine = true)
            }
        }, confirmButton = { Button(onClick = { logSelectedDecode(date, time, normalizedGrid); confirmLog = false }, modifier = Modifier.heightIn(min = MinTouch), enabled = validDate && validTime && validGrid) { Text("Confirm and save") } }, dismissButton = { TextButton(onClick = { confirmLog = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Cancel") } })
    }

    @Composable
    private fun TunePickerWindow() {
        var query by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { showTunePicker = false }, title = { Text("Choose $tuneSection") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search $tuneSection") }, singleLine = true)
                LazyColumn(Modifier.fillMaxWidth().height(300.dp)) {
                    when (tuneSection) {
                        "Band" -> items(bands().filter { it.contains(query, true) }) { name ->
                            Button(onClick = { pickBand(name); showTunePicker = false }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), colors = chipColors(name == band)) { Text(name) }
                        }
                        "Mode" -> items(modesOn(band).filter { it.contains(query, true) }) { candidate ->
                            Button(onClick = { pickMode(candidate); showTunePicker = false }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), colors = chipColors(candidate == mode)) { Text(candidate) }
                        }
                        else -> items(dialsFor(band, mode).filter { it.label.contains(query, true) }) { tune ->
                            Button(onClick = { showTune(tune); showTunePicker = false }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), colors = chipColors(mhzText(tune.dialHz) == dial)) { Text(tune.label, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showTunePicker = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Close") } })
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
                    if (receiversLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                            Text(receiverNote, color = Color(0xFF9AA6AE), fontSize = 12.sp)
                        }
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
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).heightIn(min = MinTouch),
                                ) {
                                    Text(
                                        "${row.name} · ${row.users}/${row.usersMax}$km",
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { refreshReceivers() }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Refresh") }
                    Button(onClick = { showReceivers = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text("Close") }
                }
            },
        )
    }

    private fun pickBand(name: String) {
        band = name
        applyPrimaryDial()
    }

    private fun pickMode(name: String) {
        mode = name
        applyPrimaryDial()
    }

    private fun applyPrimaryDial() {
        val primary = tuneFor(mode, band)
        if (primary == null) {
            tuneGeneration++
            stopAll()
            dial = ""
            dialBanner = "No listed $band $mode dial. Choose another pair or enter a dial manually."
        } else showTune(primary)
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
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    } else {
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    }

    @Composable
    private fun BandStrip(bandName: String, dialText: String) {
        val dialHz = parseFrequency(dialText)
        val spans = if (dialHz == null) emptyList() else waterfallSpans(bandName, dialHz)
        val rows = (spans.maxOfOrNull { it.row } ?: -1) + 1
        val segments = spans.joinToString(", ") { it.label }.ifEmpty { "no segments" }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height((28 * rows.coerceAtLeast(1) + 4).dp)
                .background(Color(0xFF12161A))
                .semantics { contentDescription = "Band plan strip for $bandName, $segments" },
        ) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 12.sp.toPx()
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
            Log.i("QSO2Go", "fixture bridge: $text")
            runOnUiThread {
                status = "Fixture bridge, not WSJT-X: $text"
            }
        }.start()
    }

    private fun decodeJs8Fixture() {
        Thread {
            try {
                val name = "js8call-directed-allcall-73.wav"
                val file = java.io.File(cacheDir, name)
                assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
                val text = Js8Bridge.decodeWav(file.absolutePath, 0)
                check(text.lineSequence().any { it == "KN4CRD: @ALLCALL 73" }) { "$name -> $text" }
                Log.i("QSO2Go", "JS8Call synthetic fixture PASS (diagnostic, not RF): $name -> ${displayJs8DecodeResult(text)}")
                runOnUiThread { status = "JS8Call synthetic fixture PASS · not received traffic" }
            } catch (error: Exception) {
                Log.e("QSO2Go", "JS8 fixture failed", error)
                runOnUiThread { status = "JS8 fixture failed: ${error.message}" }
            }
        }.start()
    }

    private fun retuneIfListening() {
        synchronized(sdrLock) {
            tuneGeneration++
            collectAfterMs = System.currentTimeMillis() + 1_000
            resetFt8Collector()
            js8Collectors.forEach { it.window.reset() }
            val hz = parseFrequency(dial) ?: return
            if (bandNear(hz) == null) return
            kiwi?.tune(dialKhz(hz))
        }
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
        inputSource = "Public SDR"
        val plan = receiverSelectionPlan(state, kiwi != null)
        if (plan.stopCurrent) {
            synchronized(sdrLock) {
                sdrGen++
                kiwi?.stop()
                kiwi = null
                resetFt8Collector()
                js8Collectors.forEach { it.window.reset() }
            }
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
        askNotificationPermission()
        val hz = parseFrequency(dial)
        if (hz == null) {
            status = "Set a dial first."
            return
        }
        stopListenNow()
        val gen = synchronized(sdrLock) { ++sdrGen }
        state = EarState.Listening
        status = "Checking which receivers answer."
        sourceLabel = "SDR"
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

    @Volatile private var userStopped = false
    private val reconnectPolicy = ReconnectPolicy()
    private var reconnectAttempt = 0
    private var pendingReconnect: Runnable? = null

    private fun connectSdr(listing: KiwiListing, reconnecting: Boolean = false) {
        val hz = parseFrequency(dial) ?: return
        if (!reconnecting) {
            userStopped = false
            pendingReconnect?.let { mainHandler.removeCallbacks(it) }
            pendingReconnect = null
            reconnectAttempt = 0
        }
        sourceLabel = "SDR ${listing.place}"
        status = "Connecting ${listing.name}"
        if (reconnecting) Qso2goListeningService.update(this, "SDR", dial, status)
        else Qso2goListeningService.start(this, "SDR", dial)
        sdrWrite = 0
        sdrHave = 0
        sdrHop = 0
        sdrInputRate = 0
        resetFt8Collector()
        js8Collectors.forEach { it.window.reset() }
        val gen = sdrGen
        var receivedAudio = false
        kiwi = KiwiClient(
            onPcm = { rate, samples ->
                val receivedAtMs = System.currentTimeMillis()
                synchronized(sdrLock) {
                    if (gen == sdrGen && !receivedAudio && rate > 0 && samples.isNotEmpty()) {
                        receivedAudio = true
                        mainHandler.post {
                            if (gen == sdrGen) {
                                reconnectAttempt = 0
                                if (reconnecting) Qso2goListeningService.update(this, "SDR", dial, "")
                            }
                        }
                    }
                }
                synchronized(sdrLock) { if (gen == sdrGen) onSdrPcm(rate, samples, gen, receivedAtMs) }
            },
            onText = { line -> Log.i("QSO2Go", line); mainHandler.post { if (gen == sdrGen) status = line } },
            onTerminal = { reason ->
                Log.i("QSO2Go", reason)
                mainHandler.post {
                    val hadAudio: Boolean
                    synchronized(sdrLock) {
                        if (gen != sdrGen) return@post
                        hadAudio = receivedAudio
                        sdrGen++
                        kiwi?.stop()
                        kiwi = null
                        resetFt8Collector()
                        js8Collectors.forEach { it.window.reset() }
                    }
                    val looksLikeDrop = !reason.contains("refused", ignoreCase = true) &&
                        !reason.contains("no open API slot", ignoreCase = true)
                    if (!userStopped) {
                        Qso2goListeningService.alertDrop(this, reason, settings.dropAlertSound, settings.dropAlertVibrate)
                    }
                    val attempt = if (hadAudio) 1 else reconnectAttempt + 1
                    val delay = reconnectPolicy.delayFor(attempt)
                    if (userStopped || !settings.autoReconnect || (!hadAudio && !looksLikeDrop) || delay == null) {
                        Qso2goListeningService.stop(this)
                        state = EarState.Idle
                        status = reason
                        return@post
                    }

                    reconnectAttempt = attempt
                    state = EarState.Listening
                    val text = getString(R.string.receiver_reconnecting, (delay + 999) / 1_000, attempt, reconnectPolicy.maxAttempts)
                    status = getString(R.string.receiver_drop_reconnecting, reason, text)
                    Qso2goListeningService.update(this, "SDR", dial, text)
                    val retryGen = sdrGen
                    val retry = Runnable {
                        if (userStopped || retryGen != sdrGen || reconnectAttempt != attempt) return@Runnable
                        pendingReconnect = null
                        val next = listings.firstOrNull { it.host == selectedHost }
                            ?: nearestOpen(listings, userLat, userLon)
                        if (!settings.autoReconnect || next == null || parseFrequency(dial) == null) {
                            Qso2goListeningService.stop(this)
                            state = EarState.Idle
                            status = reason
                            return@Runnable
                        }
                        selectedHost = next.host
                        connectSdr(next, reconnecting = true)
                    }
                    pendingReconnect = retry
                    mainHandler.postDelayed(retry, delay)
                }
            },
        ).also { it.start(listing, dialKhz(hz)) }
    }

    private fun onSdrPcm(rate: Int, pcm: ShortArray, connectionGen: Int, receivedAtMs: Long) {
        if (rate <= 0) return
        if (rate != sdrInputRate) {
            sdrInputRate = rate
            decodeResampler = StreamingPcmResampler(rate, 12_000)
            waterfallResampler = StreamingPcmResampler(rate, SAMPLE_RATE)
            resetFt8Collector()
            js8Collectors.forEach { it.window.reset() }
        }
        pushSdrWaterfall(shortsToFloat(waterfallResampler.push(pcm)))
        val twelve = decodeResampler.push(pcm)
        if (!supportsWidebandReceive(mode)) { resetFt8Collector(); return }
        if (mode == "JS8") {
            for (collector in js8Collectors) feedJs8(collector, twelve, connectionGen, receivedAtMs)
            return
        }
        if (receivedAtMs < collectAfterMs) return
        val captures = ft8Collector.push(twelve, receivedAtMs) { boundary ->
            ft8Contexts[boundary] = Ft8SlotContext(
                tuneGeneration, ReceiveContext(band, mode, dial, utcAt(receivedAtMs)), utcDateAt(receivedAtMs),
            )
        }
        for (capture in captures) {
            val context = ft8Contexts.remove(capture.utcStartMs) ?: continue
            decodeSlot(capture.pcm, connectionGen, context)
        }
    }

    private fun resetFt8Collector() {
        ft8Collector.reset()
        ft8Contexts.clear()
    }

    private fun feedJs8(slot: Js8Collector, twelve: ShortArray, connectionGen: Int, receivedAtMs: Long) {
        if (receivedAtMs < collectAfterMs) {
            slot.window.reset()
            return
        }
        for (captured in slot.window.push(twelve)) {
            val capturedAtMs = receivedAtMs - js8PeriodMs(slot.speed)
            decodeJs8Slot(slot, captured.pcm, connectionGen,
                tuneGeneration, band, dial, utcAt(capturedAtMs), utcDateAt(capturedAtMs))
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

    private fun decodeSlot(pcm: ShortArray, connectionGen: Int, slot: Ft8SlotContext) {
        val context = slot.receive
        val tuning = slot.tuning
        if (context.mode != "FT8" || tuning != tuneGeneration) return
        val gen = connectionGen
        if (decodeBusy) {
            mainHandler.post { if (gen == sdrGen && tuning == tuneGeneration) status = "Bridge busy. Slot skipped." }
            return
        }
        decodeBusy = true
        Thread {
            try {
                val file = java.io.File(cacheDir, "sdr-slot.wav")
                writePcmWav(file.absolutePath, pcm, 12_000)
                val text = decodeReceivedWav(file.absolutePath, context)
                val details = Ft8Bridge.lastDetails()
                val dtCount = Ft8Bridge.lastDtCount()
                val medianDt = Ft8Bridge.lastMedianDt()
                val logDt = String.format(java.util.Locale.ROOT, "%+.2f", medianDt)
                val statusDt = if (dtCount > 0) {
                    String.format(java.util.Locale.ROOT, " · DT %+.1f s", medianDt)
                } else ""
                Log.i("QSO2Go", "FT8 slot ${context.utc} median DT $logDt s over $dtCount decodes")
                Log.i("QSO2Go", "${context.mode} bridge: $text")
                mainHandler.post {
                    if (gen != sdrGen || tuning != tuneGeneration) return@post
                    status = "FT8 bridge, not WSJT-X. $text$statusDt"
                    val incoming = attachFt8Details(context.parse(text), text, details).map { it.copy(utcDate = slot.date) }
                    if (incoming.isNotEmpty()) {
                        heard = mergeHeardDecodes(heard, incoming, limit = settings.historyLimit)
                        saveHeardHistory(heard)
                    }
                }
            } catch (error: Exception) {
                mainHandler.post { if (gen == sdrGen && tuning == tuneGeneration) status = "FT8 bridge failed: ${error.message}" }
            } finally { decodeBusy = false }
        }.start()
    }

    private fun decodeJs8Slot(slot: Js8Collector, pcm: ShortArray, connectionGen: Int,
                              capturedTuning: Int, capturedBand: String, capturedDial: String,
                              capturedUtc: String, capturedDate: String) {
        if (capturedTuning != tuneGeneration) return
        val job = Js8Job(pcm, connectionGen, capturedTuning, capturedBand, capturedDial, capturedUtc, capturedDate)
        val start = slot.queue.offer(job) ?: return
        runJs8Job(slot, start)
    }

    private fun runJs8Job(slot: Js8Collector, job: Js8Job) {
        if (job.tuning != tuneGeneration) {
            val next = slot.queue.finished()
            if (next != null) runJs8Job(slot, next)
            return
        }
        Thread {
            try {
                val file = java.io.File(cacheDir, "sdr-js8-${slot.speed.lowercase()}.wav")
                writePcmWav(file.absolutePath, job.pcm, 12_000)
                val text = Js8Bridge.decodeWav(file.absolutePath, js8SpeedCode(slot.speed))
                Log.i("QSO2Go", "JS8Call ${slot.speed}: ${displayJs8DecodeResult(text)}")
                val incoming = text.lineSequence().mapNotNull {
                    parseHeardDecode(it, job.utc, job.band, "JS8", job.dial)
                        ?.copy(js8Speed = slot.speed, utcDate = job.date)
                }.toList()
                val summary = when (incoming.size) {
                    0 -> "no decode"
                    1 -> displayHeardText(incoming[0].text, "JS8")
                    else -> "${incoming.size} frames"
                }
                mainHandler.post {
                    if (job.connectionGen != sdrGen || job.tuning != tuneGeneration) return@post
                    if (incoming.isNotEmpty()) {
                        heard = mergeHeardDecodes(heard, incoming, limit = settings.historyLimit)
                        saveHeardHistory(heard)
                        val shown = decodesForContext(heard, job.band, "JS8", job.dial).size
                        status = "JS8 ${slot.speed}: $summary · $shown on this dial"
                    } else if (!status.contains(" on this dial")) {
                        status = "JS8 ${slot.speed}: $summary"
                    }
                }
            } catch (error: Exception) {
                mainHandler.post {
                    if (job.connectionGen == sdrGen && job.tuning == tuneGeneration) {
                        status = "JS8 ${slot.speed} failed: ${error.message}"
                    }
                }
            } finally {
                val next = slot.queue.finished()
                if (next != null) runJs8Job(slot, next)
            }
        }.start()
    }

    private fun askMic() {
        if (state == EarState.Playing) stopAll()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) startListen() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun updateSettings(updated: AppSettings) {
        if (settings.grid != updated.grid) grid = updated.grid
        settings = updated
        SettingsStore.save(this, updated)
    }

    private fun updateGrid(value: String) {
        grid = value
        if ((value.isEmpty() || isValidGrid(value)) && value != settings.grid) {
            updateSettings(settings.copy(grid = value))
        }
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
                updateGrid(computed)
                userLat = location.latitude
                userLon = location.longitude
                gridNote = "GPS ${location.latitude.format()} ${location.longitude.format()} → $computed"
            }
        }
        try {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, mainLooper)
            manager.getLastKnownLocation(provider)?.let { last ->
                val computed = maidenhead(last.latitude, last.longitude)
                updateGrid(computed)
                userLat = last.latitude
                userLon = last.longitude
                gridNote = "Last fix ${last.latitude.format()} ${last.longitude.format()} → $computed. Waiting for a fresh one."
            }
        } catch (security: SecurityException) {
            gridNote = LOCATION_PERMISSION_DENIED
        }
    }

    private fun startListen() {
        askNotificationPermission()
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
        Qso2goListeningService.start(this, "Mic", dial)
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
            Qso2goListeningService.stop(this)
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
            .putString(HEARD_KEY, encodeHeardHistory(entries, settings.historyLimit))
            .apply()
    }

    private fun logSelectedDecode(dateUtc: String, timeUtc: String, confirmedGrid: String) {
        val selected = selectedHeard ?: return
        val capturedBand = selected.band ?: return
        val capturedDial = selected.dialMhz ?: return
        val capturedMode = selected.mode ?: return
        val qso = qsoFromHeard(selected, capturedBand, capturedDial, dateUtc, capturedMode,
            timeUtc = timeUtc, gridConfirmed = confirmedGrid) ?: return
        val prefs = getSharedPreferences(ADIF_PREFS, MODE_PRIVATE)
        val current = prefs.getString(ADIF_KEY, "").orEmpty()
        prefs.edit().putString(ADIF_KEY, current + qso.toAdif()).apply()
        savedAdif = prefs.getString(ADIF_KEY, "").orEmpty()
        selectedHeard = null
        status = "Logged confirmed ${qso.callsign} to local ADIF."
    }

    private fun saveAdif(stored: String) {
        getSharedPreferences(ADIF_PREFS, MODE_PRIVATE).edit().putString(ADIF_KEY, stored).apply()
        savedAdif = stored
    }

    private fun adifForExport(records: List<String>): String {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        val timestamp = java.time.LocalDateTime.now(java.time.ZoneOffset.UTC)
            .format(java.time.format.DateTimeFormatter.ofPattern("uuuuMMdd HHmmss", java.util.Locale.ROOT))
        return adifExportFile(records, version, timestamp)
    }

    private fun shareAdif() {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, getString(R.string.log_share_subject))
            putExtra(android.content.Intent.EXTRA_TEXT, adifForExport(splitAdifRecords(savedAdif)))
        }
        startActivity(android.content.Intent.createChooser(send, null))
    }

    private fun exportAdif(uri: android.net.Uri) {
        val records = splitAdifRecords(savedAdif)
        status = try {
            val output = contentResolver.openOutputStream(uri)
                ?: throw java.io.IOException()
            output.bufferedWriter(Charsets.UTF_8).use { it.write(adifForExport(records)) }
            resources.getQuantityString(R.plurals.log_exported, records.size, records.size)
        } catch (error: Exception) {
            error.localizedMessage?.takeIf { it.isNotBlank() }?.let {
                getString(R.string.log_export_error, it)
            } ?: getString(R.string.log_export_failed)
        }
        android.widget.Toast.makeText(this, status, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun stopAll() {
        userStopped = true
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        pendingReconnect = null
        Qso2goListeningService.stop(this)
        synchronized(sdrLock) {
            sdrGen++
            kiwi?.stop()
            kiwi = null
            resetFt8Collector()
            js8Collectors.forEach { it.window.reset() }
        }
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

private class Js8Collector(val speed: String) {
    val window = SlotPcmWindow(js8PeriodMs(speed))
    val queue = Js8WorkQueue<Js8Job>()
}

private data class Js8Job(
    val pcm: ShortArray,
    val connectionGen: Int,
    val tuning: Int,
    val band: String,
    val dial: String,
    val utc: String,
    val date: String,
)

private fun Double.format(): String = "%.4f".format(this)
private fun utcAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))
internal fun utcDateAt(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")
    .withZone(java.time.ZoneOffset.UTC)
    .format(java.time.Instant.ofEpochMilli(epochMs))

private fun waterfallColor(v: Float): Color {
    val x = v.coerceIn(0f, 1f)
    return when {
        x < 0.33f -> Color(0f, 0f, x / 0.33f)
        x < 0.66f -> Color(0f, (x - 0.33f) / 0.33f, 1f)
        else -> Color((x - 0.66f) / 0.34f, 1f, 1f - (x - 0.66f) / 0.34f)
    }
}
