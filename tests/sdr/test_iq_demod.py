# SPDX-License-Identifier: GPL-3.0-or-later
import subprocess
import tempfile
import unittest
from pathlib import Path

import numpy as np

SDR = Path(__file__).resolve().parents[2] / "app/src/main/cpp/sdr"
RATE = 1536000
TUNE = 200000


class TestDemod(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.cli = Path(tmp.name) / "demod_cli"
        subprocess.run(["cc", "-std=c99", "-O2", "-I", SDR, SDR / "iq_demod.c",
                        Path(__file__).with_name("demod_cli.c"), "-lm", "-o", cls.cli],
                       check=True)
        cls.t = 2 * np.pi * np.arange(2 * RATE) / RATE

    def measure(self, mode, expected, offset=0, bw=0, pitch=0, deviation=0):
        phase = (TUNE + offset) * self.t
        if deviation:
            phase += deviation / expected * np.sin(expected * self.t)
        iq = 0.3 * np.exp(1j * phase)
        if mode == 2:
            iq *= 1 + 0.5 * np.cos(1000 * self.t)
        args = [RATE, mode, bw, pitch, TUNE]
        result = subprocess.run([self.cli, *map(str, args)], check=True,
                                input=iq.astype(np.complex64).tobytes(), stdout=subprocess.PIPE)
        pcm = np.frombuffer(result.stdout, np.int16)
        self.assertEqual(len(pcm), 96000)
        audio = pcm[-48000:].astype(float)
        rms = np.sqrt(np.mean(audio ** 2))
        if expected:
            self.assertGreater(rms, 100)
            self.assertAlmostEqual(np.argmax(abs(np.fft.rfft(audio))), expected, delta=2)
        return rms

    def test_usb(self):
        self.assertLessEqual(self.measure(0, None, -1000), self.measure(0, 1000, 1000) * 10**-1.5)

    def test_lsb(self):
        self.assertLessEqual(self.measure(1, None, 1000), self.measure(1, 1000, -1000) * 10**-1.5)

    def test_am(self):
        self.measure(2, 1000)

    def test_nfm(self):
        self.measure(3, 1000, deviation=2500)

    def test_wfm(self):
        low = self.measure(4, 1000, deviation=75000)
        high = self.measure(4, 10000, deviation=75000)
        self.assertTrue(10 <= 20 * np.log10(low / high) <= 17)

    def test_cw(self):
        ref = self.measure(5, 600)
        self.measure(5, 800, pitch=800)
        self.assertLessEqual(self.measure(5, None, 600, bw=500), ref * 10**-1.5)


if __name__ == "__main__":
    unittest.main()
