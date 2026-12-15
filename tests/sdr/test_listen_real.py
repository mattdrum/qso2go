# SPDX-License-Identifier: GPL-3.0-or-later
"""Real-data tests of the native USB SDR demod (cpp/sdr/iq_demod.c) through its host CLI.

Skipped when the recordings are absent (they are not in the repository; sources, licences and sha256 are in
app/src/test/resources/listen/README.md). Directory: env QSO2GO_LISTEN_REAL_DIR, default /workspace/listen-real-data.

1. KiwiSDR pairs (HF): raw IQ (12 kHz, mode iq) and the audio the SAME receiver produced with its own demodulator at the same time.
   The IQ is upsampled to 24 kHz (the native demod needs >= 24 kHz), demodulated by iq_demod.c and compared with the Kiwi audio by
   AGC-independent, phase-independent features (log band energies per 40 ms frame) at the best capture lag.
2. Public RTL-SDR recordings (IQEngine): wideband FM broadcast (WFM, checked against an independent numpy/scipy FM receiver)
   and NOAA-18 APT (NFM, the 2400 Hz sub-carrier and the 2 lines/s rhythm must come out of the demod).
"""
import os
import subprocess
import tempfile
import unittest
import wave
from pathlib import Path

import numpy as np

SDR = Path(__file__).resolve().parents[2] / "app/src/main/cpp/sdr"
DATA = Path(os.environ.get("QSO2GO_LISTEN_REAL_DIR", "/workspace/listen-real-data"))
USB, LSB, AM, NFM, WFM, CW = range(6)


def read_wav(path, channels):
    with wave.open(str(path)) as w:
        assert w.getnchannels() == channels and w.getsampwidth() == 2
        x = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(np.float64) / 32768
        return w.getframerate(), (x.reshape(-1, 2) if channels == 2 else x)


def upsample2(z):
    n = np.arange(-64, 65)
    h = np.sinc(n / 2.0) / 2.0 * np.hamming(len(n))  # low-pass at fs/4 of the 2x rate, gain 1 after zero stuffing x2
    up = np.zeros(2 * len(z), np.complex128)
    up[::2] = z
    return np.convolve(up, 2 * h, mode="same")


def band_features(x, rate, centres=None, frame_s=0.04):
    centres = np.arange(350.0, 2600.0, 150.0) if centres is None else centres
    n = int(rate * frame_s)
    frames = len(x) // n
    win = np.hanning(n)
    spec = np.abs(np.fft.rfft(x[:frames * n].reshape(frames, n) * win, axis=1)) ** 2
    freqs = np.fft.rfftfreq(n, 1 / rate)
    cols = []
    for c in centres:
        sel = (freqs >= c - 37.5) & (freqs < c + 37.5)
        cols.append(np.log(spec[:, sel].sum(1) + 1e-9))
    f = np.array(cols).T
    f -= f.mean(1, keepdims=True)
    return f / (np.linalg.norm(f, axis=1, keepdims=True) + 1e-12)


def similarity(a, b, lag):
    i0 = max(0, -lag)
    i1 = min(len(a), len(b) - lag)
    if i1 - i0 < 100:
        return -1.0
    return float(np.mean(np.sum(a[i0:i1] * b[i0 + lag:i1 + lag], axis=1)))


