# SPDX-License-Identifier: GPL-3.0-or-later
import subprocess
import tempfile
import unittest
from pathlib import Path

import numpy as np

SDR = Path(__file__).resolve().parents[2] / "app/src/main/cpp/sdr"
SHIFT = 200000
DDC, USB, NFM, WFM = -1, 0, 3, 4


def rms(x):
    return np.sqrt(np.mean(np.abs(x) ** 2))


class TestAlias(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.path = Path(tmp.name)
        for name, flags in [('ddc', ['-DDDC']), ('demod', [])]:
            subprocess.run(['cc', '-std=c99', '-O2', *flags, '-I', SDR,
                            Path(__file__).with_name('alias_cli.c'), SDR / 'iq_correct.c',
                            '-lm', '-o', cls.path / name], check=True)

    def convert(self, rate, mode, x, flags=0):
        cmd = [self.path / ('ddc' if mode < 0 else 'demod'), str(rate), str(mode), str(flags)]
        data = subprocess.check_output(cmd, input=x.astype(np.complex64).tobytes())
        self.assertEqual(len(data), len(x) * 8 if mode == -2 else
                         4 * len(x) // (rate // (12000 if mode == DDC else 48000)))
        return np.frombuffer(data, np.complex64 if mode == -2 else np.float32)

    def sweep(self, mode):
        # Final complex rate, passband probes and out-of-channel edges.
        final, probes, edges = {
            DDC: (12000, (500, 2500, 5500), (-500, -100, 6000, 6100)),
            USB: (48000, (500, 2500), (-500, -100, 3000)),
            NFM: (48000, (-2500, 1000, 5500), (-8000, 8000)),
            WFM: (384000, (-10000, 1000, 5500), (-110000, 110000, 193000)),
        }[mode]
        for rate in (1536000, 3072000):
            t = np.arange(rate // 20) * (2j * np.pi / rate)
            carrier = np.exp(SHIFT * t)

            def level(offset, reference=False):
                x = 0.9 * np.exp((SHIFT + offset) * t)
                if mode in (NFM, WFM):
                    # A discriminator ignores amplitude. Keep a wanted carrier
                    # for quieting during blocker tests, use FM as the reference.
                    if reference:
                        x *= np.exp((1.5j if mode == NFM else 50j) * np.sin(1000 * t.imag))
                    else:
                        x += 0.5 * carrier
                y = self.convert(rate, mode, x)
                # Discard 30 ms for the full FIR transient and fade.
                return rms(y[3*len(y)//5:])

            ref = level(0 if mode in (NFM, WFM) else 1500, True)
            self.assertGreater(ref, 1000)
            fs = final
            offsets = {-2 * SHIFT - 1500, -SHIFT, *edges}
            # Signed multiples at each halving, including mixed folds.
            while fs <= rate // 2:
                for k in (-3, -1, 1, 3):
                    for a in probes:
                        offsets.add((k*fs + a + SHIFT + rate//2) % rate - rate//2 - SHIFT)
                fs *= 2
            worst, at = max((level(f), f) for f in sorted(offsets))
            db = 20 * np.log10(ref / worst)
            print(f'{mode=} {rate=} {len(offsets)} blockers, worst {db:.1f} dB at {at} Hz')
            self.assertGreaterEqual(db, 80)

    def test_ddc(self):
        self.sweep(DDC)

    def test_usb(self):
        self.sweep(USB)

    def test_nfm(self):
        self.sweep(NFM)

    def test_wfm(self):
        self.sweep(WFM)

    def test_image(self):
        rate = 1536000
        phase = -2*np.pi*(SHIFT + 1500)*np.arange(rate//2)/rate
        x = 0.8*(np.cos(phase) + 1j*10**0.05*np.sin(phase + np.deg2rad(3)))
        raw, fixed = [rms(self.convert(rate, DDC, x, flags)[-1200:]) for flags in (0, 3)]
        self.assertGreater(raw, 100)
        db = 20*np.log10(raw / fixed)
        print(f'Mirror improvement {db:.1f} dB')
        self.assertGreaterEqual(db, 40)

    def test_dc(self):
        x = np.full(1536000//4, 0.05 + 0.05j)
        y = self.convert(1536000, -2, x, 1)
        print(f'DC residual {max(abs(y[-1000:])):.3g}')
        self.assertLess(max(abs(y[-1000:])), 1e-6)


class TestMiri(unittest.TestCase):
    def test_null_receiver(self):
        from ctypes.util import find_library
        usb = find_library('usb-1.0')
        if not usb or not usb.startswith('libusb-1.0.so'):
            self.skipTest('Linux libusb runtime unavailable')
        vendor = Path(__file__).resolve().parents[2] / 'third_party'
        miri = vendor / 'libmirisdr-6'
        with tempfile.TemporaryDirectory() as tmp:
            cli = Path(tmp) / 'miri'
            subprocess.run(['cc', '-std=gnu11', '-O1', '-I', SDR, '-I', miri / 'include',
                            '-I', vendor / 'libusb/libusb', Path(__file__).with_name('miri_cli.c'),
                            miri / 'src/libmirisdr.c', '-lm', '-pthread', '-l:' + usb,
                            '-o', cli], check=True)
            subprocess.run([cli], check=True, cwd=tmp)
