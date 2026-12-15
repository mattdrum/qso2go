#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Standalone host tests. Run python3 tests/skimmer/test_skimmer.py."""
import ctypes as ct
import json
from pathlib import Path
import subprocess
import tempfile
import time
import unittest

import numpy as np

from build_host import build
from cwpsk import cer, synth

FIXTURES = Path(__file__).resolve().parents[2] / "fixtures/regression"
# pitch, WPM, SNR in 2500 Hz, start delay, message
STATIONS = [
    (420, 12, 22, 0, "CQ CQ DE K4MBD K4MBD K"),
    (610, 16, 17, .4, "TU 73 DE W1AW W1AW TNX 73 K"),
    (905, 20, 12, .9, "QRL? DE N4XYZ N4XYZ CQ CQ DE N4XYZ K"),
    (1380, 25, 20, 1.2, "CQ TEST CQ TEST DE W5ABC W5ABC 599 TN TU"),
    (2150, 30, 15, 1.7, "UR RST 579 579 QTH BOSTON MA DE K1ZZ K1ZZ 73 TU"),
]


def mix(stations, sr=8000, seconds=0, carrier=None):
    tracks = []
    end = round(seconds * sr)
    for hz, wpm, db, delay, message in stations:
        clean = synth.make_cw(message, wpm, hz, sample_rate=sr, seed=hz, signal_only=True)
        start = round(delay*sr)
        tracks.append((start, clean * 10**(db/20)))
        if not seconds:
            end = max(end, start + len(clean))
    audio = np.random.default_rng(87).normal(0, np.sqrt(.5*sr/5000), end)
    for start, samples in tracks:
        part = audio[start:start+len(samples)]
        part += samples[:len(part)]
    if carrier:
        hz, delay = carrier
        t = np.arange(end)/sr
        audio += 10*np.sin(2*np.pi*hz*t)*(t >= delay)
    return np.rint(audio * (31000 / np.max(np.abs(audio)))).astype("<i2")


def group(pitches):
    return [(hz, 20, 24 - i*2, 0, "CQ DE W1AW K " * 12) for i, hz in enumerate(pitches)]


class SkimTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        library, cls.cli = build()
        cls.lib = ct.CDLL(str(library))
        cls.temp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.temp.cleanup)

    def decode(self, audio, sr=8000, maximum=8, timeout=30):
        if isinstance(audio, Path):
            path = audio
        else:
            path = Path(self.temp.name) / "input.wav"
            synth.write_wav(path, audio, sr)
        return json.loads(subprocess.check_output([self.cli, path, str(maximum), str(timeout)]))

    def test_mix(self):
        rows = sorted(self.decode(mix(STATIONS, carrier=(1750, 0)))["channels"],
                      key=lambda c: c["pitch"])
        self.assertEqual(len(rows), 5, rows)
        print("Hz  error Hz  WPM  decoder dB  CER")
        for (hz, wpm, db, _, ref), row in zip(STATIONS, rows):
            with self.subTest(hz=hz):
                error = row["pitch"] - hz
                text = cer.normalise(row["text"], "CW")
                score = cer.cer_semiglobal(text, ref)
                print(f"{hz:4} {error:+7.2f} {row['wpm']:6.2f} {row['snr']:7.2f} {score:8.4f}")
                self.assertLess(abs(error), 10)
                self.assertLess(abs(row["wpm"]-wpm), 3)
                # Allow a few keying errors, but a short substring cannot pass.
                self.assertGreaterEqual(len(text), .9*len(ref), text)
                self.assertLessEqual(score, .15, text)

    def test_release(self):
        for timeout in (15, 30):
            with self.subTest(timeout=timeout):
                first = (700, 20, 18, 0, "CQ DE W1AW")
                stop = len(synth.make_cw(first[-1]))/8000 - .75
                later = stop + timeout + 4
                second = (1400, 20, 18, later, "CQ DE K4MBD")
                result = self.decode(mix([first, second]), maximum=1, timeout=timeout)
                a, b = result["channels"]
                self.assertAlmostEqual(a["idle"], stop+3, delta=1)
                self.assertAlmostEqual(a["freed"], stop+timeout, delta=1)
                self.assertEqual(a["state"], 1)
                self.assertGreater(b["spawn"], later)
                self.assertNotEqual(a["id"], b["id"])
                self.assertAlmostEqual(b["pitch"], 1400, delta=10)
                self.assertIn("K4MBD", b["text"])

    def test_resume(self):
        stations = [(700, 20, 18, 0, "CQ DE W1AW"), (700, 20, 18, 16, "TU 73 DE W1AW")]
        row, = self.decode(mix(stations))["channels"]
        self.assertGreater(row["idle"], 0)
        self.assertEqual(row["state"], 0)
        self.assertEqual(cer.normalise(row["text"], "CW"), "CQ DE W1AW TU 73 DE W1AW")

    def test_clean_sidebands(self):
        # With no noise, coherent sidebands from shaped keying edges
        # can become local maxima hundreds of Hz from the actual station.
        audio = synth.make_cw("CQ DE W1AW W1AW K", signal_only=True)
        row, = self.decode(np.rint(audio * 28000))["channels"]
        self.assertAlmostEqual(row["pitch"], 700, delta=5)
        self.assertEqual(row["text"].strip(), "CQ DE W1AW W1AW K")

    def test_steady(self):
        audio = mix([], seconds=12, carrier=(700, 0))
        self.assertFalse(self.decode(audio)["channels"])
        audio = mix([(700, 20, 20, 0, "CQ DE W1AW")], seconds=27, carrier=(700, 7))
        row, = self.decode(audio, timeout=15)["channels"]
        self.assertGreater(row["idle"], 7)
        self.assertLess(row["idle"], 12)
        self.assertAlmostEqual(row["freed"], 22, delta=3)

    def test_capacity(self):
        pitches = [420, 650, 920, 1250, 1500, 2100]
        result = self.decode(mix(group(pitches), seconds=9), maximum=4)
        self.assertLessEqual(max(n for _, n in result["counts"]), 4)
        self.assertEqual(sorted(round(c["pitch"]) for c in result["channels"]), pitches[:4])

    def test_runtime_limits_and_drain(self):
        lib = self.lib
        handle, integer, real = ct.c_void_p, ct.c_int, ct.c_double

        class Info(ct.Structure):
            _fields_ = [("id", integer), ("pitch", real), ("rate", real), ("snr", real),
                        ("state", integer), ("last", real), ("age", real), ("unit", ct.c_char_p)]

        lib.q2g_skim_create.argtypes = [integer, integer, integer, real]
        lib.q2g_skim_create.restype = handle
        lib.q2g_skim_destroy.argtypes = [handle]
        lib.q2g_skim_destroy.restype = None
        lib.q2g_skim_set_max_channels.argtypes = [handle, integer]
        lib.q2g_skim_set_max_channels.restype = None
        lib.q2g_skim_set_silence_timeout.argtypes = [handle, real]
        lib.q2g_skim_set_silence_timeout.restype = None
        lib.q2g_skim_process.argtypes = [handle, handle, integer]
        lib.q2g_skim_channel_count.argtypes = [handle]
        lib.q2g_skim_channel_info.argtypes = [handle, integer, ct.POINTER(Info)]
        lib.q2g_skim_drain_text.argtypes = [handle, integer, ct.c_char_p, integer]
        self.assertFalse(lib.q2g_skim_create(99, 8000, 4, 30))
        self.assertFalse(lib.q2g_skim_create(0, 7999, 4, 30))
        h = lib.q2g_skim_create(0, 8000, 2, 30)
        self.assertTrue(h)
        self.addCleanup(lib.q2g_skim_destroy, h)

        def feed(audio):
            return lib.q2g_skim_process(h, audio.ctypes.data, len(audio))

        audio = mix(group([420, 650, 920, 1250]), seconds=10)
        self.assertEqual(feed(audio[:32000]), 2)
        lib.q2g_skim_set_max_channels(h, 4)
        self.assertEqual(feed(audio[32000:]), 4)
        lib.q2g_skim_set_max_channels(h, 1)
        self.assertEqual(lib.q2g_skim_channel_count(h), 1)
        info = Info()
        self.assertTrue(lib.q2g_skim_channel_info(h, 0, ct.byref(info)))
        self.assertEqual(info.unit, b"WPM")
        self.assertAlmostEqual(info.pitch, 420, delta=5)
        self.assertGreater(info.age, 8)
        self.assertGreater(info.last, 9)
        lib.q2g_skim_set_silence_timeout(h, 15)
        self.assertEqual(feed(np.zeros(16*8000, dtype="<i2")), 0)
        buf = ct.create_string_buffer(512)
        self.assertGreater(lib.q2g_skim_drain_text(h, info.id, buf, len(buf)), 0)
        self.assertIn(b"CQ", buf.value)
        self.assertEqual(lib.q2g_skim_drain_text(h, info.id, buf, len(buf)), 0)

    def test_rates(self):
        for sr in (12000, 48000):
            with self.subTest(sr=sr):
                audio = mix([(800, 20, 14, 0, "CQ DE W1AW")], sr)
                row, = self.decode(audio, sr)["channels"]
                self.assertAlmostEqual(row["pitch"], 800, delta=10)
                self.assertEqual(row["text"].strip(), "CQ DE W1AW")

    def test_spacing(self):
        for gap in (20, 60):
            with self.subTest(gap=gap):
                stations = [(700, 18, 18, 0, "CQ DE K4MBD K"), (700+gap, 24, 16, .3, "TU 73 DE W1AW")]
                rows = self.decode(mix(stations))["channels"]
                # The 20 Hz pair merges. Even at 60 Hz the independent
                # receive filters overlap, so test separation, not CER.
                print(gap, "Hz spacing", [c["pitch"] for c in rows])
                self.assertEqual(len(rows), 1 if gap == 20 else 2)
                if gap == 60:
                    for hz, row in zip([700, 760], sorted(rows, key=lambda c: c["pitch"])):
                        self.assertAlmostEqual(row["pitch"], hz, delta=10)

    def test_digital(self):
        for mode in ("ft8", "js8", "ft4"):
            paths = sorted(FIXTURES.glob(mode+"_*.wav"))
            self.assertTrue(paths)
            for path in paths:
                with self.subTest(wav=path.name):
                    rows = self.decode(path)["channels"]
                    print(path.name, len(rows), "channels", sum(len(c["text"]) for c in rows), "chars")
                    self.assertFalse(rows, rows)

    def test_existing(self):
        base = FIXTURES/"cwpsk"
        for name, case in json.loads((base/"ground_truth.json").read_text())["fixtures"].items():
            with self.subTest(wav=name):
                rows = self.decode(base/(name+".wav"))["channels"]
                if case["mode"] != "CW":
                    self.assertFalse(rows)
                    continue
                row, = rows
                self.assertAlmostEqual(row["pitch"], case["carrier_hz"], delta=10)
                score = cer.cer(cer.normalise(row["text"], "CW"), case["text"])
                print(name, "CER", score)
                self.assertLessEqual(score, .12 if "hand" in name else .05, row)

    def test_performance(self):
        audio = mix(group(range(300, 2700, 200)), seconds=60)
        start = time.perf_counter()
        result = self.decode(audio, maximum=12)
        elapsed = time.perf_counter()-start
        print(f"60 s in {elapsed:.3f} s, {60/elapsed:.1f}x real time")
        self.assertEqual(len(result["channels"]), 12)
        self.assertTrue(all(count == 12 for t, count in result["counts"] if t >= 3))
        self.assertLess(elapsed, 10)


if __name__ == "__main__":
    unittest.main(verbosity=2)
