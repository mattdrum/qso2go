#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Real CW host tests. Run python3 tests/skimmer/test_real.py."""
import json
from pathlib import Path
import subprocess
import unittest

from build_host import build
from cwpsk import cer

FIXTURES = Path(__file__).resolve().parents[2] / "fixtures/regression/cwreal"


class RealSkimTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        _, cls.cli = build()
        cls.files = json.loads((FIXTURES / "ground_truth.json").read_text())["files"]

    def decode(self, name):
        signals = self.files[name]["signals"]
        refs = {s["pitch_hz"]: cer.normalise(s["fldigi"], "CW") for s in signals}
        result = json.loads(subprocess.check_output([self.cli, FIXTURES / name, "8", "30"]))
        channels = sorted(result["channels"], key=lambda c: c["spawn"])
        print(f"\n{name} ({len(channels)} channels)")
        print("Ref Hz  Channel Hz        Chars     CER  Precision error  Callsigns")
        return channels, refs

    def check_signal(self, channels, refs, hz, min_chars, max_precision_error,
                     max_cer=None, callsign=None, pitch_tolerance=15):
        with self.subTest(hz=hz):
            matches = [c for c in channels if abs(c["pitch"] - hz) <= 15]
            self.assertTrue(matches, channels)
            text = cer.normalise(" ".join(c["text"] for c in matches), "CW")
            ref = refs[hz]
            score = cer.cer(text, ref)
            # Weak signals can leave noise in the reference outside the decoded interval.
            error = cer._distance(text, ref, True) / len(text) if text else float("inf")
            pitches = ", ".join(f"{c['pitch']:.2f}" for c in matches)
            found = " ".join(call for call in ("W0EAS", "N3AD", "F5PL") if call in text)
            print(f"{hz:6}  {pitches:16}  {len(text):5}  {score:6.4f}  {error:15.4f}  {found or '-'}")
            self.assertLessEqual(min(abs(c["pitch"] - hz) for c in matches), pitch_tolerance)
            self.assertGreaterEqual(len(text), min_chars, text)
            if max_cer is not None:
                self.assertLessEqual(score, max_cer, text)
            self.assertLessEqual(error, max_precision_error, text)
            if callsign:
                self.assertIn(callsign, text)

    def test_kb5avy(self):
        channels, refs = self.decode("kiwi_kb5avy_40m_7027p5_20-80s.wav")
        self.check_signal(channels, refs, 1969, 60, .38, max_cer=.46,
                          callsign="W0EAS", pitch_tolerance=8)

    def test_m9psy(self):
        channels, refs = self.decode("kiwi_m9psy_40m_7036p4_75-185s.wav")
        self.check_signal(channels, refs, 504, 120, .48, max_cer=.60, callsign="N3AD")
        self.check_signal(channels, refs, 410, 20, .25, callsign="F5PL")
        self.check_signal(channels, refs, 2507, 15, .35)
        self.assertFalse([c for c in channels if 2050 <= c["pitch"] <= 2150])
        self.assertLessEqual(len(channels), 4, channels)

    def test_wav_size(self):
        total = sum(path.stat().st_size for path in FIXTURES.glob("*.wav"))
        print(f"\nWAV bytes  Limit\n{total:9}  < 5,000,000")
        self.assertLess(total, 5_000_000)


if __name__ == "__main__":
    unittest.main(verbosity=2)
