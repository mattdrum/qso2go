"""Host UI wiring regressions; device interaction is also required."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
PACKAGE = ROOT / 'app/src/main/java/com/drummonds/qso2go'
ACTIVITY = (PACKAGE / 'MainActivity.kt').read_text()
STRINGS = (ROOT / 'app/src/main/res/values/strings.xml').read_text()
SOURCE = '\n'.join(p.read_text() for p in sorted(PACKAGE.glob('*.kt'))) + '\n' + STRINGS

class TabbedUiTest(unittest.TestCase):
    def test_main_starts_and_each_workspace_is_a_tab(self):
        s = ACTIVITY
        self.assertIn('mutableStateOf("Main")', s)
        for label in ('Main', 'Receive', 'History', 'Log', 'Map'):
            self.assertIn('"' + label + '" ->', s)
        self.assertNotIn('NavigationBar', SOURCE)
        self.assertNotIn('bottomBar', s)
        self.assertIn('AppHeader(', s)
        header = (PACKAGE / 'AppHeader.kt').read_text()
        self.assertIn('DropdownMenu(', header)
        self.assertIn('headerTabs.forEach', header)
        for tab in ('Main', 'Receive', 'History', 'Log', 'Map'):
            self.assertIn(f'"{tab}" to R.string.header_{tab.lower()}', header)
        startup = s.split('override fun onCreate')[1].split('override fun onStop')[0]
        self.assertLess(startup.index('enableEdgeToEdge('), startup.index('setContent'))

    def test_unsupported_modes_do_not_enter_ft8_decoder(self):
        s = ACTIVITY
        slot = s.split('private fun decodeSlot(')[1].split('private fun askMic')[0]
        self.assertIn('if (!supportsWidebandReceive(mode))', s)
        self.assertNotIn('Ft8Bridge.decodeWav', slot)
        self.assertIn('name="receive_decoder_unavailable">%1$s decoder unavailable', STRINGS)
        self.assertIn('stringResource(R.string.receive_decoder_unavailable, mode)', s)

    def test_receive_ignores_legacy_offset_filter_in_both_layouts(self):
        receive = ACTIVITY.split('private fun ReceiveTab(')[1].split('private fun TextReceivePanel')[0]
        waterfall = (PACKAGE / 'WaterfallView.kt').read_text()
        self.assertNotIn('rxFilterOn', receive)
        self.assertNotIn('RxFilterChip', SOURCE)
        self.assertNotIn('Near offset', STRINGS)
        self.assertNotIn('showRxOffset', waterfall)
        self.assertNotIn('xAt(rxOffsetHz)', waterfall)
        self.assertEqual(receive.count('results(entries)'), 2)
        self.assertIn('settings.copy(rxOffsetHz = it)', receive)
        self.assertIn('txMarkerHz', waterfall)

    def test_receive_reserves_space_for_output_at_large_font(self):
        s = ACTIVITY
        receive = s.split('private fun ReceiveTab(')[1].split('private fun DecodeList')[0]
        self.assertIn('val expanded = !settings.waterfallCompact', receive)
        self.assertIn('name="receive_waterfall_expand">Expand waterfall', STRINGS)
        self.assertIn('name="receive_waterfall_collapse">Collapse waterfall', STRINGS)
        self.assertIn('if (expanded) R.string.receive_waterfall_collapse else R.string.receive_waterfall_expand', receive)
        self.assertIn('contentDescription = waterfallDescription', receive)
        self.assertNotIn('R.string.receive_title', receive)
        self.assertIn('height(waterfallHeightDp(expanded, landscape).dp)', receive)
        self.assertNotIn('height(210.dp)', receive)
        self.assertIn('Modifier.weight(1f)', receive)
        self.assertIn('BandStrip(band, dial)', receive)
        self.assertNotIn('Hide frequency reference', SOURCE)
        self.assertNotIn('gold: dial', SOURCE)
        self.assertNotIn('clock not measured', SOURCE)
        self.assertNotIn('Reports are message content', SOURCE)
        self.assertIn('localClock(item.utc, item.utcDate)', s)
        self.assertNotIn('${item.utc} UTC', SOURCE)

    def test_sdr_directory_check_starts_before_choose(self):
        s = ACTIVITY
        startup = s.split('override fun onCreate')[1].split('override fun onStop')[0]
        self.assertIn('refreshReceivers()', startup)
        self.assertIn('name="listening_receiver">Receiver', STRINGS)
        tab = (PACKAGE / 'StationSetupTab.kt').read_text()
        self.assertIn('stringResource(R.string.listening_receiver)', tab)
        self.assertIn('onClick = actions.onReceiver', tab)
        self.assertIn('onReceiver = { showReceivers = true }', s)
        self.assertIn('onRefresh = ::refreshReceivers', s)
        choose = s.split('private fun chooseReceiver(')[1].split('private fun startSdr()')[0]
        self.assertNotIn('refreshReceivers()', choose)
        refresh = s.split('private fun refreshReceivers()')[1].split('private fun chooseReceiver(')[0]
        self.assertNotIn('selectedHost =', refresh)
        self.assertIn('activeReceiverHost = listing.host', s)

    def test_band_and_mode_changes_apply_table_primary_dial(self):
        s = ACTIVITY
        picker = s.split('private fun TuneSheet()')[1].split('private fun pickBand')[0]
        self.assertIn('pickBand(it)', picker)
        self.assertIn('pickMode(ModeFamilies.modeAfterFamilyChange(candidate, band))', picker)
        self.assertIn('ModeFamilies.js8SpeedsFor(candidate)', picker)
        self.assertIn('pickMode(candidate)', picker)
        self.assertIn('tuneFor(mode, band)', s.split('private fun pickBand')[1].split('private fun showTune')[0])
        self.assertIn('dial = ""', s.split('private fun pickBand')[1].split('private fun showTune')[0])

    def test_history_is_current_band_and_mode_across_dials(self):
        s = ACTIVITY
        self.assertIn('"History" -> HistoryScreen(historyForContext(heard, band, mode)', s)
        self.assertIn('Text(stringResource(R.string.history_title, band, mode)', (PACKAGE / 'HistoryScreen.kt').read_text())
        self.assertIn('<string name="history_title">History · %1$s · %2$s</string>',
                      STRINGS)
        self.assertNotIn('all modes / bands', SOURCE)

    def test_live_tuning_command_is_observable_and_not_decoder_gated(self):
        s = (ROOT / 'app/src/main/java/com/drummonds/qso2go/KiwiClient.kt').read_text()
        self.assertIn('onText("SDR queued: $command")', s)
        # the command text (Locale.US formatting) lives in the shared KiwiTune definition
        tune = (ROOT / 'app/src/main/java/com/drummonds/qso2go/listen/ListenMode.kt').read_text()
        self.assertIn('Locale.US', tune)
        self.assertIn('kiwiTune.command(khz)', s)

    def test_old_receiver_pcm_and_retune_settling_are_guarded(self):
        s = ACTIVITY
        self.assertIn('synchronized(sdrLock) { if (gen == sdrGen) onSdrPcm(rate, samples, gen, receivedAtMs) }', s)
        self.assertIn('collectAfterMs = System.currentTimeMillis() + 1_000', s)
        live = s.split('private fun onSdrPcm')[1].split('private fun resetFtCollectors')[0]
        self.assertLess(live.index('if (receivedAtMs < collectAfterMs) return'),
                        live.index('collector.push(twelve, receivedAtMs)'))
        self.assertIn('val collector = if (mode == "FT4") ft4Collector else ft8Collector', live)

    def test_js8_is_decoded_separately_from_ft8(self):
        s = ACTIVITY
        slot = s.split('private fun decodeSlot(')[1].split('private fun decodeJs8Slot')[0]
        self.assertIn('!isFtMode(context.mode) || tuning != tuneGeneration', slot)
        self.assertNotIn('Js8Bridge', slot)
        js8 = s.split('private fun decodeJs8Slot')[1].split('private fun askMic')[0]
        self.assertIn('Js8Bridge.decodeWav', js8)
        self.assertIn('js8Speed = slot.speed', js8)
        self.assertIn('if (collector.speed in settings.js8Speeds) feedJs8(collector, twelve, connectionGen, receivedAtMs)', s)
        self.assertNotIn('pickJs8Speed', s)
        self.assertIn('ModeFamilies.js8ChoiceFor(settings.js8Speeds)', s)
        receive = s.split('private fun ReceiveTab(')[1].split('private fun DecodeList')[0]
        # JS8 must never fall into the "decoder unavailable" branch: that guard now
        # lives in supportsWidebandReceive (FT8 + JS8) and supportsTextReceive (CW + PSK31).
        self.assertIn('!supportsWidebandReceive(mode) && !textMode', receive)
        receive_context = (ROOT / 'app/src/main/java/com/drummonds/qso2go/ReceiveContext.kt').read_text()
        self.assertIn('fun supportsWidebandReceive(mode: String): Boolean = isFtMode(mode) || mode == "JS8"', receive_context)
        self.assertIn('fun isFtMode(mode: String?): Boolean = mode == "FT8" || mode == "FT4"', receive_context)
        self.assertNotIn('JS8 decoder unavailable', SOURCE)

    def test_live_sdr_resampling_preserves_phase_across_packets(self):
        s = ACTIVITY
        live = s.split('private fun onSdrPcm')[1].split('private fun pushSdrWaterfall')[0]
        self.assertIn('decodeResampler.push(pcm)', live)
        self.assertIn('waterfallResampler.push(pcm)', live)
        self.assertNotIn('resampleShorts(pcm, rate, 12_000)', live)
        self.assertIn('decodeResampler = StreamingPcmResampler(rate, 12_000)', s)

    def test_terminal_sdr_connection_clears_listening_state(self):
        activity = ACTIVITY
        kiwi = (ROOT / 'app/src/main/java/com/drummonds/qso2go/KiwiClient.kt').read_text()
        self.assertIn('onTerminal = { reason ->', activity)
        self.assertIn('if (gen != sdrGen) return@post', activity)
        self.assertIn('Qso2goListeningService.stop(this)', activity)
        self.assertIn('state = EarState.Idle', activity)
        self.assertIn('terminate("SDR refused the connection")', kiwi)
        self.assertIn('terminate("SDR closed:', kiwi)
        self.assertIn('onTerminal(reason)', kiwi)

    def test_sdr_pcm_teardown_excludes_inflight_callbacks(self):
        source = ACTIVITY
        self.assertIn('private val sdrLock = Any()', source)
        self.assertIn('synchronized(sdrLock) { if (gen == sdrGen) onSdrPcm(rate, samples, gen, receivedAtMs) }', source)
        self.assertIn('synchronized(sdrLock) {', source.split('onTerminal = { reason ->')[1].split(').also')[0])
        self.assertIn('decodeJs8Slot(slot, captured.pcm, connectionGen,', source)
        self.assertIn('decodeSlot(capture.pcm, connectionGen, context)', source)

    def test_all_decode_status_posts_are_generation_guarded(self):
        s = ACTIVITY
        self.assertIn('if (gen == sdrGen && tuning == tuneGeneration) status = getString(R.string.status_bridge_busy)', s)
        self.assertIn('name="status_bridge_busy">Bridge busy. Slot skipped.', STRINGS)
        self.assertNotIn('JS8 ${slot.speed} busy. Slot skipped.', SOURCE)
        self.assertNotIn('busy. Slot skipped.', SOURCE.replace('Bridge busy. Slot skipped.', ''))
        self.assertIn('slot.queue.offer(job)', s)
        self.assertIn('status = getString(R.string.status_js8_result, slot.speed, summary)', s)
        self.assertIn('if (gen == sdrGen && tuning == tuneGeneration) status = getString(R.string.status_ft_failed, context.mode, error.message)', s)
        self.assertIn('if (job.connectionGen == sdrGen && job.tuning == tuneGeneration && slot.speed in settings.js8Speeds)', s)
        self.assertIn('status = getString(R.string.status_js8_failed, slot.speed, error.message)', s)
        self.assertIn('name="status_js8_result">JS8 %1$s: %2$s', STRINGS)
        self.assertIn('name="status_ft_failed">%1$s decoder failed (%2$s)', STRINGS)
        self.assertIn('name="status_js8_failed">JS8 %1$s failed: %2$s', STRINGS)

    def test_js8_live_collection_includes_boundary_packet(self):
        s = ACTIVITY
        js8 = s.split('private fun feedJs8(')[1].split('private fun pushSdrWaterfall')[0]
        self.assertIn('val receivedAtMs = System.currentTimeMillis()', s)
        self.assertIn('onSdrPcm(rate, samples, gen, receivedAtMs)', s)
        self.assertIn('slot.window.push(twelve)', js8)
        self.assertIn('decodeJs8Slot(slot, captured.pcm, connectionGen,', js8)
        self.assertNotIn('if (!slot.collecting)', js8)

    def test_shared_decode_search(self):
        screen = (PACKAGE / 'HistoryScreen.kt').read_text()
        self.assertIn('DecodeResults(entries, mode, query,', ACTIVITY)
        self.assertIn('DecodeResults(entries, mode, query,', screen)
        self.assertIn('DecodeSearchRow(', screen.split('internal fun DecodeResults(')[1])
        self.assertIn('name="decode_search">Search decodes', STRINGS)
        self.assertIn('name="decode_clear_search">Clear search', STRINGS)

    def test_log_is_confirmed_without_manufactured_date(self):
        s = ACTIVITY
        log = s.split('private fun logSelectedDecode')[1].split('private fun stopAll')[0]
        self.assertNotIn('utcDateNow()', log)
        self.assertNotIn('selected.band ?: band', log)
        self.assertIn('selectedHeard = null', log)
        self.assertIn('Confirm completed QSO', SOURCE)
        self.assertIn('Text(stringResource(R.string.confirm_title))', s)
        screen = (PACKAGE / 'LogScreen.kt').read_text()
        self.assertIn('LogScreen(', s.split('private fun LogTab()')[1].split('@Composable')[0])
        self.assertIn('stringResource(R.string.log_search)', screen)
        self.assertIn('name="log_search">Search saved ADIF', STRINGS)

    def test_mic_loop_feeds_every_wideband_mode_including_js8(self):
        # Root cause of "JS8 on the mic never decodes": the mic loop only fed FT8/FT4.
        s = ACTIVITY
        mic = s.split('private fun startListen()')[1].split('private fun openMic')[0]
        self.assertNotIn('isFtMode(mode)', mic)
        self.assertIn('feedWideband(', mic)
        live = s.split('private fun onSdrPcm')[1].split('private fun feedWideband')[0]
        self.assertIn('feedWideband(', live)
        wide = s.split('private fun feedWideband')[1].split('private fun feedFtSlot')[0]
        self.assertIn('feedJs8(', wide)
        self.assertIn('settings.js8Speeds', wide)
        stop = s.split('private fun stopListenNow')[1].split('private fun stopPlayback')[0]
        self.assertIn('js8Collectors.forEach { it.window.reset() }', stop)
        self.assertNotIn('Mic input is waterfall-only', STRINGS)
        self.assertIn('fun micDecodes', (PACKAGE / 'ReceiveContext.kt').read_text())

if __name__ == '__main__':
    unittest.main()