class Native(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.cli = Path(tmp.name) / "demod_cli"
        subprocess.run(["cc", "-std=c99", "-O2", "-I", SDR, SDR / "iq_demod.c",
                        Path(__file__).with_name("demod_cli.c"), "-lm", "-o", cls.cli], check=True)

    def demod(self, iq, rate, mode, bw, pitch, tune):
        out = subprocess.run([self.cli, str(rate), str(mode), str(bw), str(pitch), str(tune)], check=True,
                             input=np.asarray(iq, np.complex64).tobytes(), stdout=subprocess.PIPE).stdout
        return np.frombuffer(out, np.int16).astype(np.float64) / 32768


class KiwiPairs(Native):
    def compare(self, tag, kiwi_mode, mode, bw, pitch, tune, centres=None):
        iq_file, ref_file = DATA / f"{tag}_iq.wav", DATA / f"{tag}_{kiwi_mode}.wav"
        if not (iq_file.exists() and ref_file.exists()):
            self.skipTest(f"{tag} capture not present")
        _, iq = read_wav(iq_file, 2)
        _, ref = read_wav(ref_file, 1)
        ours = self.demod(upsample2(iq[:, 0] + 1j * iq[:, 1]), 24000, mode, bw, pitch, tune)
        fa = band_features(ours, 48000, centres)
        fb = band_features(ref, 12000, centres)
        scores = {lag: similarity(fa, fb, lag) for lag in range(-900, 901)}
        best_lag = max(scores, key=scores.get)
        chance = max(v for k, v in scores.items() if abs(k - best_lag) > 40)
        refined = scores[best_lag]
        for off in range(-480, 481, 120):  # sub-frame: shift ours by whole 48 kHz samples
            shift = best_lag * 1920 + off * 4 // 4  # ours sample j pairs with reference sample (j / 4 + shift / 4)
            a0 = max(0, -shift)
            seg = ours[a0:]
            b0 = max(0, shift) // 4
            n = min(len(seg) // 4, len(ref) - b0)
            if n < 200 * 480:
                continue
            refined = max(refined, similarity(band_features(seg[:n * 4], 48000, centres), band_features(ref[b0:b0 + n], 12000, centres), 0))
        print(f"REAL native {tag} ({kiwi_mode}): score {refined:.3f} lag {best_lag} frames, chance {chance:.3f}")
        return refined, chance

    def check(self, tag, kiwi_mode, mode, bw, pitch, tune, floor, centres=None):
        score, chance = self.compare(tag, kiwi_mode, mode, bw, pitch, tune, centres)
        self.assertGreater(score, floor)
        self.assertGreater(score - chance, 0.25)

    def test_lsb(self):
        for tag in ("lsb3600", "lsb3650"):
            self.check(tag, "lsb", LSB, 2700, 0, 0, 0.85)

    def test_usb(self):
        self.check("usb7130", "usb", USB, 2700, 0, 0, 0.85)

    def test_am(self):
        self.check("am1296", "am", AM, 8000, 0, 0, 0.8)

    def test_cw_band_matches_kiwi_cw(self):
        # Kiwi cw is a 350..850 Hz passband relative to the dial: a carrier 600 Hz above the centre must come out at the 600 Hz pitch.
        centres = np.arange(370.0, 840.0, 28.0)
        for tag in ("cw3530", "cw7030", "cwibD14100"):
            self.check(tag, "cw", CW, 500, 600, 600, 0.8, centres)


class PublicRtl(Native):
    def load(self, name):
        path = DATA / "usb-iq" / name
        if not path.exists():
            self.skipTest(f"{name} not present (see tests/sdr/prepare_real_iq.py)")
        return np.fromfile(path, np.complex64)

    def test_wfm_broadcast_matches_independent_receiver(self):
        x = self.load("fm_france_768k.cf32")[:768000 * 4]
        rate = 768000
        # strongest broadcast carrier: centre of the occupied band, found from the FM-demodulated mean frequency
        spec = np.abs(np.fft.fftshift(np.fft.fft(x[:2 ** 18] * np.hanning(2 ** 18)))) ** 2
        freqs = np.fft.fftshift(np.fft.fftfreq(2 ** 18, 1 / rate))
        band = np.abs(freqs) < 120000
        k = int(5000 / (rate / 2 ** 18))
        smooth = np.convolve(spec, np.ones(k) / k, "same")
        tune = float(freqs[band][np.argmax(smooth[band])])
        ours = self.demod(x, rate, WFM, 180000, 0, tune)
        # independent reference: mix, 80 kHz low-pass, discriminator, 75 us de-emphasis, 15 kHz low-pass, decimate by 16
        from scipy.signal import firwin, lfilter, resample_poly
        t = np.arange(len(x))
        y = x * np.exp(-2j * np.pi * tune * t / rate)
        y = np.convolve(y, firwin(255, 90000, fs=rate), mode="same")
        d = np.angle(y[1:] * np.conj(y[:-1]))
        a = 1 - np.exp(-1 / (rate * 75e-6))
        d = lfilter([a], [1, a - 1], d)
        ref = resample_poly(d, 1, 16, window=("kaiser", 8.0))
        ref = np.convolve(ref, firwin(255, 15000, fs=48000), mode="same")
        n = min(len(ours), len(ref)) - 4000
        a_, b_ = ours[2000:2000 + n], ref[2000:2000 + n]
        best, lag = 0.0, 0
        for lag_try in range(-600, 601):
            if lag_try >= 0:
                u, v = a_[lag_try:], b_[:len(a_) - lag_try]
            else:
                u, v = a_[:lag_try], b_[-lag_try:]
            c = float(np.dot(u, v) / (np.linalg.norm(u) * np.linalg.norm(v) + 1e-12))
            if c > best:
                best, lag = c, lag_try
        clip = ours[48000:48000 * 3] - ours[48000:48000 * 3].mean()
        spec_a = np.abs(np.fft.rfft(clip)) ** 2
        fr = np.fft.rfftfreq(len(clip), 1 / 48000)
        in_band = spec_a[(fr > 20) & (fr < 15500)].sum() / spec_a.sum()
        print(f"REAL native WFM France: tuned {tune:.0f} Hz, waveform correlation with the independent receiver {best:.4f} (lag {lag} samples), in-band share {in_band:.3f}")
        self.assertGreater(best, 0.95)
        self.assertGreater(in_band, 0.95)
        self.assertGreater(np.std(ours[48000:]), 0.02)

    def test_noaa_apt_subcarrier_and_line_rate(self):
        x = self.load("noaa18_96k.cf32")
        rate = 96000
        seg = x[:rate * 30]
        spec = np.abs(np.fft.fftshift(np.fft.fft(seg[:2 ** 17] * np.hanning(2 ** 17)))) ** 2
        freqs = np.fft.fftshift(np.fft.fftfreq(2 ** 17, 1 / rate))
        band = np.abs(freqs) < 15000
        k = int(6000 / (rate / 2 ** 17))
        smooth = np.convolve(spec, np.ones(k) / k, "same")
        tune = float(freqs[band][np.argmax(smooth[band])])
        ours = self.demod(seg, rate, NFM, 25000, 0, tune)
        audio = ours[48000:]
        w = np.hanning(len(audio))
        s = np.abs(np.fft.rfft(audio * w)) ** 2
        fr = np.fft.rfftfreq(len(audio), 1 / 48000)
        sub = s[(fr > 2300) & (fr < 2500)].sum()
        around = s[((fr > 1700) & (fr < 2200)) | ((fr > 2700) & (fr < 3200))].mean() * ((2500 - 2300) / (fr[1] - fr[0]))
        # 2 lines/s: the 2400 Hz envelope repeats every 0.5 s
        h = np.abs(np.convolve(audio * np.cos(2 * np.pi * 2400 * np.arange(len(audio)) / 48000), np.ones(240) / 240, "same")) \
            + np.abs(np.convolve(audio * np.sin(2 * np.pi * 2400 * np.arange(len(audio)) / 48000), np.ones(240) / 240, "same"))
        env = h[::240] - h[::240].mean()
        ac = np.correlate(env, env, "full")[len(env) - 1:]
        ac /= ac[0]
        lag_s = (np.argmax(ac[40:160]) + 40) * 240 / 48000  # search 0.2 .. 0.8 s
        print(f"REAL native NOAA APT: tuned {tune:.0f} Hz, 2400 Hz sub-carrier is {10 * np.log10(sub / around):.1f} dB above its neighbours, envelope repeats every {lag_s:.2f} s")
        self.assertGreater(10 * np.log10(sub / around), 10)
        self.assertAlmostEqual(lag_s, 0.5, delta=0.05)


if __name__ == "__main__":
    unittest.main()
