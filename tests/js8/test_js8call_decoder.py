#!/usr/bin/env python3
"""Exercise the actual JS8Call decoder and Varicode presentation on host."""
import ctypes
import os
import sys
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LIB = Path(os.environ.get("QSO2GO_JS8CALL_LIB", ROOT / "build" / "libqso2gojs8call.so"))
WAV = ROOT / "fixtures" / "js8call-normal-testtest.wav"


def main() -> int:
    if not LIB.is_file():
        print(f"missing JS8Call library: {LIB}")
        return 1
    if not WAV.is_file():
        print(f"missing official frame: {WAV}")
        return 1
    with wave.open(str(WAV)) as wav:
        if wav.getframerate() != 12000 or wav.getnchannels() != 1:
            print("official frame must be 12 kHz mono")
            return 1
    lib = ctypes.CDLL(str(LIB))
    lib.qso2go_decode_js8_wav_speed.argtypes = [
        ctypes.c_char_p, ctypes.c_int, ctypes.c_char_p, ctypes.c_int
    ]
    lib.qso2go_decode_js8_wav_speed.restype = ctypes.c_int
    out = ctypes.create_string_buffer(4096)
    n = lib.qso2go_decode_js8_wav_speed(os.fsencode(WAV), 0, out, len(out))
    text = out.value.decode()
    print(f"count={n} text={text!r}")
    if n < 1 or not text.strip():
        print("JS8Call decoder did not return a frame")
        return 1
    print("JS8Call CRC-valid frame: PASS")
    lib.qso2go_js8call_write_normal_fixture.argtypes = [ctypes.c_char_p, ctypes.c_char_p]
    lib.qso2go_js8call_write_normal_fixture.restype = ctypes.c_int
    # Official on-air encoder emits this directed @ALLCALL 73 frame.
    generated = Path(os.environ.get('TMPDIR', '/home/mdrummonds/.hermes/profiles/steward/cache/scratch')) / 'qso2go-js8-directed-test.wav'
    assert lib.qso2go_js8call_write_normal_fixture(os.fsencode(generated), b'SN5-lVGGOrm0') == 0
    out = ctypes.create_string_buffer(4096)
    n = lib.qso2go_decode_js8_wav_speed(os.fsencode(generated), 0, out, len(out))
    assert n >= 1 and '73' in out.value.decode(), (n, out.value)
    print('JS8Call on-air directed presentation: PASS', out.value)
    return 0


if __name__ == "__main__":
    sys.exit(main())
