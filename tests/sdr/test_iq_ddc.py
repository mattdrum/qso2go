# SPDX-License-Identifier: GPL-3.0-or-later
import re
import subprocess
import sys
import tempfile
import unittest
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
SDR = ROOT / "app/src/main/cpp/sdr"


def read_pcm(path):
    with wave.open(str(path), "rb") as wav:
        if wav.getparams()[:3] != (1, 2, 12000):
            raise ValueError(f"Unexpected WAV format: {wav.getparams()}")
        return np.frombuffer(wav.readframes(wav.getnframes()), "<i2").astype(float)


def rms(x):
    return np.sqrt(np.mean(x ** 2))


class TestDdc(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        directory = tempfile.TemporaryDirectory()
        cls.addClassCleanup(directory.cleanup)
        cls.tmp = Path(directory.name)
        cls.cli = cls.tmp / "ddc_cli"
        subprocess.run(["cc", "-std=c99", "-O2", "-I", SDR, SDR / "iq_ddc.c",
                        Path(__file__).with_name("ddc_cli.c"), "-lm", "-o", cls.cli],
                       check=True)

    def convert(self, iq, rate, shift, agc):
        src, dst = self.tmp / "in.cf32", self.tmp / "out.wav"
        iq.astype(np.complex64, copy=False).tofile(src)
        subprocess.run([self.cli, str(rate), str(shift), str(agc), src, dst], check=True)
        return dst

    def tone(self, offset):
        rate = 1536000
        iq = 0.3 * np.exp((2j * np.pi * (200000 + offset) / rate) * np.arange(rate * 2))
        audio = read_pcm(self.convert(iq, rate, 200000, 0))
        self.assertEqual(len(audio), 24000)
        return audio[-12000:]

    def test_upper_sideband(self):
        audio = self.tone(1500)
        spectrum = np.abs(np.fft.rfft(audio * np.hanning(len(audio))))
        self.assertAlmostEqual(np.argmax(spectrum), 1500, delta=3)
        self.assertAlmostEqual(rms(audio), 0.3 * 32767 * 0.25 / np.sqrt(2), delta=50)

    def test_rejection(self):
        reference = rms(self.tone(1500))
        for offset, db in [(-1500, 40), (9000, 50), (-30000, 50)]:
            with self.subTest(offset=offset):
                self.assertLessEqual(rms(self.tone(offset)), reference * 10 ** (-db / 20))

    def test_invalid_rate(self):
        subprocess.run([self.cli, "--check-rate", "1000000"], check=True)

    def test_ft8(self):
        sys.path.insert(0, str(ROOT / "tests/ft8"))
        try:
            from build_host import build
        except ImportError as exc:
            self.skipTest(str(exc))
        finally:
            sys.path.pop(0)
        try:
            _, cli = build()
        except (OSError, subprocess.CalledProcessError) as exc:
            self.skipTest(f"FT8 host build unavailable: {exc}")

        def decode(path):
            result = subprocess.run([cli, "16384", path], check=True, capture_output=True,
                                    text=True, timeout=120)
            block = re.search(r"^### [^\n]+ (-?\d+)\n(.*?)\nDT \S+ \d+$",
                              result.stdout, re.MULTILINE | re.DOTALL)
            self.assertIsNotNone(block, result.stdout)
            messages = {re.sub(r"(?: (?:a[1-9]|\?))+$", "", " ".join(line.split()))
                        for line in block[2].splitlines()} - {"", "no decode"}
            self.assertEqual(len(messages), int(block[1]))
            return messages

        original = ROOT / "app/src/main/assets/ft8-k1abc-w9xyz.wav"
        expected = decode(original)
        self.assertTrue(expected)
        pcm = read_pcm(original) / 32768
        # Keep only positive frequencies and pad with zero bins for interpolation.
        spectrum = np.fft.rfft(pcm)
        spectrum[1:-1] *= 2
        iq = np.fft.ifft(spectrum, n=len(pcm) * 16) * 16
        iq *= np.exp((2j * np.pi * 40000 / 192000) * np.arange(len(iq)))
        rng = np.random.default_rng(42)
        iq += 1e-5 * (rng.normal(size=len(iq)) + 1j * rng.normal(size=len(iq)))
        recovered = decode(self.convert(iq, 192000, 40000, 1))
        self.assertTrue(expected <= recovered, f"Missing {expected - recovered}")


if __name__ == "__main__":
    unittest.main()
