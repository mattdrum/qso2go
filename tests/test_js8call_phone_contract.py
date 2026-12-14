from pathlib import Path
import unittest
ROOT = Path(__file__).resolve().parents[1]
# UI code is split across MainActivity.kt, screen files and strings.xml; check them together.
SOURCE = '\n'.join(p.read_text() for p in sorted((ROOT / 'app/src/main/java/com/drummonds/qso2go').glob('*.kt'))) + (ROOT / 'app/src/main/res/values/strings.xml').read_text()
NATIVE = (ROOT / 'app/src/main/cpp/js8call_decode.cpp').read_text()

class Js8SourceLabelTest(unittest.TestCase):
    def test_sdr_source_has_no_ft8_bridge_label_when_js8(self):
        self.assertNotIn('sourceLabel = "SDR · bridge, not WSJT-X"', SOURCE)
        self.assertNotIn('sourceLabel = "SDR ${listing.place} · bridge, not WSJT-X"', SOURCE)

    def test_phone_fixture_checks_readable_directed_message(self):
        self.assertIn('js8call-directed-allcall-73.wav', SOURCE)
        self.assertIn('KN4CRD: @ALLCALL 73', SOURCE)

    def test_js8_text_used_for_selection_and_logging(self):
        self.assertIn('Text(displayHeardCall(item.callsign, item.mode), Modifier.weight(1f)', SOURCE)
        self.assertNotIn('JS8 frame and callsign are unverified.', SOURCE)
        self.assertNotIn('JS8 frame (unverified)', SOURCE)
        self.assertNotIn('JS8 frames are unverified', SOURCE)
        self.assertIn('stringResource(R.string.confirm_contact, displayHeardCall(item.callsign, item.mode), item.band.orEmpty(), item.mode.orEmpty(), item.dialMhz.orEmpty())', SOURCE)
        self.assertIn('<string name="confirm_contact">%1$s · %2$s · %3$s · %4$s MHz</string>', SOURCE)
        self.assertIn('Log.i("QSO2Go", "JS8Call ${slot.speed}: ${displayJs8DecodeResult(text)}")', SOURCE)

        self.assertIn('Contact date UTC · YYYYMMDD', SOURCE)
        self.assertIn('Contact time UTC · HH:mm:ss', SOURCE)
        self.assertIn('Confirmed contact grid · optional', SOURCE)
        self.assertIn('logSelectedDecode(date, time, normalizedGrid)', SOURCE)
        self.assertIn('JS8Call synthetic fixture PASS (diagnostic, not RF)', SOURCE)

        self.assertIn('Legacy entries may contain decode-derived UTC time/grid', SOURCE)
        self.assertIn('records.any { !hasAdifManualUtcMarker(it) }', SOURCE)
        self.assertIn('hasAdifManualUtcMarker(record)', SOURCE)

        self.assertIn('val records = splitAdifRecords(savedAdif)', SOURCE)
        self.assertNotIn('savedAdif.split("<EOR>")', SOURCE)

    def test_decode_uses_its_own_input_buffer(self):
        self.assertIn('auto data = std::make_unique<struct dec_data>();', NATIVE)
        self.assertIn('(*decoder)(*data, 0, window,', NATIVE)
        self.assertNotIn('std::memset(&dec_data, 0, sizeof dec_data);', NATIVE)

if __name__ == '__main__': unittest.main()
