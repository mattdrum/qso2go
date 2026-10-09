#!/usr/bin/env python3
"""Deterministic JS8 Normal fixture; tones produced by the upstream encoder.
GPL-3.0; compound packing follows pinned JS8Call Varicode::packCompoundFrame.
Run: python3 tests/js8/generate_fixture.py /path/to/upstream-encoder
"""
import array
import json
import math
from pathlib import Path
import subprocess
import sys
import wave

ROOT = Path(__file__).resolve().parents[2]
ALPHA = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ /@"
ALPHA72 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-+"

def compound(call, grid, cq=True):
    word = call
    if len(word) > 3 and word[3] != '/':
        word = word[:3] + ' ' + word[3:]
    if len(word) > 7 and word[7] != '/':
        word = word[:7] + ' ' + word[7:]
    word = word.ljust(11)
    value = 0
    for i, ch in enumerate(word):
        base = 39 if i == 0 else 2 if i in (3, 7) else 38
        digit = int(ch == '/') if i in (3, 7) else ALPHA.index(ch)
        value = value * base + digit
    # JS8 grid is longitude-reversed (same packing as original WSJT grid4).
    longitude = 10 * (ord(grid[0]) - ord('A')) + int(grid[2])
    latitude = 10 * (ord(grid[1]) - ord('A')) + int(grid[3])
    extra = (179 - longitude) * 180 + latitude
    if cq:
        extra |= 1 << 15
    bits = '000' + f'{value:050b}' + f'{extra >> 5:011b}' + f'{(extra & 31) << 3:08b}'
    assert len(bits) == 72
    return ''.join(ALPHA72[int(bits[i:i+6], 2)] for i in range(0, 72, 6))

def render(tones, path, frequency=1000.0, start=0.5, symbol_samples=1920, spacing=6.25, seconds=15):
    # Continuous-phase 8-FSK. Channel symbols come from the upstream encoder.
    rate = 12000
    pcm = array.array('h', [0] * (seconds * rate))
    phase = 0.0
    offset = round(start * rate)
    span = 79 * symbol_samples
    for symbol, tone in enumerate(tones):
        for i in range(symbol_samples):
            pos = symbol * symbol_samples + i
            phase += 2 * math.pi * (frequency + spacing * tone) / rate
            edge = min(pos / 120, (span - 1 - pos) / 120, 1)
            envelope = 0.5 - 0.5 * math.cos(math.pi * max(edge, 0))
            pcm[offset + pos] = round(14000 * math.sin(phase) * envelope)
    if sys.byteorder != 'little':
        pcm.byteswap()
    with wave.open(str(path), 'wb') as wav:
        wav.setparams((1, 2, rate, len(pcm), 'NONE', 'not compressed'))
        wav.writeframes(pcm.tobytes())

if __name__ == '__main__':
    packed = compound('KN4CRD', 'EM73')
    raw = subprocess.check_output([sys.argv[1], '0', packed], text=True).strip()
    assert len(raw) == 79 and set(raw) <= set('01234567')
    path = ROOT / 'fixtures/js8-normal-cq-kn4crd.wav'
    render(list(map(int, raw)), path)
    manifest = {'upstream_revision': 'a7ff1be0b389d287fdc56e2ea0d06962aa68127d',
                'packed': packed, 'i3bit': 0, 'tones': raw,
                'expected': 'KN4CRD: CQ CQ CQ EM73', 'speed': 'Normal',
                'frequency_hz': 1000, 'start_s': 0.5, 'sample_rate': 12000,
                'provenance': 'Generated continuous-phase 8-FSK from verbatim upstream JS8 encoder; not an off-air recording.'}
    path.with_suffix('.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print(json.dumps(manifest))
