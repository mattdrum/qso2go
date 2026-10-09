"""Host UI wiring regressions; device interaction is also required."""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'app/src/main/java/com/drummonds/qrg/MainActivity.kt'

class TabbedUiTest(unittest.TestCase):
    def test_main_starts_and_each_workspace_is_a_tab(self):
        s = SOURCE.read_text()
        self.assertIn('mutableStateOf("Main")', s)
        for label in ('Main', 'Receive', 'History', 'Log'):
            self.assertIn('"' + label + '" ->', s)
        self.assertIn('NavigationBar', s)

    def test_unsupported_modes_do_not_enter_ft8_decoder(self):
        s = SOURCE.read_text()
        slot = s.split('private fun decodeSlot(pcm: ShortArray)')[1].split('private fun askMic')[0]
        self.assertIn('if (!supportsWidebandReceive(mode))', s)
        self.assertNotIn('Ft8Bridge.decodeWav', slot)
        self.assertIn('decoder unavailable', s)

    def test_receive_reserves_space_for_output_at_large_font(self):
        s = SOURCE.read_text()
        receive = s.split('private fun ReceiveTab()')[1].split('private fun DecodeList')[0]
        self.assertIn('height(110.dp)', receive)
        self.assertNotIn('height(210.dp)', receive)

    def test_band_and_mode_changes_apply_table_primary_dial(self):
        s = SOURCE.read_text()
        picker = s.split('private fun TunePickerWindow()')[1].split('private fun ReceiverPickerWindow()')[0]
        self.assertIn('pickMode(candidate)', picker)
        self.assertIn('tuneFor(mode, band)', s.split('private fun pickBand')[1].split('private fun showTune')[0])
        self.assertIn('dial = ""', s.split('private fun pickBand')[1].split('private fun showTune')[0])

    def test_history_is_current_band_and_mode_across_dials(self):
        s = SOURCE.read_text()
        self.assertIn('"History" -> DecodeList(historyForContext(heard, band, mode), true)', s)
        self.assertIn('Text("History · $band · $mode"', s)
        self.assertNotIn('all modes / bands', s)

    def test_live_tuning_command_is_observable_and_not_decoder_gated(self):
        s = (ROOT / 'app/src/main/java/com/drummonds/qrg/KiwiClient.kt').read_text()
        self.assertIn('onText("SDR queued: $command")', s)
        self.assertIn('java.util.Locale.US', s)

    def test_old_receiver_pcm_and_retune_settling_are_guarded(self):
        s = SOURCE.read_text()
        self.assertIn('if (gen == sdrGen) onSdrPcm(rate, samples)', s)
        self.assertIn('collectAfterMs = System.currentTimeMillis() + 1_000', s)
        self.assertIn('System.currentTimeMillis() >= collectAfterMs', s)

    def test_js8_is_decoded_separately_from_ft8(self):
        s = SOURCE.read_text()
        slot = s.split('private fun decodeSlot(pcm: ShortArray)')[1].split('private fun decodeJs8Slot')[0]
        self.assertIn('slotMode != "FT8"', slot)
        self.assertNotIn('Js8Bridge', slot)
        js8 = s.split('private fun decodeJs8Slot')[1].split('private fun askMic')[0]
        self.assertIn('Js8Bridge.decodeWav', js8)
        self.assertIn('js8Speed = slot.speed', js8)
        self.assertIn('for (collector in js8Collectors) feedJs8(collector, twelve)', s)
        self.assertNotIn('pickJs8Speed', s)
        self.assertNotIn('JS8 speed', s)
        receive = s.split('private fun ReceiveTab()')[1].split('private fun DecodeList')[0]
        self.assertIn('mode == "JS8"', receive)
        self.assertNotIn('JS8 decoder unavailable', s)

    def test_live_sdr_resampling_preserves_phase_across_packets(self):
        s = SOURCE.read_text()
        live = s.split('private fun onSdrPcm')[1].split('private fun pushSdrWaterfall')[0]
        self.assertIn('decodeResampler.push(pcm)', live)
        self.assertIn('waterfallResampler.push(pcm)', live)
        self.assertNotIn('resampleShorts(pcm, rate, 12_000)', live)
        self.assertIn('decodeResampler = StreamingPcmResampler(rate, 12_000)', s)

    def test_log_is_confirmed_without_manufactured_date(self):
        s = SOURCE.read_text()
        log = s.split('private fun logSelectedDecode')[1].split('private fun stopAll')[0]
        self.assertNotIn('utcDateNow()', log)
        self.assertNotIn('selected.band ?: band', log)
        self.assertIn('selectedHeard = null', log)
        self.assertIn('Confirm completed QSO', s)
        self.assertIn('Search saved ADIF', s)
        self.assertIn('Search history', s)

if __name__ == '__main__':
    unittest.main()
