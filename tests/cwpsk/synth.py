#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Seeded CW and PSK fixtures. SNR uses noise power in a 2500 Hz bandwidth."""
import argparse
from functools import lru_cache
import json
from pathlib import Path
import re
import wave

import numpy as np

VENDOR = Path(__file__).resolve().parents[2] / "third_party/fldigi"


@lru_cache
def _morse():
    source = (VENDOR / "morse.cxx").read_text()
    return {json.loads(label): code
            for code, label in re.findall(r'\{"([.-]+)", ("(?:\\.|[^"\\])*")\}', source)}


@lru_cache
def _varicode():
    source = (VENDOR / "pskvaricode.cxx").read_text().split("};", 1)[0]
    return [f"{int(value, 16):b}" for value in re.findall(r"0x[0-9a-fA-F]+", source)]


def _phase(n, sample_rate, carrier_hz, drift_hz, rng):
    t = np.arange(n) / sample_rate
    duration = max(n - 1, 1) / sample_rate
    return 2 * np.pi * (carrier_hz * t + drift_hz / (2 * duration) * t**2) + rng.uniform(0, 2 * np.pi)


def _pcm(signal, snr_db, sample_rate, reference_power, rng):
    # White noise across the one-sided Nyquist bandwidth.
    sigma = np.sqrt(reference_power * 10**(-snr_db / 10) * sample_rate / 5000)
    noisy = signal + rng.normal(0, sigma, len(signal))
    scale = 0.96 * 32767 / max(float(np.max(np.abs(noisy))), 1.0)
    return np.rint(noisy * scale).astype("<i2")


def make_cw(text, wpm=20, carrier_hz=700, snr_db=10, sample_rate=8000,
            *, seed=0, jitter=0, drift_hz=0, fade=0, signal_only=False) -> np.ndarray:
    """Return PCM16 or clean unit-amplitude float audio for mixing. SNR references key-down."""
    rng = np.random.default_rng(seed)
    dot = 1.2 * sample_rate / wpm
    edge = round(0.005 * sample_rate)
    codes = _morse()
    marks = []
    cursor = round(0.25 * sample_rate)

    def duration(units):
        return max(1, round(dot * units * (1 + rng.uniform(-jitter, jitter))))

    for wi, word in enumerate(text.upper().split()):
        if wi:
            cursor += duration(7)
        for ci, char in enumerate(word):
            if ci:
                cursor += duration(3)
            if char not in codes:
                raise ValueError(f"no Morse code for {char!r}")
            for si, element in enumerate(codes[char]):
                if si:
                    cursor += duration(1)
                end = cursor + duration(1 if element == "." else 3)
                marks.append((cursor, end))
                cursor = end

    envelope = np.zeros(cursor + round(max(0.75, 8 * 1.2 / wpm) * sample_rate))
    for start, end in marks:
        length = min(edge, (end - start) // 2)
        envelope[start:end] = 1
        if length:
            ramp = 0.5 - 0.5 * np.cos(np.pi * (np.arange(length) + 0.5) / length)
            envelope[start:start + length] = ramp
            envelope[end - length:end] = ramp[::-1]
    if fade:
        t = np.arange(len(envelope)) / sample_rate
        envelope *= 1 - 0.5 * fade * (1 - np.cos(2 * np.pi * 0.31 * t))
    signal = envelope * np.cos(_phase(len(envelope), sample_rate, carrier_hz, drift_hz, rng))
    if signal_only:
        return signal
    return _pcm(signal, snr_db, sample_rate, 0.5, rng)


def make_psk(text, mode="bpsk31", carrier_hz=1000, snr_db=10, sample_rate=8000,
             *, seed=0, drift_hz=0) -> np.ndarray:
    """Return PCM16 mono samples with raised-cosine symbol transitions."""
    if mode not in ("bpsk31", "qpsk31", "bpsk63"):
        raise ValueError(f"invalid PSK mode {mode!r}")
    rng = np.random.default_rng(seed)
    baud = 62.5 if mode == "bpsk63" else 31.25
    idle = round(baud)
    table = _varicode()
    bits = "".join(table[c] + "00" for c in text.encode("latin-1"))
    steps = [2] * idle
    if mode == "qpsk31":
        state = 0
        # The fldigi mixer convention makes the positive audio phase
        # step pi + encoded*pi/2 for the default sideband.
        for bit in bits + "0000":
            state = ((state << 1) | int(bit)) & 31
            coded = ((state & 0x17).bit_count() & 1) | (((state & 0x19).bit_count() & 1) << 1)
            steps.append((2 + coded) & 3)
    else:
        steps.extend(0 if b == "1" else 2 for b in bits)
    steps.extend([2] * idle)
    points = np.exp(0.5j * np.pi * (np.cumsum([0, *steps]) % 4))
    sps = round(sample_rate / baud)
    ramp = (0.5 - 0.5 * np.cos(np.pi * np.arange(sps) / sps))[None, :]
    baseband = (points[:-1, None] * (1 - ramp) + points[1:, None] * ramp).ravel()
    signal = (baseband * np.exp(1j * _phase(len(baseband), sample_rate, carrier_hz, drift_hz, rng))).real
    reference_power = 0.5 * np.mean(np.abs(baseband)**2)
    return _pcm(signal, snr_db, sample_rate, reference_power, rng)


def write_wav(path, pcm, sample_rate=8000):
    with wave.open(str(path), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(sample_rate)
        wav.writeframes(np.asarray(pcm, dtype="<i2").tobytes())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("cw", "bpsk31", "qpsk31", "bpsk63"))
    parser.add_argument("output", type=Path)
    parser.add_argument("text")
    parser.add_argument("--wpm", type=float, default=20)
    parser.add_argument("--carrier-hz", type=float)
    parser.add_argument("--snr-db", type=float, default=10)
    parser.add_argument("--sample-rate", type=int, choices=(8000, 12000), default=8000)
    parser.add_argument("--seed", type=int, default=0)
    parser.add_argument("--jitter", type=float, default=0)
    parser.add_argument("--drift-hz", type=float, default=0)
    parser.add_argument("--fade", type=float, default=0)
    args = parser.parse_args()
    carrier = args.carrier_hz if args.carrier_hz is not None else (700 if args.mode == "cw" else 1000)
    if args.mode == "cw":
        pcm = make_cw(args.text, args.wpm, carrier, args.snr_db, args.sample_rate,
                      seed=args.seed, jitter=args.jitter, drift_hz=args.drift_hz, fade=args.fade)
    else:
        pcm = make_psk(args.text, args.mode, carrier, args.snr_db, args.sample_rate,
                       seed=args.seed, drift_hz=args.drift_hz)
    write_wav(args.output, pcm, args.sample_rate)


if __name__ == "__main__":
    main()
