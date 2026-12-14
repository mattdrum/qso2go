#!/usr/bin/env python3
"""Regenerate the small CW/PSK regression fixtures in fixtures/regression/cwpsk/ (deterministic seeds).
Run from the repo root: python3 tests/cwpsk/make_fixtures.py"""
import json, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tests" / "cwpsk"))
import synth
OUT = ROOT / "fixtures" / "regression" / "cwpsk"
CW = "CQ CQ DE K4MBD K4MBD K. W1AW DE K4MBD UR 579 QTH TN 73 TU"
PSK = "cq de K4MBD K4MBD pse k. W1AW de K4MBD: ur RST 599 in EM86, QRG 14.070? 73!"
FIXTURES = [
    # name, mode, carrier, text, kwargs
    ("cw_20wpm_0dB", "CW", 700, CW, dict(kind="cw", wpm=20, snr_db=0, seed=11)),
    ("cw_35wpm_3dB_hand", "CW", 650, CW, dict(kind="cw", wpm=35, snr_db=3, seed=12, jitter=0.1, drift_hz=5, fade=0.3)),
    ("cw_8wpm_3dB", "CW", 800, "CQ K4MBD TN", dict(kind="cw", wpm=8, snr_db=3, seed=13)),
    ("bpsk31_-8dB", "BPSK31", 1000, PSK, dict(kind="bpsk31", snr_db=-8, seed=14, drift_hz=2)),
    ("qpsk31_-3dB", "QPSK31", 1500, PSK, dict(kind="qpsk31", snr_db=-3, seed=15)),
    ("bpsk63_0dB", "BPSK63", 1200, PSK + " " + PSK, dict(kind="bpsk63", snr_db=0, seed=16)),
]
def main():
    OUT.mkdir(parents=True, exist_ok=True)
    manifest = {}
    for name, mode, carrier, text, kw in FIXTURES:
        kw = dict(kw); kind = kw.pop("kind")
        if kind == "cw":
            pcm = synth.make_cw(text, carrier_hz=carrier, sample_rate=8000, **kw)
        else:
            pcm = synth.make_psk(text, mode=kind, carrier_hz=carrier, sample_rate=8000, **kw)
        synth.write_wav(OUT / f"{name}.wav", pcm, 8000)
        manifest[name] = dict(mode=mode, carrier_hz=carrier, text=text, sample_rate=8000, **{k: v for k, v in kw.items()})
    print(json.dumps(manifest, indent=1))
if __name__ == "__main__":
    main()
