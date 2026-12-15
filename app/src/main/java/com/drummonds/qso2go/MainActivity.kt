// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import com.drummonds.qso2go.map.LatLon
import com.drummonds.qso2go.map.gridCenter
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private const val SAMPLE_RATE = 48_000
private const val HEARD_PREFS = "heard_history"
private const val HEARD_KEY = "entries"
private const val ADIF_PREFS = "adif_log"
private const val ADIF_KEY = "records"
internal val MinTouch = 48.dp
private var askedNotificationPermission = false

enum class EarState { Idle, Listening, Playing }

class MainActivity : ComponentActivity() {
    companion object {
        // Survives activity recreation, but never restored from disk.
        internal var sessionHeard by mutableStateOf(emptyList<HeardDecode>())
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var listenThread: Thread? = null
    @Volatile private var stopListen = false

    // The activity context is attached only after construction.
    private val connectivity: ConnectivityMonitor by lazy { AndroidConnectivity(this) }
    private var online by mutableStateOf(false)
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var setupDismissed by mutableStateOf(false)
    private var callsignDraft by mutableStateOf("")
    private var gridDraft by mutableStateOf("")
    private var activeReceiverHost by mutableStateOf("")
    private var settings by mutableStateOf(AppSettings())
    private var showSettings by mutableStateOf(false)
    private var state by mutableStateOf(EarState.Idle)
    private var status by mutableStateOf("")
    private var lastJs8CountStatus: String? = null
    private var js8StatsSummary by mutableStateOf(Js8Stats.summary())

    private var sourceLabel by mutableStateOf("")
    private var peak by mutableFloatStateOf(0f)
    private val waterfall = WaterfallImage()
    private var waterfallTick by mutableStateOf(0)
    private var sdrPhase by mutableStateOf(SdrPhase.Idle)
    @Volatile private var streamStartMs = 0L
    @Volatile private var lastSampleMs = 0L
    @Volatile private var lastNonFlatMs = 0L
    @Volatile private var lastDecodeMs = 0L
    private var healthNowMs by mutableStateOf(System.currentTimeMillis())
    private var showTunePicker by mutableStateOf(false)
    private var activeTab by mutableStateOf("Main")
    private var inputSource by mutableStateOf(SourcePolicy.MIC)
    private var showSourcePicker by mutableStateOf(false)
    private var tuneSection by mutableStateOf("Band")
    private var confirmLog by mutableStateOf(false)
    private var historyQuery by mutableStateOf("")
    private var receiveQuery by mutableStateOf("")
    private var logQuery by mutableStateOf("")
    private var savedAdif by mutableStateOf("")
    private val historyScroll = LazyListState()
    private val receiveScroll = LazyListState()
    private val logScroll = LazyListState()
    @Volatile private var tuneGeneration = 0
    private var heard by mutableStateOf(emptyList<HeardDecode>())
    private var selectedHeard by mutableStateOf<HeardDecode?>(null)
    private var userLat: Double? = null
    private var userLon: Double? = null
    private var listings by mutableStateOf(emptyList<KiwiListing>())
    private var showReceivers by mutableStateOf(false)
    private var receiversLoading by mutableStateOf(false)
    private var receiverNote by mutableStateOf("")
    private var selectedHost by mutableStateOf("")
    private var kiwi: KiwiClient? = null
    private var usbError by mutableStateOf<String?>(null)
    private var usbSdr: UsbSdrController.Opened? = null
    private val usbWorker = Executors.newSingleThreadExecutor()
    private val usbController by lazy { UsbSdrController(this) }
    private val usbProfiles get() = usbController.profiles
    private var endedUsb: Pair<String, String>? = null
    private var usbStart by mutableStateOf(UsbStartState.Missing)
    private val usbDevices = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION")
            val removed = if (intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED)
                intent.getParcelableExtra<android.hardware.usb.UsbDevice>(UsbManager.EXTRA_DEVICE)?.deviceName else null
            if (removed != null) {
                val model = usbSdr?.takeIf { it.path == removed }?.info?.model
                    ?: endedUsb?.takeIf { it.first == removed }?.second
                if (model != null) {
                    endedUsb = null
                    failUsbSdr(getString(R.string.usb_unplugged, model))
                }
            }
            usbStart = usbController.startState(removed)
        }
    }
    private val isSdrInput get() = inputSource == SourcePolicy.ONLINE_SDR || inputSource == SourcePolicy.USB_SDR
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
    private val js8Collectors = allJs8Speeds.map { Js8Collector(it) }
    private val ft8Collector = Ft8SlotCollector()
    private val ft4Collector = Ft8SlotCollector(periodMs = 7_500, windowSamples = 114_000)
    private data class FtSlotContext(val tuning: Int, val receive: ReceiveContext, val date: String)
    private val ftContexts = mutableMapOf<Long, FtSlotContext>()
    private var decodeBusy by mutableStateOf(false)
    private var mode by mutableStateOf("FT8")
    private val listen by lazy { ListenController(this) }
    private val usbListen by lazy { UsbListenBridge(listen) }
    private val sstv = SstvController(this)
    @Volatile private var textReceiver: TextModeReceiver? = null
    @Volatile private var skimReceiver: SkimmerReceiver? = null
    private var skimSnapshot by mutableStateOf(SkimSnapshot())
    private val cwSkimActive get() = mode == "CW" && settings.cwAuto
    private var replyTargetListener: ReplyTargetListener? = null
    /** Selected audio offset for a future "reply on this frequency" transmit path. */
    val targetOffsetHz get() = textCarrierHz
    private val cwTarget get() = ChannelTarget(SkimMode.CW, cwCarrierHz)
    private var textReceiveToken: Any? = null
    private var textSnapshot by mutableStateOf<TextReceiveSnapshot?>(null)
    private var cwViewport by mutableStateOf<WaterfallViewport?>(null)
    private val cwLimits get() = cwZoomLimits(parseFrequency(dial) ?: 0L, iq = currentIqSpan())

    private fun currentIqSpan(): IqSpan? {
        val opened = usbSdr ?: return null
        val dialHz = parseFrequency(dial) ?: return null
        if (!CW_IQ_SPAN_ENABLED || inputSource != SourcePolicy.USB_SDR) return null
        val settings = opened.settings
        return usbIqSpan(dialHz, if (settings.ifBandwidth < 600000) 50_000L else USB_SDR_IF_OFFSET_HZ,
            settings.ifBandwidth, settings.sampleRate, opened.info.kind == "sdrplay")
    }
    private var cwCarrierHz by mutableStateOf(700.0)
    private var pskCarrierHz by mutableStateOf(1000.0)
    private var pskSubmode by mutableStateOf(TextDecoderMode.BPSK31)
    private var textAfc by mutableStateOf(true)
    private var textSquelch by mutableStateOf(true)
    private val textCarrierHz get() = if (mode == "CW") cwCarrierHz else pskCarrierHz
    private val textDecoderMode get() = if (mode == "CW") TextDecoderMode.CW else pskSubmode
    private var band by mutableStateOf("20m")
    private var dial by mutableStateOf("14.074")
    private var dialBanner by mutableStateOf(tuneFor("FT8", "20m")!!.banner)
    private var grid by mutableStateOf("")
    private var gridNote by mutableStateOf("")

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (inputSource != SourcePolicy.MIC) return@registerForActivityResult
        if (!granted) status = getString(R.string.status_mic_permission_denied)
        else if (setupProblem() == null) startListen()
    }

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestOneFix() else gridNote = getString(R.string.main_grid_permission_denied)
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) exportAdif(uri)
    }

    private val ft4WavLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && state == EarState.Idle && !decodeBusy) decodeFt4File(uri)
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
        installSplashScreen()
        super.onCreate(savedInstanceState)
        status = getString(R.string.status_idle)
        sourceLabel = getString(R.string.source_mic_not_opened)
        receiverNote = getString(R.string.receiver_initial)
        gridNote = getString(R.string.main_grid_hint)
        ReceiveSession.register(receiveController)
        settings = SettingsStore.load(this)
        online = connectivity.isOnline()
        inputSource = if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) SourcePolicy.USB_SDR
            else SourcePolicy.defaultSource(settings.defaultInput, online)
        callsignDraft = settings.callsign
        gridDraft = settings.grid
        if (inputSource == SourcePolicy.USB_SDR) sourceLabel = getString(R.string.settings_input_usb_sdr)
        listen.source = listenSource(inputSource)
        listen.onUsbDemod = usbListen::apply
        listen.onKiwiTune = { kiwi?.setTune(it) }
        band = settings.defaultBand
        mode = settings.defaultMode
        grid = settings.grid
        applyPrimaryDial()
        heard = loadHeardHistory()
        savedAdif = getSharedPreferences(ADIF_PREFS, MODE_PRIVATE).getString(ADIF_KEY, "").orEmpty()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { Screen() }
        if (intent.getBooleanExtra("decode_fixture", false)) decodeFixture()
        if (intent.getBooleanExtra("decode_js8_fixture", false)) decodeJs8Fixture()
        if (settings.gridFromLocation) askGrid()
        intent.getStringExtra("sdr_dial")?.let {
            dial = it
            parseFrequency(it)?.let { hz -> bandNear(hz)?.let { found -> band = found } }
        }
        if (intent.action != UsbManager.ACTION_USB_DEVICE_ATTACHED && intent.getBooleanExtra("sdr", false) && online) {
            inputSource = SourcePolicy.ONLINE_SDR
            listen.source = listenSource(inputSource)
            startReceive()
        }
        refreshReceivers()
    }

    override fun onStart() {
        super.onStart()
        val usbFilter = IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(this, usbDevices, usbFilter, ContextCompat.RECEIVER_EXPORTED)
        val manager = getSystemService(ConnectivityManager::class.java)
        networkCallback = manager?.registerOnlineCallback { available ->
            mainHandler.post {
                if (networkCallback != null) updateConnectivity(available)
            }
        }
        updateConnectivity(connectivity.isOnline())
    }

    private fun updateConnectivity(available: Boolean) {
        if (available == online) return
        online = available
        if (online && listings.isEmpty() && !receiversLoading) refreshReceivers()
    }

    override fun onResume() {
        super.onResume()
        usbStart = usbController.startState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            setIntent(intent)
            usbStart = usbController.startState()
            if (state == EarState.Idle && inputSource != SourcePolicy.USB_SDR) {
                selectSource(SourcePolicy.USB_SDR)
            }
        }
    }

    override fun onStop() {
        unregisterReceiver(usbDevices)
        networkCallback?.let { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it) }
        networkCallback = null
        // Receive is user-started and held by Qso2goListeningService; closing the UI is not Stop.
        super.onStop()
    }

    override fun onDestroy() {
        ReceiveSession.unregister(receiveController)
        if (state != EarState.Idle && (!isChangingConfigurations || inputSource == SourcePolicy.USB_SDR)) stopAll()
        usbWorker.shutdown()
        listen.release()
        super.onDestroy()
    }

    private val receiveController = object : ReceiveController {
        override fun stopFromService() = runOnUiThread { stopAll() }
        override fun isReceiving(): Boolean = state == EarState.Listening
    }

    private fun clearWaterfall() {
        waterfall.clear()
        waterfallTick++
        peak = 0f
    }

    private fun resetSourceTimestamps() {
        streamStartMs = 0L
        lastSampleMs = 0L
        lastNonFlatMs = 0L
        lastDecodeMs = 0L
    }

    private fun noteSamples(maxLevel: Float, nowMs: Long) {
        lastSampleMs = nowMs
        if (maxLevel > SourceHealth.FLAT_PEAK) lastNonFlatMs = nowMs
    }

    private fun currentHealth(): HealthState = SourceHealth.evaluate(
        SourceHealthInput(
            sourceChosen = inputSource == SourcePolicy.MIC || isSdrInput,
            isSdr = isSdrInput,
            isUsb = inputSource == SourcePolicy.USB_SDR,
            running = state == EarState.Listening,
            phase = sdrPhase,
            online = online,
            nowMs = healthNowMs,
            streamStartMs = streamStartMs,
            lastSampleMs = lastSampleMs,
            lastNonFlatMs = lastNonFlatMs,
            lastDecodeMs = lastDecodeMs,
            cycleMs = SourceHealth.cycleMs(mode, settings.js8Speeds.map { js8PeriodMs(it) }),
        ),
    )

    @Composable
    internal fun Screen() {
        LaunchedEffect(Unit) {
            while (true) {
                healthNowMs = System.currentTimeMillis()
                delay(1_000)
            }
        }
        var ageNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(5_000)
                ageNowMs = System.currentTimeMillis()
            }
        }
        val showSetup = (!settings.firstRunDone || settings.callsign.isBlank()) && !setupDismissed
        val receiverHost = activeReceiverHost.ifEmpty { selectedHost }
        val receiveGrid = remember(inputSource, settings.grid, listings, receiverHost) {
            ReceiveGridPolicy.resolve(inputSource, settings.grid, listings.firstOrNull { it.host == receiverHost })
        }
        val health = currentHealth()
        val landscape = rememberLayoutMode() == LayoutMode.Wide
        BackHandler(enabled = state != EarState.Idle && !showSettings) { moveTaskToBack(true) }
        val keepScreenOn = shouldKeepScreenOn(state != EarState.Idle, settings.keepScreenOnWhileReceiving)
        LaunchedEffect(keepScreenOn) {
            if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        Qso2goTheme(settings.nightMode) {
            CompositionLocalProvider(
                LocalUseLocalTime provides settings.useLocalTime,
                LocalNowMs provides ageNowMs,
            ) {
                Scaffold(
                    modifier = if (showSettings || showSetup) Modifier.clearAndSetSemantics {} else Modifier,
                    topBar = {
                        AppHeader(
                            settings, activeTab, band, mode, dial, state, sourceLabel, landscape,
                            onTab = { activeTab = it },
                            onNightToggle = { updateSettings(settings.copy(nightMode = !settings.nightMode)) },
                            onSettings = { showSettings = true },
                            onToggleTime = { updateSettings(settings.copy(useLocalTime = !settings.useLocalTime)) },
                            onStop = { stopAll() },
                            health = health,
                            onStatusClick = { activeTab = "Receive" },
                        )
                    },
                ) { padding ->
                    val listBounds = if (landscape && (activeTab == "History" || activeTab == "Log")) {
                        Modifier.wrapContentWidth().widthIn(max = 800.dp)
                    } else Modifier
                    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                        .padding(horizontal = if (landscape && activeTab == "Map") 0.dp else 16.dp).then(listBounds)) {
                        val tabState = rememberSaveableStateHolder()
                        tabState.SaveableStateProvider(activeTab) {
                            when (activeTab) {
                                "Main" -> MainTab()
                                "Receive" -> ReceiveTab(health, receiveGrid)
                                "History" -> HistoryScreen(historyForContext(heard, band, mode), band, mode,
                                    historyQuery, { historyQuery = it }, settings, ::updateSettings, settings.callsign,
                                    remember(savedAdif) { parseWorkedCalls(savedAdif) }, selectedHeard,
                                    { selectedHeard = it }, historyScroll, onOpenSettings = { showSettings = true }) { DecodeLogBar() }
                                "Log" -> LogTab()
                                "Map" -> com.drummonds.qso2go.map.GridMapScreen(heard = heard, adif = savedAdif, myGrid = receiveGrid?.grid, myCall = settings.callsign)
                            }
                        }
                    }
                }
                if (showTunePicker) TuneSheet()
                if (showReceivers) {
                    val origin = receiverOrigin()
                    ReceiverPicker(
                        listings, receiversLoading, receiverNote, selectedHost, origin?.lat, origin?.lon,
                        onChoose = { chooseReceiver(it); showReceivers = false },
                        onAutomatic = {
                            selectedHost = ""
                            showReceivers = false
                            if (state == EarState.Listening && inputSource == SourcePolicy.ONLINE_SDR) {
                                nearestOpen(listings, origin?.lat, origin?.lon)?.let { chooseReceiver(it, automatic = true) }
                            }
                        },
                        onRefresh = ::refreshReceivers,
                        onDismiss = { showReceivers = false },
                    )
                }
                if (showSourcePicker) SourcePicker()
                if (confirmLog) ConfirmLogWindow()
                if (showSettings) SettingsScreen(
                    settings, ::updateSettings, ::askGrid, gpsNote = gridNote, online = online,
                    usbProfile = usbProfiles.profile, usbName = usbProfiles.selected?.label,
                    onUsbChange = ::updateUsbSettings,
                    diagnostics = DiagnosticsActions(
                        ft4Visible = mode == "FT4",
                        enabled = state == EarState.Idle && !decodeBusy,
                        onSpeaker = ::playTone,
                        onFt8Fixture = ::decodeFixture,
                        onJs8Fixture = ::decodeJs8Fixture,
                        onFt4Wav = { ft4WavLauncher.launch(arrayOf("audio/*", "application/octet-stream")) },
                    ),
                    onClose = { showSettings = false },
                ) else if (showSetup) SetupScreen(
                    callsign = callsignDraft, onCallsignChange = { callsignDraft = it },
                    grid = gridDraft, onGridChange = { gridDraft = it },
                    gpsNote = gridNote, onUpdateGps = ::askGrid,
                    onDone = {
                        if (SetupValidation.canFinish(callsignDraft, gridDraft)) {
                            updateSettings(settings.copy(callsign = callsignDraft, grid = gridDraft, firstRunDone = true))
                        }
                    },
                    onSkip = {
                        setupDismissed = true
                        updateSettings(settings.copy(firstRunDone = true))
                    },
                )
            }
        }
    }

    private fun setupProblem(source: String = inputSource) = ReceiveSetup.problem(
        ReceiveSetupInput(source, online, dial, band, mode, selectedHost, listings, usbStart),
    )

    private fun startReceive() {
        if (state != EarState.Idle || setupProblem() != null) return
        activeTab = "Receive"
        when (inputSource) {
            SourcePolicy.MIC -> askMic()
            SourcePolicy.ONLINE_SDR -> startSdr()
            SourcePolicy.USB_SDR -> startUsbSdr()
        }
    }

    private val family get() = ModeFamilies.familyOf(mode) ?: ModeFamilies.all.first()

    @Composable
    private fun MainTab() {
        val receiverLabel = when {
            inputSource == SourcePolicy.USB_SDR -> usbProfiles.selected?.label ?: stringResource(R.string.setup_tab_empty)
            inputSource != SourcePolicy.ONLINE_SDR -> stringResource(R.string.setup_tab_empty)
            selectedHost.isNotEmpty() -> listings.firstOrNull { it.host == selectedHost }?.name ?: selectedHost
            activeReceiverHost.isNotEmpty() -> stringResource(
                R.string.receiver_automatic_active,
                listings.firstOrNull { it.host == activeReceiverHost }?.name ?: activeReceiverHost,
            )
            else -> stringResource(R.string.rp_automatic)
        }
        val openMode = { tuneSection = "Mode"; showTunePicker = true }
        StationSetupTab(
            StationSetupModel(
                sourceKey = inputSource, onlineAvailable = online, receiverLabel = receiverLabel,
                band = band, family = family, mode = mode, js8Choice = ModeFamilies.js8ChoiceFor(settings.js8Speeds),
                dial = dial, dialBanner = dialBanner, problem = setupProblem(),
                needsUsbPermission = inputSource == SourcePolicy.USB_SDR && usbStart == UsbStartState.NeedsPermission,
                listening = state != EarState.Idle, status = status,
            ),
            StationSetupActions(
                onSource = { showSourcePicker = true },
                onReceiver = { showReceivers = true },
                onBand = { tuneSection = "Band"; showTunePicker = true },
                onFamily = openMode, onMode = openMode,
                onDialApply = {
                    dial = it
                    dialBanner = matchFrequency(it).banner
                    val found = parseFrequency(it)?.let { hz -> bandNear(hz) }
                    if (found != null && found != band) {
                        band = found
                        saveTuning()
                    }
                    retuneIfListening()
                },
                onDials = { tuneSection = "Dial"; showTunePicker = true },
                onStart = ::startReceive,
            ),
            Modifier.fillMaxSize(),
        )
    }

    private fun selectSource(source: String) {
        if (state != EarState.Idle) stopAll()
        inputSource = source
        listen.source = listenSource(inputSource)
        endedUsb = null
        usbError = null
        sourceLabel = getString(when (source) {
            SourcePolicy.USB_SDR -> R.string.settings_input_usb_sdr
            SourcePolicy.ONLINE_SDR -> R.string.source_sdr
            else -> R.string.source_mic_not_opened
        })
        status = getString(R.string.status_idle)
        sdrPhase = SdrPhase.Idle
        clearWaterfall()
    }

    @Composable
    private fun SourcePicker() {
        AlertDialog(modifier = pickerBounds().testTag("source-picker"), onDismissRequest = { showSourcePicker = false }, title = { Text(stringResource(R.string.source_title)) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SourcePolicy.all.forEach { source ->
                    if (source == SourcePolicy.USB_SDR && usbProfiles.devices.isNotEmpty()) {
                        Text(inputSourceLabel(source))
                        usbProfiles.devices.forEach { item ->
                            val chosen = inputSource == source && usbProfiles.selected?.path == item.path
                            Button(onClick = {
                                if (!chosen) {
                                    selectSource(source)
                                    usbProfiles.select(item)
                                    usbStart = usbController.startState()
                                    sourceLabel = item.model
                                }
                                showSourcePicker = false
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), colors = chipColors(chosen)) {
                                Text(if (item.permitted) item.label else item.label + " · " + stringResource(R.string.usb_permission))
                            }
                        }
                        return@forEach
                    }
                    Button(onClick = {
                        if (inputSource != source) selectSource(source)
                        showSourcePicker = false
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch), enabled = SourcePolicy.isSelectable(source, online), colors = chipColors(inputSource == source)) { Text(inputSourceLabel(source)) }
                    if (source == SourcePolicy.ONLINE_SDR && !online) {
                        Text(stringResource(R.string.source_offline_hint), fontSize = 12.sp)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showSourcePicker = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text(stringResource(R.string.settings_close)) } })
    }

    @Composable
    private fun ReceiveTab(health: HealthState, receiveGrid: ReceiveGrid?) {
        val switchToMic: () -> Unit = {
            stopAll()
            inputSource = SourcePolicy.MIC
            listen.source = listenSource(inputSource)
            sdrPhase = SdrPhase.Idle
            clearWaterfall()
            askMic()
        }
        val banner: @Composable () -> Unit = {
            SourceHealthBanner(
                health, mode, onPickSource = { showSourcePicker = true },
                usbError = usbError, onRetryUsb = ::startUsbSdr,
                onSwitchToMic = if (SourcePolicy.shouldOfferMicSwitch(inputSource, state == EarState.Listening, online)) {
                    switchToMic
                } else null,
            )
        }
        val landscape = rememberLayoutMode() == LayoutMode.Wide
        val textMode = supportsTextReceive(mode)
        val imageMode = supportsSstvReceive(mode)
        val entries = remember(sessionHeard, band, mode, dial) {
            decodesForContext(sessionHeard, band, mode, dial)
        }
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
        val expanded = !settings.waterfallCompact
        var js8StatsExpanded by rememberSaveable { mutableStateOf(false) }
        val waterfallDescription = stringResource(
            if (expanded) R.string.receive_waterfall_collapse else R.string.receive_waterfall_expand,
        )
        var showListen by remember { mutableStateOf(false) }
        if (showListen) ListenSheet(listen) { showListen = false }
        val dismissed = rememberDismissedSuggestions()
        val waterfallControls: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!landscape) TextButton(
                    onClick = { updateSettings(settings.copy(waterfallCompact = expanded)) },
                    modifier = Modifier.heightIn(min = MinTouch).semantics { contentDescription = waterfallDescription },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        stringResource(if (expanded) R.string.waterfall_short_collapse else R.string.waterfall_short_expand),
                        maxLines = 1,
                    )
                }
                ListenChip(listen) { showListen = true }
                if (mode == "JS8") {
                    val compactSummary = remember(js8StatsSummary, settings.js8Speeds) {
                        Js8Stats.compactSummary(settings.js8Speeds)
                    }
                    val description = stringResource(
                        if (js8StatsExpanded) R.string.js8_summary_collapse else R.string.js8_summary_expand,
                    )
                    val arrow = if (js8StatsExpanded) " ▴" else " ▾"
                    Text(
                        compactSummary + arrow,
                        Modifier.weight(1f)
                            .clickable(role = Role.Button) { js8StatsExpanded = !js8StatsExpanded }
                            .semantics { contentDescription = description }
                            .heightIn(min = MinTouch).padding(vertical = 14.dp),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mode == "JS8" && js8StatsExpanded) {
                Text(
                    js8StatsSummary,
                    Modifier.heightIn(max = 72.dp).verticalScroll(rememberScrollState()),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                )
            }
        }
        val waterfallPanel: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.fillMaxWidth().testTag("waterfall-panel")) {
                val viewport = if (textMode && mode == "CW") {
                    val limits = cwLimits
                    val window = cwViewport?.withLimits(limits.start, limits.endInclusive)
                        ?: WaterfallViewport.full(limits.start, limits.endInclusive)
                    LaunchedEffect(limits) { cwViewport = window }
                    window
                } else null
                WaterfallView(
                    waterfall.bitmap, waterfallTick,
                    if (cwSkimActive) markers + skimSnapshot.activeMarkers(cwTarget) else markers, LocalNight.current,
                    state == EarState.Listening,
                    onSetOffset = {
                        if (it != settings.rxOffsetHz) updateSettings(settings.copy(rxOffsetHz = it))
                    },
                    viewport = viewport,
                    onViewportChange = if (viewport != null) ({ cwViewport = it }) else null,
                    textCarrier = if (textMode) TextCarrierOverlay(textCarrierHz, textSnapshot?.carrierHz ?: textCarrierHz,
                        textDecoderMode.bandwidthHz / 2, ::tuneFromWaterfall, showLabel = !cwSkimActive) else null,
                    modifier = Modifier.fillMaxSize(),
                )
                if (state != EarState.Idle && SourceHealth.isSignalLost(health)) {
                    val connecting = health == HealthState.Checking || health == HealthState.Connecting
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f))
                            .testTag("waterfall-no-signal"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!connecting || isSdrInput) {
                            Text(
                                stringResource(if (connecting) R.string.waterfall_connecting else R.string.waterfall_no_signal),
                                color = Color.White,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                if (state == EarState.Idle) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (expanded && !landscape) Text(stringResource(R.string.receive_not_receiving))
                        Button(
                            onClick = ::startReceive,
                            enabled = setupProblem() == null,
                            modifier = Modifier.heightIn(min = MinTouch),
                        ) { Text(stringResource(R.string.main_start_receive)) }
                    }
                }
            }
        }
        val receiveStatus: @Composable () -> Unit = {
            if (health != HealthState.UsbFailed || status != usbError) Text(
                status,
                Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (listen.decodersPaused) Text(stringResource(R.string.listen_paused, listen.mode.label), fontSize = 12.sp, maxLines = 1)
            if (receiveGrid != null) {
                val label = if (receiveGrid.fromReceiver) R.string.rx_grid_receiver else R.string.rx_grid_station
                Text(stringResource(label, displayGrid(receiveGrid.grid)), fontSize = 11.sp, lineHeight = 14.sp)
            }
            if (inputSource == SourcePolicy.MIC && !textMode && !supportsWidebandReceive(mode)) {
                Text(stringResource(R.string.receive_mic_waterfall_only),
                    color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
        }
        val decoderAvailability: @Composable () -> Unit = {
            if (!supportsWidebandReceive(mode) && !textMode && !imageMode) {
                Text(stringResource(R.string.receive_decoder_unavailable, mode), color = MaterialTheme.colorScheme.primary)
            }
        }
        // Move the same composition so filter and selection state survive pane changes.
        val results = remember {
            movableContentOf<List<HeardDecode>> { rows -> DecodeList(rows, false) }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(0.45f)) {
                    banner()
                    waterfallControls()
                    receiveStatus()
                    waterfallPanel(Modifier.weight(1f).heightIn(min = 120.dp))
                    BandStrip(band, dial)
                    ModeSuggestionChip(dial, mode, dismissed, ::pickMode)
                }
                Column(Modifier.weight(0.55f).fillMaxSize()) {
                    val replacement = LocalReceiveRightPaneOverride.current
                    if (replacement != null) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { replacement() }
                    } else {
                        if (textMode) TextReceivePanel(LocalConfiguration.current.screenHeightDp * 0.4f)
                        decoderAvailability()
                        Box(Modifier.weight(1f)) { if (imageMode) sstv.Pane() else results(entries) }
                    }
                    if (settings.txPreviewVisible) ReceiveTxBarSlot()
                }
            }
            return
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            banner()
            waterfallControls()
            receiveStatus()
            waterfallPanel(Modifier.height(waterfallHeightDp(expanded, landscape).dp))
            BandStrip(band, dial)
            ModeSuggestionChip(dial, mode, dismissed, ::pickMode)
            if (textMode) TextReceivePanel(LocalConfiguration.current.screenHeightDp * 0.4f)
            decoderAvailability()
            // Keep the outer column's 4 dp spacing away from the collapsed slot.
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) { if (imageMode) sstv.Pane() else results(entries) }
                if (settings.txPreviewVisible) ReceiveTxBarSlot()
            }
        }
    }

    @Composable
    private fun TextReceivePanel(maxHeightDp: Float) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxHeightDp.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (mode == "CW") CwAutoManualToggle(settings.cwAuto) { updateSettings(settings.copy(cwAuto = it)) }
            if (cwSkimActive) {
                CwSkimmerPanel(skimSnapshot, cwTarget, { selectCw(it.selectForManual()) }, maxHeightDp)
            } else {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) { TextReceiveControls() }
            }
        }
    }

    @Composable
    private fun TextReceiveControls() {
        val snapshot = textSnapshot
        val hz = snapshot?.carrierHz ?: textCarrierHz
        val decoderStatus = if (mode == "CW") {
            stringResource(R.string.text_status_cw, snapshot?.wpm ?: 0.0, hz, snapshot?.snrDb ?: 0.0)
        } else {
            stringResource(R.string.text_status_psk, pskSubmode.name, hz,
                stringResource(if (snapshot?.dcd == true) R.string.text_dcd else R.string.text_no_dcd))
        }
        Text(decoderStatus, fontSize = 12.sp)
        val liveHeight = with(LocalDensity.current) { 51.sp.toDp() }
        Text(snapshot?.partial.orEmpty(), Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp, vertical = 4.dp)
            .heightIn(max = liveHeight).verticalScroll(rememberScrollState(), reverseScrolling = true),
            fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 17.sp)
        if (mode == "PSK31") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.pskAutoCenter,
                    onClick = {
                        updateSettings(settings.copy(pskAutoCenter = !settings.pskAutoCenter))
                        textReceiver?.configure(textDecoderSettings())
                    },
                    label = { Text(stringResource(R.string.text_autocenter)) },
                    modifier = Modifier.heightIn(min = MinTouch),
                )
                listOf(TextDecoderMode.BPSK31, TextDecoderMode.QPSK31, TextDecoderMode.BPSK63).forEach { submode ->
                    FilterChip(modifier = Modifier.heightIn(min = MinTouch), selected = pskSubmode == submode, onClick = {
                        if (pskSubmode != submode) {
                            pskSubmode = submode
                            restartTextReceiver()
                        }
                    }, label = { Text(submode.name) })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { setTextCarrier(textCarrierHz - 10) }, modifier = Modifier.heightIn(min = MinTouch)) { Text(stringResource(R.string.text_carrier_down)) }
            TextButton(onClick = { setTextCarrier(textCarrierHz + 10) }, modifier = Modifier.heightIn(min = MinTouch)) { Text(stringResource(R.string.text_carrier_up)) }
            FilterChip(modifier = Modifier.heightIn(min = MinTouch), selected = textAfc, onClick = {
                textAfc = !textAfc
                textReceiver?.configure(textDecoderSettings())
            }, label = { Text(stringResource(if (textAfc) R.string.text_afc_on else R.string.text_afc_off)) })
            FilterChip(modifier = Modifier.heightIn(min = MinTouch), selected = textSquelch, onClick = {
                textSquelch = !textSquelch
                textReceiver?.configure(textDecoderSettings())
            }, label = { Text(stringResource(if (textSquelch) R.string.text_squelch_on else R.string.text_squelch_off)) })
        }
    }

    @Composable
    private fun DecodeList(entries: List<HeardDecode>, history: Boolean) {
        val query = if (history) historyQuery else receiveQuery
        DecodeResults(entries, mode, query, { if (history) historyQuery = it else receiveQuery = it },
            settings, settings.callsign, remember(savedAdif) { parseWorkedCalls(savedAdif) },
            selectedHeard, { selectedHeard = it }, if (history) historyScroll else receiveScroll,
            onOpenSettings = { showSettings = true }, receive = !history) { DecodeLogBar() }
    }

    @Composable
    private fun DecodeLogBar() {
        selectedHeard?.let { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(displayHeardCall(item.callsign, item.mode), Modifier.weight(1f), fontSize = 12.sp)
                Button(onClick = { confirmLog = true }, modifier = Modifier.heightIn(min = MinTouch), enabled = item.callsign != null && item.band != null && item.mode != null && item.dialMhz != null) { Text(stringResource(R.string.confirm_log_qso)) }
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
        var date by rememberSaveable { mutableStateOf("") }
        var time by rememberSaveable { mutableStateOf("") }
        var confirmedGrid by rememberSaveable { mutableStateOf("") }
        val item = selectedHeard ?: return
        var deviceUtcMillis by remember { mutableStateOf(System.currentTimeMillis()) }
        androidx.compose.runtime.DisposableEffect(Unit) {
            val handler = Handler(Looper.getMainLooper())
            val tick = object : Runnable {
                override fun run() {
                    deviceUtcMillis = System.currentTimeMillis()
                    handler.postDelayed(this, 1_000L)
                }
            }
            handler.postDelayed(tick, 1_000L)
            onDispose { handler.removeCallbacks(tick) }
        }
        val validDate = runCatching { java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }.isSuccess && date.length == 8
        val validTime = Regex("\\d{2}:\\d{2}:\\d{2}").matches(time) && runCatching { java.time.LocalTime.parse(time) }.isSuccess
        val normalizedGrid = confirmedGrid.trim().uppercase()
        val validGrid = normalizedGrid.isEmpty() || Regex("[A-R]{2}[0-9]{2}(?:[A-X]{2})?").matches(normalizedGrid)
        AlertDialog(modifier = pickerBounds().testTag("confirm-log"), onDismissRequest = { confirmLog = false }, title = { Text(stringResource(R.string.confirm_title)) }, text = {
            Column(Modifier.verticalScroll(remember { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.confirm_warning))
                Text(stringResource(R.string.confirm_contact, displayHeardCall(item.callsign, item.mode), item.band.orEmpty(), item.mode.orEmpty(), item.dialMhz.orEmpty()))
                Text(stringResource(R.string.confirm_capture_time, localClock(item.utc, item.utcDate)), fontSize = 12.sp)
                if (item.mode == "JS8") Text(displayHeardText(item.text, item.mode), fontSize = 12.sp)
                Text(stringResource(R.string.confirm_enter_utc), fontSize = 12.sp)
                Text(
                    stringResource(R.string.confirm_device_utc_now, utcDateAt(deviceUtcMillis), utcAt(deviceUtcMillis)),
                    fontSize = 12.sp,
                )
                TextButton(
                    onClick = {
                        val now = System.currentTimeMillis()
                        date = utcDateAt(now)
                        time = utcAt(now)
                    },
                    modifier = Modifier.heightIn(min = MinTouch),
                ) {
                    Text(stringResource(R.string.confirm_use_device_utc))
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text(stringResource(R.string.confirm_date)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text(stringResource(R.string.confirm_time)) }, singleLine = true)
                OutlinedTextField(value = confirmedGrid, onValueChange = { confirmedGrid = it.uppercase() }, label = { Text(stringResource(R.string.confirm_grid)) }, singleLine = true)
            }
        }, confirmButton = { Button(onClick = { logSelectedDecode(date, time, normalizedGrid); confirmLog = false }, modifier = Modifier.heightIn(min = MinTouch), enabled = validDate && validTime && validGrid) { Text(stringResource(R.string.confirm_save)) } }, dismissButton = { TextButton(onClick = { confirmLog = false }, modifier = Modifier.heightIn(min = MinTouch)) { Text(stringResource(R.string.log_cancel)) } })
    }

    @Composable
    private fun TuneSheet() {
        val dismiss = { showTunePicker = false }
        when (tuneSection) {
            "Band" -> PickerList(
                title = stringResource(R.string.tune_band), items = bands(), selected = band,
                label = { it }, onPick = { pickBand(it); dismiss() }, onDismiss = dismiss,
            )
            "Mode" -> ModeSheet(dismiss)
            else -> {
                val tunes = tunesOn(band)
                PickerList(
                    title = stringResource(R.string.tune_dials), items = tunes,
                    selected = tunes.firstOrNull { it.mode == mode && mhzText(it.dialHz) == dial },
                    label = { it.label }, onPick = { showTune(it); saveTuning(); dismiss() }, onDismiss = dismiss,
                )
            }
        }
    }

    @Composable
    private fun ModeSheet(dismiss: () -> Unit) {
        val families = ModeFamilies.available(band)
        val current = family
        val js8 = current.id == "JS8"
        val choices = when {
            js8 -> ModeFamilies.js8Choices
            ModeFamilies.showsModePicker(current, band) -> ModeFamilies.modesIn(current, band)
            else -> emptyList()
        }
        val selection = if (js8) ModeFamilies.js8ChoiceFor(settings.js8Speeds) else mode
        val count = families.size + choices.size + (if (choices.isEmpty()) 0 else 1)
        val bounds = if (rememberLayoutMode() == LayoutMode.Wide) Modifier
            else Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp)
        PickerSheet(stringResource(R.string.mode_family_heading), dismiss) {
            ScrollHintList(count, bounds) {
                items(families) { candidate ->
                    val hint = when (candidate.id) {
                        "JS8" -> stringResource(R.string.mode_speed_count, allJs8Speeds.size)
                        else -> ModeFamilies.modesIn(candidate, band).joinToString(" · ")
                    }
                    ModeRow(candidate.label, hint, candidate == current) {
                        pickMode(ModeFamilies.modeAfterFamilyChange(candidate, band))
                        if (candidate.id != "JS8" && !ModeFamilies.showsModePicker(candidate, band)) dismiss()
                    }
                }
                if (choices.isNotEmpty()) {
                    item {
                        androidx.compose.material3.HorizontalDivider()
                        Text(
                            stringResource(if (js8) R.string.mode_js8_heading else R.string.mode_heading),
                            Modifier.padding(horizontal = 20.dp, vertical = 12.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    items(choices) { candidate ->
                        val hint = if (js8 && candidate == ModeFamilies.js8Choices.first()) {
                            stringResource(R.string.mode_default)
                        } else ""
                        ModeRow(candidate, hint, candidate == selection) {
                            if (js8) updateSettings(settings.copy(js8Speeds = ModeFamilies.js8SpeedsFor(candidate)))
                            else pickMode(candidate)
                            dismiss()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ModeRow(label: String, hint: String, picked: Boolean, onPick: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .background(if (picked) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
                .semantics { selected = picked }
                .clickable(role = Role.Button, onClick = onPick)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal)
            Text(hint, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }

    private fun saveTuning() {
        updateSettings(settings.copy(defaultBand = band, defaultMode = mode))
    }

    private fun pickBand(name: String) {
        band = name
        applyPrimaryDial()
        saveTuning()
    }

    private fun pickMode(name: String) {
        mode = name
        applyPrimaryDial()
        saveTuning()
    }

    private fun applyPrimaryDial() {
        val primary = tuneFor(mode, band)
        if (primary == null) {
            tuneGeneration++
            stopAll()
            dial = ""
            dialBanner = getString(R.string.tune_no_listed_dial, band, mode)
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
        val night = LocalNight.current
        val dialHz = parseFrequency(dialText)
        val spans = if (dialHz == null) emptyList() else waterfallSpans(bandName, dialHz)
        val rows = (spans.maxOfOrNull { it.row } ?: -1) + 1
        val segments = if (spans.isEmpty()) stringResource(R.string.tune_no_segments)
        else spans.joinToString(stringResource(R.string.tune_segment_separator)) { it.label }
        val stripDescription = stringResource(R.string.tune_band_strip, bandName, segments)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height((28 * rows.coerceAtLeast(1) + 4).dp)
                .background(Color(0xFF12161A))
                .semantics { contentDescription = stripDescription },
        ) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = 12.sp.toPx()
                color = if (night) 0xFFC83A3A.toInt() else android.graphics.Color.WHITE
            }
            if (dialHz != null) {
                spans.forEach { item ->
                    val left = size.width * waterfallFraction(item.startHz, dialHz)
                    val right = size.width * waterfallFraction(item.endHz, dialHz)
                    val top = 4f + item.row * 28f
                    drawRect(
                        color = when {
                            night && item.signal -> Color(0xFF3A0A0A)
                            night -> Color(0xFF5A1A1A)
                            item.signal -> Color(0xFF1E4F86)
                            else -> Color(0xFF8A6410)
                        },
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
                status = getString(R.string.diag_ft8_fixture_result, text)
            }
        }.start()
    }

    private fun decodeFt4File(uri: android.net.Uri) {
        val context = ReceiveContext(band, "FT4", dial, utcAt(System.currentTimeMillis()))
        decodeBusy = true
        Thread {
            try {
                val file = java.io.File.createTempFile("ft4-", ".wav", cacheDir)
                val text = try {
                    val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("wav error -1")
                    input.use { wav -> file.outputStream().use { wav.copyTo(it) } }
                    decodeReceivedWav(file.absolutePath, context)
                } finally {
                    file.delete()
                }
                mainHandler.post { status = getString(R.string.status_ft_result, context.mode, text, "") }
            } catch (error: Exception) {
                mainHandler.post { status = getString(R.string.status_ft_failed, context.mode, error.message) }
            } finally {
                decodeBusy = false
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
                runOnUiThread { status = getString(R.string.diag_js8_fixture_pass) }
            } catch (error: Exception) {
                Log.e("QSO2Go", "JS8 fixture failed", error)
                runOnUiThread { status = getString(R.string.diag_js8_fixture_failed, error.message) }
            }
        }.start()
    }

    private fun textDecoderSettings() = TextDecoderSettings(
        textCarrierHz, textAfc, textSquelch, autoCenter = mode == "PSK31" && settings.pskAutoCenter,
    )

    private fun setTextCarrier(hz: Double) {
        val carrier = if (mode == "CW") clampToLimits(hz, cwLimits) else hz.coerceIn(0.0, WATERFALL_HZ.toDouble())
        if (mode == "CW") cwCarrierHz = carrier else pskCarrierHz = carrier
        textReceiver?.configure(textDecoderSettings(), retune = true)
        textSnapshot = textSnapshot?.copy(carrierHz = carrier)
    }

    private fun tuneFromWaterfall(hz: Double) {
        if (cwSkimActive) selectCw(CwSelection(false, ChannelTarget(SkimMode.CW, hz)))
        else setTextCarrier(hz)
    }

    private fun selectCw(selection: CwSelection) {
        setTextCarrier(selection.target.offsetHz)
        updateSettings(settings.copy(cwAuto = selection.cwAuto))
        replyTargetListener?.onReplyTarget(cwTarget)
    }

    private fun closeTextReceiver() {
        sstv.close()
        textReceiveToken = null
        skimReceiver?.close()
        skimReceiver = null
        skimSnapshot = SkimSnapshot()
        val previous = textReceiver
        textReceiver = null
        previous?.close()
        textSnapshot = null
    }

    private fun restartTextReceiver(sampleRate: Int? = when {
        record != null -> SAMPLE_RATE
        kiwi != null || usbSdr != null -> 12_000
        else -> null
    }) {
        closeTextReceiver()
        if (sampleRate != null && supportsSstvReceive(mode)) sstv.open()
        if (sampleRate == null || !supportsTextReceive(mode) || parseFrequency(dial) == null) return
        val decoderMode = textDecoderMode
        val context = ReceiveContext(band, mode, dial, "")
        val token = Any()
        textReceiveToken = token
        if (cwSkimActive) {
            val options = SkimSettings(settings.skimMaxChannels, settings.skimSilenceTimeoutS)
            skimReceiver = SkimmerReceiver(context, sampleRate, options,
                engineFactory = { rate, config -> NativeSkimEngine(SkimMode.CW, rate, config) },
            ) { snapshot, lines ->
                mainHandler.post {
                    if (textReceiveToken != token) return@post
                    skimSnapshot = snapshot
                    if (lines.isNotEmpty()) addReceivedDecodes(lines)
                }
            }
            return
        }
        textReceiver = TextModeReceiver(context, sampleRate, textDecoderSettings(),
            engineFactory = { hz -> NativeTextDecoderEngine(decoderMode, sampleRate, hz) },
            autoCenterFactory = { rate -> PskAutoCenter(rate) },
        ) { snapshot, lines ->
            mainHandler.post {
                if (textReceiveToken != token) return@post
                if (mode == "PSK31" && settings.pskAutoCenter && abs(snapshot.carrierHz - pskCarrierHz) > 0.5) {
                    pskCarrierHz = snapshot.carrierHz
                }
                textSnapshot = snapshot
                if (lines.isNotEmpty()) {
                    addReceivedDecodes(lines)
                }
            }
        }
    }

    private fun addReceivedDecodes(incoming: List<HeardDecode>) {
        if (incoming.isNotEmpty()) lastDecodeMs = System.currentTimeMillis()
        val previous = sessionHeard
        val updated = HeardLists(heard, previous).receive(incoming, settings.historyLimit)
        sessionHeard = updated.session
        heard = updated.history
        saveHeardHistory(heard)

        if (!settings.alertToMeSound && !settings.alertToMeVibrate) return
        val hasNewDirectedDecode = incoming.any { item ->
            isDirectedToMe(item, settings.callsign) &&
                previous.none { it == item || isMergeDuplicate(item, it) }
        }
        if (!hasNewDirectedDecode) return

        if (settings.alertToMeSound) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(this, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                    play()
                }
            }.onFailure { Log.w("QSO2Go", "Could not play the receive alert", it) }
        }
        if (settings.alertToMeVibrate) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    getSystemService(Vibrator::class.java)
                }
                vibrator?.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
            }.onFailure { Log.w("QSO2Go", "Could not vibrate for the receive alert", it) }
        }
    }

    private fun retuneIfListening() {
        val hz = parseFrequency(dial)
        synchronized(sdrLock) {
            tuneGeneration++
            collectAfterMs = System.currentTimeMillis() + 1_000
            resetFtCollectors()
            js8Collectors.forEach { it.window.reset() }
            if (kiwi != null && (hz == null || bandNear(hz) == null)) {
                closeTextReceiver()
                return
            }
            restartTextReceiver()
            if (hz != null) kiwi?.tune(dialKhz(hz))
        }
        val opened = usbSdr ?: return
        if (hz != null && tuneUsbSdr(opened, hz) < 0) {
            failUsbSdr(UsbSdrNative.lastError())
        }
    }

    private fun receiverOrigin(): LatLon? {
        val lat = userLat
        val lon = userLon
        return if (lat != null && lon != null) LatLon(lat, lon) else gridCenter(settings.grid)
    }

    private fun refreshReceivers() {
        if (!online || receiversLoading) return
        receiversLoading = true
        receiverNote = getString(R.string.receiver_reading_directory)
        Thread {
            val lookup = KiwiClient.loadLive()
            val live = lookup.listings
            mainHandler.post {
                receiversLoading = false
                listings = live
                val origin = receiverOrigin()
                val nearest = nearestOpen(live, origin?.lat, origin?.lon)
                val usa = live.count { it.country == "USA" }
                receiverNote = when {
                    live.isEmpty() && lookup.directoryPages == 0 ->
                        getString(R.string.receiver_directory_no_reply, lookup.seeds, lookup.statusReplies)
                    live.isEmpty() && lookup.statusReplies == 0 ->
                        getString(R.string.receiver_status_no_reply, lookup.seeds)
                    live.isEmpty() ->
                        getString(R.string.receiver_status_no_api, lookup.statusReplies)
                    origin == null -> getString(R.string.receiver_default_no_fix, usa, live.size)
                    nearest == null -> getString(R.string.receiver_no_open_slot, usa, live.size)
                    else -> getString(R.string.receiver_nearest_open, usa, live.size)
                }
            }
        }.start()
    }

    private fun chooseReceiver(row: KiwiListing, automatic: Boolean = false) {
        if (!row.open) return
        if (!automatic) selectedHost = row.host
        if (setupProblem(SourcePolicy.ONLINE_SDR) != null) return
        val plan = receiverSelectionPlan(state, kiwi != null || usbSdr != null)
        if (plan.stopCurrent) stopAll()
        usbError = null
        inputSource = SourcePolicy.ONLINE_SDR
        listen.source = listenSource(inputSource)
        if (plan.startSelected) {
            askNotificationPermission()
            state = EarState.Listening
            connectSdr(row)
        }
    }

    private fun updateUsbSettings(next: UsbDeviceSettings) {
        val old = usbProfiles.profile?.settings ?: return
        val active = usbSdr
        if (active != null && !active.applyLive(old, next)) {
            android.widget.Toast.makeText(this, UsbSdrNative.lastError(), android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        usbProfiles.update(next)
    }

    private fun startUsbSdr() {
        if (state != EarState.Idle) return
        listen.source = listenSource(inputSource)
        if (parseFrequency(dial) == null) {
            status = getString(R.string.status_set_dial)
            return
        }
        stopListenNow()
        val gen = synchronized(sdrLock) { ++sdrGen }
        state = EarState.Listening
        sdrPhase = SdrPhase.Connecting
        clearWaterfall()
        resetSourceTimestamps()
        endedUsb = null
        usbError = null
        sourceLabel = getString(R.string.settings_input_usb_sdr)
        status = getString(R.string.status_connecting, sourceLabel)
        if (!UsbSdrNative.available) return failUsbSdr(getString(R.string.status_usb_unavailable))
        val device = usbController.findDevice() ?: return failUsbSdr(getString(R.string.status_usb_missing))
        openUsbSdr(device, gen, 1)
    }

    private fun openUsbSdr(device: android.hardware.usb.UsbDevice, gen: Int, attempt: Int) {
        usbController.requestPermission(device) { granted ->
            if (gen != sdrGen) return@requestPermission
            usbStart = usbController.startState()
            if (!granted) return@requestPermission failUsbSdr(getString(R.string.status_usb_denied))
            if (attempt == 1) askNotificationPermission()
            usbWorker.execute {
                if (gen != sdrGen) return@execute
                val result = usbController.open(device)
                val next = if (result is UsbSdrController.Reopen && attempt < 3) {
                    usbController.awaitReboot(device, result) { gen == sdrGen }
                } else null
                if (gen != sdrGen) {
                    if (result is UsbSdrController.Opened) usbController.close(result)
                    return@execute
                }
                mainHandler.post {
                    if (gen != sdrGen) {
                        if (result is UsbSdrController.Opened) usbController.close(result)
                        return@post
                    }
                    when (result) {
                        is UsbSdrController.Opened -> connectUsbSdr(result, gen)
                        is UsbSdrController.Failed ->
                            failUsbSdr(getString(R.string.status_usb_open_failed, result.reason))
                        is UsbSdrController.Reopen -> when {
                            next != null -> openUsbSdr(next, gen, attempt + 1)
                            attempt >= 3 -> failUsbSdr(getString(R.string.status_usb_reboot_limit))
                            else -> failUsbSdr(getString(R.string.status_usb_reboot_timeout))
                        }
                    }
                }
            }
        }
    }

    private fun tuneUsbSdr(opened: UsbSdrController.Opened, dialHz: Long): Int {
        val tuning = usbSdrTuning(dialHz, opened.settings.upconverterMHz,
            if (opened.settings.ifBandwidth < 600000) 50000L else USB_SDR_IF_OFFSET_HZ)
        return UsbSdrNative.tune(opened.handle, tuning.hardwareCenterHz, tuning.shiftHz)
    }

    private fun connectUsbSdr(opened: UsbSdrController.Opened, gen: Int) {
        usbSdr = opened
        listen.source = listenSource(inputSource)
        // The dial may have changed while waiting for permission or opening the device.
        val hz = parseFrequency(dial) ?: return failUsbSdr(getString(R.string.status_set_dial))
        if (!usbController.connected(opened, settings)) {
            return failUsbSdr(getString(R.string.usb_unplugged, opened.info.model))
        }
        if (!opened.configure()) {
            return failUsbSdr(getString(R.string.status_usb_setup_failed, UsbSdrNative.lastError()))
        }
        if (tuneUsbSdr(opened, hz) < 0 || !opened.afterTune()) {
            return failUsbSdr(getString(R.string.status_usb_open_failed, UsbSdrNative.lastError()))
        }
        resetSdrAudio()
        Qso2goListeningService.start(this, SourcePolicy.USB_SDR, dial)
        sourceLabel = opened.name
        val audio = SdrAudio(gen)
        val sink = object : UsbSdrSink {
            override fun onAudio(pcm: ShortArray) = audio.accept(12_000, pcm)

            override fun onStopped(reason: String) {
                mainHandler.post {
                    if (gen == sdrGen) {
                        endedUsb = opened.path to opened.info.model
                        failUsbSdr(reason)
                    }
                }
            }
        }
        if (UsbSdrNative.start(opened.handle, sink) < 0) {
            return failUsbSdr(getString(R.string.status_usb_open_failed, UsbSdrNative.lastError()))
        }
        usbListen.attach(NativeUsbDemodPort(opened.handle))
        status = getString(R.string.status_usb_connected, opened.name)
    }

    private fun failUsbSdr(reason: String) {
        stopAll()
        usbError = reason
        sdrPhase = SdrPhase.Failed
        status = reason
    }

    private fun resetSdrAudio() {
        sdrWrite = 0
        sdrHave = 0
        sdrHop = 0
        sdrInputRate = 0
        resetFtCollectors()
        js8Collectors.forEach { it.window.reset() }
        Js8Stats.reset()
        js8StatsSummary = Js8Stats.summary()
        restartTextReceiver(12_000)
    }

    private inner class SdrAudio(private val gen: Int, private val reconnecting: Boolean = false) {
        var receivedAudio = false
            private set

        fun accept(rate: Int, samples: ShortArray) {
            val receivedAtMs = System.currentTimeMillis()
            synchronized(sdrLock) {
                if (gen == sdrGen && !receivedAudio && rate > 0 && samples.isNotEmpty()) {
                    receivedAudio = true
                    mainHandler.post {
                        if (gen != sdrGen) return@post
                        usbError = null
                        sdrPhase = SdrPhase.Streaming
                        val now = System.currentTimeMillis()
                        streamStartMs = now
                        lastSampleMs = now
                        lastNonFlatMs = now
                        reconnectAttempt = 0
                        if (reconnecting) Qso2goListeningService.update(this@MainActivity, SourcePolicy.ONLINE_SDR, dial, "")
                    }
                }
            }
            synchronized(sdrLock) { if (gen == sdrGen) onSdrPcm(rate, samples, gen, receivedAtMs) }
        }
    }

    private fun startSdr() {
        if (!online || state != EarState.Idle) return
        listen.source = listenSource(inputSource)
        askNotificationPermission()
        val hz = parseFrequency(dial)
        if (hz == null) {
            status = getString(R.string.status_set_dial)
            return
        }
        stopListenNow()
        val gen = synchronized(sdrLock) { ++sdrGen }
        state = EarState.Listening
        sdrPhase = SdrPhase.Checking
        clearWaterfall()
        resetSourceTimestamps()
        status = getString(R.string.status_checking_receivers)
        sourceLabel = getString(R.string.source_sdr)
        Thread {
            val lookup = if (listings.isEmpty()) KiwiClient.loadLive() else KiwiLookup(listings, 0, listings.size, listings.size)
            val live = lookup.listings
            if (gen != sdrGen) return@Thread
            mainHandler.post {
                if (gen != sdrGen) return@post
                listings = live
                val origin = receiverOrigin()
                val chosen = if (selectedHost.isEmpty()) nearestOpen(live, origin?.lat, origin?.lon)
                    else live.firstOrNull { it.host == selectedHost && it.open }
                if (chosen == null || setupProblem() != null) {
                    status = getString(R.string.status_no_public_receiver)
                    state = EarState.Idle
                    sdrPhase = SdrPhase.Failed
                    return@post
                }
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
        activeReceiverHost = listing.host
        sdrPhase = SdrPhase.Connecting
        clearWaterfall()
        resetSourceTimestamps()
        if (!reconnecting) {
            userStopped = false
            pendingReconnect?.let { mainHandler.removeCallbacks(it) }
            pendingReconnect = null
            reconnectAttempt = 0
        }
        sourceLabel = getString(R.string.source_sdr_place, listing.place)
        status = getString(R.string.status_connecting, listing.name)
        if (reconnecting) Qso2goListeningService.update(this, SourcePolicy.ONLINE_SDR, dial, status)
        else Qso2goListeningService.start(this, SourcePolicy.ONLINE_SDR, dial)
        resetSdrAudio()
        val gen = sdrGen
        val audio = SdrAudio(gen, reconnecting)
        kiwi = KiwiClient(
            onPcm = audio::accept,
            onText = { line -> Log.i("QSO2Go", line); mainHandler.post { if (gen == sdrGen) status = line } },
            onTerminal = { reason ->
                Log.i("QSO2Go", reason)
                mainHandler.post {
                    val hadAudio: Boolean
                    synchronized(sdrLock) {
                        if (gen != sdrGen) return@post
                        hadAudio = audio.receivedAudio
                        sdrGen++
                        kiwi?.stop()
                        kiwi = null
                        closeTextReceiver()
                        resetFtCollectors()
                        js8Collectors.forEach { it.window.reset() }
                    }
                    clearWaterfall()
                    val looksLikeDrop = !reason.contains("refused", ignoreCase = true) &&
                        !reason.contains("no open API slot", ignoreCase = true)
                    if (!userStopped) {
                        Qso2goListeningService.alertDrop(this, reason, settings.dropAlertSound, settings.dropAlertVibrate)
                    }
                    val attempt = if (hadAudio) 1 else reconnectAttempt + 1
                    val delay = reconnectPolicy.delayFor(attempt)
                    if (userStopped || !settings.autoReconnect || (!hadAudio && !looksLikeDrop) || delay == null) {
                        Qso2goListeningService.stop(this)
                        activeReceiverHost = ""
                        state = EarState.Idle
                        sdrPhase = SdrPhase.Failed
                        status = reason
                        return@post
                    }

                    reconnectAttempt = attempt
                    state = EarState.Listening
                    sdrPhase = SdrPhase.Reconnecting
                    val text = getString(R.string.receiver_reconnecting, (delay + 999) / 1_000, attempt, reconnectPolicy.maxAttempts)
                    status = getString(R.string.receiver_drop_reconnecting, reason, text)
                    Qso2goListeningService.update(this, SourcePolicy.ONLINE_SDR, dial, text)
                    val retryGen = sdrGen
                    val retry = Runnable {
                        if (userStopped || retryGen != sdrGen || reconnectAttempt != attempt) return@Runnable
                        // Keep the mic switch available without attempting an offline connection.
                        if (settings.autoReconnect && !connectivity.isOnline()) {
                            pendingReconnect?.let { mainHandler.postDelayed(it, 10_000L) }
                            return@Runnable
                        }
                        pendingReconnect = null
                        val origin = receiverOrigin()
                        val next = if (selectedHost.isEmpty()) nearestOpen(listings, origin?.lat, origin?.lon)
                            else listings.firstOrNull { it.host == selectedHost && it.open }
                        if (!settings.autoReconnect || next == null || parseFrequency(dial) == null) {
                            Qso2goListeningService.stop(this)
                            activeReceiverHost = ""
                            state = EarState.Idle
                            sdrPhase = SdrPhase.Failed
                            status = reason
                            return@Runnable
                        }
                        connectSdr(next, reconnecting = true)
                    }
                    pendingReconnect = retry
                    mainHandler.postDelayed(retry, delay)
                }
            },
        ).also { it.setTune(listen.currentTune); it.start(listing, dialKhz(hz)) }
    }

    private fun onSdrPcm(rate: Int, pcm: ShortArray, connectionGen: Int, receivedAtMs: Long) {
        if (rate <= 0 || pcm.isEmpty()) return
        noteSamples(pcmPeak(pcm), receivedAtMs)
        if (rate != sdrInputRate) {
            sdrInputRate = rate
            decodeResampler = StreamingPcmResampler(rate, 12_000)
            waterfallResampler = StreamingPcmResampler(rate, SAMPLE_RATE)
            resetFtCollectors()
            js8Collectors.forEach { it.window.reset() }
        }
        pushSdrWaterfall(shortsToFloat(waterfallResampler.push(pcm)), connectionGen)
        // Only Kiwi uses this PCM for listening. USB SDR sends decoder PCM here and listens via JNI.
        if (inputSource == SourcePolicy.ONLINE_SDR) listen.feedAudio(pcm, pcm.size, rate, cwCarrierHz)
        if (listen.decodersPaused) {
            resetFtCollectors()
            js8Collectors.forEach { it.window.reset() }
            return
        }
        val twelve = decodeResampler.push(pcm)
        if (supportsSstvReceive(mode)) {
            if (receivedAtMs >= collectAfterMs) sstv.feed(twelve)
            return
        }
        if (supportsTextReceive(mode)) {
            if (receivedAtMs >= collectAfterMs) {
                textReceiver?.feed(twelve)
                skimReceiver?.feed(twelve)
            }
            return
        }
        feedWideband(twelve, connectionGen, receivedAtMs)
    }

    private fun feedWideband(twelve: ShortArray, connectionGen: Int, receivedAtMs: Long) {
        if (!supportsWidebandReceive(mode)) { resetFtCollectors(); return }
        if (mode == "JS8") {
            for (collector in js8Collectors) {
                if (collector.speed in settings.js8Speeds) feedJs8(collector, twelve, connectionGen, receivedAtMs)
                else collector.window.reset()
            }
            return
        }
        feedFtSlot(twelve, connectionGen, receivedAtMs)
    }

    private fun feedFtSlot(twelve: ShortArray, connectionGen: Int, receivedAtMs: Long) {
        if (receivedAtMs < collectAfterMs) return
        val collector = if (mode == "FT4") ft4Collector else ft8Collector
        val captures = collector.push(twelve, receivedAtMs) { boundary ->
            ftContexts[boundary] = FtSlotContext(
                tuneGeneration, ReceiveContext(band, mode, dial, utcAt(boundary)), utcDateAt(boundary),
            )
        }
        for (capture in captures) {
            val context = ftContexts.remove(capture.utcStartMs) ?: continue
            decodeSlot(capture.pcm, connectionGen, context)
        }
    }

    private fun resetFtCollectors() {
        ft8Collector.reset()
        ft4Collector.reset()
        ftContexts.clear()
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

    private fun pushSdrWaterfall(samples: FloatArray, connectionGen: Int) {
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
                    if (connectionGen != sdrGen) return@post
                    peak = max
                    waterfall.push(row)
                    waterfallTick++
                }
            }
        }
    }

    private fun decodeSlot(pcm: ShortArray, connectionGen: Int, slot: FtSlotContext) {
        val context = slot.receive
        val tuning = slot.tuning
        if (!isFtMode(context.mode) || tuning != tuneGeneration) return
        val gen = connectionGen
        if (decodeBusy) {
            mainHandler.post { if (gen == sdrGen && tuning == tuneGeneration) status = getString(R.string.status_bridge_busy) }
            return
        }
        decodeBusy = true
        Thread {
            try {
                val file = java.io.File(cacheDir, "ft-slot.wav")
                writePcmWav(file.absolutePath, pcm, 12_000)
                val text = decodeReceivedWav(file.absolutePath, context)
                val details = if (context.mode == "FT4") Ft4Bridge.lastDetails() else Ft8Bridge.lastDetails()
                val statusDt = if (context.mode == "FT8" && Ft8Bridge.lastDtCount() > 0) {
                    val medianDt = Ft8Bridge.lastMedianDt()
                    val logDt = String.format(java.util.Locale.ROOT, "%+.2f", medianDt)
                    Log.i("QSO2Go", "FT8 slot ${context.utc} median DT $logDt s over ${Ft8Bridge.lastDtCount()} decodes")
                    getString(R.string.status_ft8_dt, String.format(java.util.Locale.ROOT, "%+.1f", medianDt))
                } else ""
                Log.i("QSO2Go", "${context.mode} bridge: $text")
                mainHandler.post {
                    if (gen != sdrGen || tuning != tuneGeneration) return@post
                    status = getString(R.string.status_ft_result, context.mode, text, statusDt)
                    val incoming = attachFt8Details(context.parse(text), text, details).map { it.copy(utcDate = slot.date) }
                    if (incoming.isNotEmpty()) {
                        addReceivedDecodes(incoming)
                    }
                }
            } catch (error: Exception) {
                mainHandler.post { if (gen == sdrGen && tuning == tuneGeneration) status = getString(R.string.status_ft_failed, context.mode, error.message) }
            } finally { decodeBusy = false }
        }.start()
    }

    private fun decodeJs8Slot(slot: Js8Collector, pcm: ShortArray, connectionGen: Int,
                              capturedTuning: Int, capturedBand: String, capturedDial: String,
                              capturedUtc: String, capturedDate: String) {
        if (capturedTuning != tuneGeneration) return
        val job = Js8Job(pcm, connectionGen, capturedTuning, capturedBand, capturedDial, capturedUtc, capturedDate)
        Js8Stats.offered(slot.speed)
        Log.i("QSO2Go", "JS8 ${slot.speed} slot offered samples=${pcm.size} utc=$capturedUtc")
        mainHandler.post {
            if (connectionGen == sdrGen) js8StatsSummary = Js8Stats.summary()
        }
        val start = slot.queue.offer(job) ?: return
        runJs8Job(slot, start)
    }

    private fun runJs8Job(slot: Js8Collector, job: Js8Job) {
        if (job.tuning != tuneGeneration || slot.speed !in settings.js8Speeds) {
            val next = slot.queue.finished()
            if (next != null) runJs8Job(slot, next)
            return
        }
        Thread {
            synchronized(sdrLock) {
                if (job.connectionGen == sdrGen) Js8Stats.started(slot.speed)
            }
            try {
                val file = java.io.File(cacheDir, "sdr-js8-${slot.speed.lowercase()}.wav")
                writePcmWav(file.absolutePath, job.pcm, 12_000)
                val text = Js8Bridge.decodeWav(file.absolutePath, js8SpeedCode(slot.speed))
                val stats = Js8Bridge.lastStats()
                Log.i("QSO2Go", "JS8Call ${slot.speed}: ${displayJs8DecodeResult(text)}")
                val incoming = text.lineSequence().mapNotNull {
                    parseHeardDecode(it, job.utc, job.band, "JS8", job.dial)
                        ?.copy(js8Speed = slot.speed, utcDate = job.date)
                }.toList()
                Log.i("QSO2Go", "JS8 ${slot.speed} cycle utc=${job.utc} dial=${job.dial} $stats frames=${incoming.size}")
                synchronized(sdrLock) {
                    if (job.connectionGen == sdrGen) Js8Stats.finished(slot.speed, incoming.size, job.utc)
                }
                val summary = when (incoming.size) {
                    0 -> getString(R.string.status_no_decode)
                    1 -> displayHeardText(incoming[0].text, "JS8")
                    else -> getString(R.string.status_js8_frames, incoming.size)
                }
                mainHandler.post {
                    if (job.connectionGen != sdrGen || job.tuning != tuneGeneration || slot.speed !in settings.js8Speeds) return@post
                    if (incoming.isNotEmpty()) {
                        addReceivedDecodes(incoming)
                        val shown = decodesForContext(sessionHeard, job.band, "JS8", job.dial).size
                        status = getString(R.string.status_js8_result_count, slot.speed, summary, shown)
                        lastJs8CountStatus = status
                    } else if (status != lastJs8CountStatus) {
                        status = getString(R.string.status_js8_result, slot.speed, summary)
                    }
                }
            } catch (error: Exception) {
                synchronized(sdrLock) {
                    if (job.connectionGen == sdrGen) Js8Stats.failed(slot.speed, error.message ?: error.javaClass.simpleName)
                }
                Log.e("QSO2Go", "JS8 failed (${slot.speed})", error)
                mainHandler.post {
                    if (job.connectionGen == sdrGen && job.tuning == tuneGeneration && slot.speed in settings.js8Speeds) {
                        status = getString(R.string.status_js8_failed, slot.speed, error.message)
                    }
                }
            } finally {
                Log.i("QSO2Go", Js8Stats.summary().lineSequence().joinToString(" | "))
                mainHandler.post {
                    if (job.connectionGen == sdrGen) js8StatsSummary = Js8Stats.summary()
                }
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
        val restartCw = mode == "CW" && (settings.cwAuto != updated.cwAuto ||
            updated.cwAuto && (settings.skimMaxChannels != updated.skimMaxChannels ||
                settings.skimSilenceTimeoutS != updated.skimSilenceTimeoutS))
        if (settings.grid != updated.grid) {
            grid = updated.grid
            gridDraft = updated.grid
        }
        if (settings.callsign != updated.callsign) callsignDraft = updated.callsign
        synchronized(sdrLock) {
            for (collector in js8Collectors) {
                if (collector.speed !in updated.js8Speeds) {
                    collector.window.reset()
                    collector.queue.clearPending()
                }
            }
            settings = updated
        }
        SettingsStore.save(this, updated)
        if (restartCw) restartTextReceiver()
    }

    private fun updateGrid(value: String) {
        gridDraft = value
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
                gridNote = getString(R.string.main_grid_no_provider)
                return
            }
        }
        gridNote = getString(R.string.main_grid_waiting, provider)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                manager.removeUpdates(this)
                val computed = maidenhead(location.latitude, location.longitude)
                updateGrid(computed)
                userLat = location.latitude
                userLon = location.longitude
                gridNote = getString(R.string.main_grid_gps_fix, location.latitude.format(), location.longitude.format(), computed)
            }
        }
        try {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, mainLooper)
            manager.getLastKnownLocation(provider)?.let { last ->
                val computed = maidenhead(last.latitude, last.longitude)
                updateGrid(computed)
                userLat = last.latitude
                userLon = last.longitude
                gridNote = getString(R.string.main_grid_last_fix, last.latitude.format(), last.longitude.format(), computed)
            }
        } catch (security: SecurityException) {
            gridNote = getString(R.string.main_grid_permission_denied)
        }
    }

    private fun pcmPeak(samples: ShortArray, count: Int = samples.size): Float {
        var max = 0
        for (i in 0 until count) {
            max = maxOf(max, abs(samples[i].toInt()))
        }
        return max / 32768f
    }

    private fun startListen() {
        listen.source = listenSource(inputSource)
        askNotificationPermission()
        stopPlayback()
        val opened = openMic()
        if (opened == null) {
            sdrPhase = SdrPhase.Failed
            status = getString(R.string.status_mic_open_failed)
            return
        }
        val (recorder, label) = opened
        sourceLabel = label
        record = recorder
        stopListen = false
        state = EarState.Listening
        sdrPhase = SdrPhase.Streaming
        clearWaterfall()
        val now = System.currentTimeMillis()
        streamStartMs = now
        lastSampleMs = now
        lastNonFlatMs = now
        lastDecodeMs = 0L
        status = getString(R.string.status_listening)
        recorder.startRecording()
        Qso2goListeningService.start(this, SourcePolicy.MIC, dial)
        restartTextReceiver(SAMPLE_RATE)
        val gen = synchronized(sdrLock) {
            resetFtCollectors()
            js8Collectors.forEach { it.window.reset() }
            Js8Stats.reset()
            js8StatsSummary = Js8Stats.summary()
            ++sdrGen
        }
        listenThread = Thread {
            val ring = FloatArray(FFT_N)
            var write = 0
            var have = 0
            var sinceHop = 0
            val buf = ShortArray(4096)
            val resampler = StreamingPcmResampler(SAMPLE_RATE, 12_000)
            while (!stopListen) {
                val receiver = textReceiver
                val skimmer = skimReceiver
                val n = recorder.read(buf, 0, buf.size)
                if (n < 0) {
                    mainHandler.post {
                        if (record !== recorder) return@post
                        stopAll()
                        sdrPhase = SdrPhase.Failed
                        status = "Mic stopped (audio read error $n)."
                    }
                    break
                }
                if (n == 0) continue
                val receivedAtMs = System.currentTimeMillis()
                val level = pcmPeak(buf, n)
                receiver?.feed(buf, n)
                skimmer?.feed(buf, n)
                synchronized(sdrLock) {
                    if (gen == sdrGen) {
                        listen.feedAudio(buf, n, SAMPLE_RATE, cwCarrierHz)
                        noteSamples(level, receivedAtMs)
                        if (supportsSstvReceive(mode)) {
                            sstv.feed(resampler.push(buf.copyOf(n)))
                        } else if (supportsWidebandReceive(mode)) {
                            feedWideband(resampler.push(buf.copyOf(n)), gen, receivedAtMs)
                        }
                    }
                }
                for (i in 0 until n) {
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
                        mainHandler.post {
                            if (gen != sdrGen) return@post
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
            if (tryUnprocessed) add(MediaRecorder.AudioSource.UNPROCESSED to getString(R.string.source_mic_unprocessed))
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to getString(R.string.source_mic_voice_recognition))
            add(MediaRecorder.AudioSource.MIC to getString(R.string.source_mic_generic))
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
                return recorder to getString(R.string.source_mic_detail, name)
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
        status = getString(R.string.status_playing)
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
        status = getString(R.string.status_logged, qso.callsign)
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
        listen.stop()
        activeReceiverHost = ""
        userStopped = true
        pendingReconnect?.let { mainHandler.removeCallbacks(it) }
        pendingReconnect = null
        Qso2goListeningService.stop(this)
        if (inputSource == SourcePolicy.USB_SDR) usbController.cancelPermissionRequest()
        val opened = synchronized(sdrLock) {
            sdrGen++
            kiwi?.stop()
            kiwi = null
            resetFtCollectors()
            js8Collectors.forEach { it.window.reset() }
            usbSdr.also { usbSdr = null }
        }
        usbListen.detach()
        // Native close joins the reader, which may itself be waiting for sdrLock.
        if (opened != null) usbWorker.execute { usbController.close(opened) }
        stopListenNow()
        stopPlayback()
        state = EarState.Idle
        status = getString(R.string.status_idle)
        sdrPhase = SdrPhase.Idle
        clearWaterfall()
        resetSourceTimestamps()
    }

    private fun stopListenNow() {
        closeTextReceiver()
        stopListen = true
        if (record != null) {
            synchronized(sdrLock) {
                sdrGen++
                resetFtCollectors()
                js8Collectors.forEach { it.window.reset() }
            }
        }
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
        if (state == EarState.Listening) {
            state = EarState.Idle
            sdrPhase = SdrPhase.Idle
        }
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
            status = getString(R.string.status_tone_finished)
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
private fun waterfallColor(v: Float): Color {
    val x = v.coerceIn(0f, 1f)
    return when {
        x < 0.33f -> Color(0f, 0f, x / 0.33f)
        x < 0.66f -> Color(0f, (x - 0.33f) / 0.33f, 1f)
        else -> Color((x - 0.66f) / 0.34f, 1f, 1f - (x - 0.66f) / 0.34f)
    }
}
