#!/usr/bin/env python3
"""Host/JNI regression runner. No network or installed Android device needed."""
import array
import ctypes
import json
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
BUILD = Path(os.environ.get('TMPDIR', str(Path.home()/'.hermes/profiles/steward/cache/scratch'))) / 'qso2go-js8-tests'
BUILD.mkdir(parents=True, exist_ok=True)
ft8 = ROOT / 'third_party/ft8_lib'
sources = [ROOT/'tests/js8/unit_seam.c', ft8/'ft8/constants.c',
           ft8/'common/monitor.c', ft8/'fft/kiss_fft.c', ft8/'fft/kiss_fftr.c']
subprocess.run(['gcc','-O2','-shared','-fPIC','-Wno-unused-result','-I'+str(ft8),
                *map(str,sources),'-lm','-o',str(BUILD/'libjs8test.so')], check=True)
lib = ctypes.CDLL(str(BUILD/'libjs8test.so'))
lib.qso2go_decode_js8_wav.argtypes = [ctypes.c_char_p, ctypes.c_char_p, ctypes.c_int]
lib.qso2go_decode_js8_wav.restype = ctypes.c_int

def decode(path):
    out = ctypes.create_string_buffer(2048)
    n = lib.qso2go_decode_js8_wav(os.fsencode(path),out,len(out))
    return n, out.value.decode()

for stem in ['js8-normal-cq-kn4crd','js8-normal-hello-world']:
    fixture = ROOT/'fixtures'/stem
    expected = json.loads(fixture.with_suffix('.json').read_text())['expected']
    actual = decode(fixture.with_suffix('.wav'))
    assert actual == (1, expected), actual
    print(stem, actual)
assert decode(ROOT/'fixtures/ft8-k1abc-w9xyz.wav') == (0,'no decode')
print('FT8 is not JS8: PASS')
# Invalid RIFF must not decode merely because the data bytes look like a signal.
corrupt = bytearray((ROOT/'fixtures/js8-normal-cq-kn4crd.wav').read_bytes())
corrupt[:4] = b'FAKE'
p = BUILD/'bad-riff.wav'; p.write_bytes(corrupt)
actual = decode(p)
assert actual[0] == -1 and actual[1].startswith('wav error'), actual
print('reject malformed WAV: PASS')

# A truncated file must fail even if its RIFF size field claims a full slot.
p.write_bytes((ROOT/'fixtures/js8-normal-cq-kn4crd.wav').read_bytes()[:100])
assert decode(p)[0] == -1
print('reject truncated WAV: PASS')
import wave
with wave.open(str(p),'wb') as wav:
    wav.setparams((1,2,12000,180000,'NONE','not compressed'))
    wav.writeframes(bytes(360000))
assert decode(p) == (0,'no decode')
print('silence: PASS')

lib.qso2go_js8_test_bp.argtypes = [ctypes.POINTER(ctypes.c_float), ctypes.POINTER(ctypes.c_uint8)]
lib.qso2go_js8_test_unpack.argtypes = [ctypes.POINTER(ctypes.c_uint8), ctypes.c_char_p, ctypes.c_int]
manifest = json.loads((ROOT/'fixtures/js8-normal-cq-kn4crd.json').read_text())
tones = [int(t) for t in manifest['tones']]
code = [int(b) for t in tones[7:36]+tones[43:72] for b in f'{t:03b}']
result = (ctypes.c_uint8*87)()
llr = (ctypes.c_float*174)(*[6 if bit else -6 for bit in code])
assert lib.qso2go_js8_test_bp(llr,result) == 1
expected_bits = list(result)
# Error correction must not merely accept perfectly sliced tones.
for i in [10,80,120]: llr[i] = -llr[i]
assert lib.qso2go_js8_test_bp(llr,result) == 1 and list(result) == expected_bits
print('JS8 (174,87) corrects three channel bit errors: PASS')

# Re-encode a deliberately invalid CRC with the independent upstream parity
# matrix: valid LDPC syndrome is not enough for acceptance.
import re
upstream = (ROOT/'third_party/js8call/JS8.cpp').read_text()
block = upstream[upstream.index('constexpr std::array<std::string_view, Rows> Data ='):]
rows = re.findall(r'"([a-f0-9]{22})"', block)[:87]
assert len(rows) == 87
bad_message = expected_bits[:]; bad_message[80] ^= 1
parity = []
for row in rows:
    generator = [int(b) for b in f'{int(row,16):088b}'[:87]]
    parity.append(sum(a*b for a,b in zip(generator,bad_message)) % 2)
invalid = (ctypes.c_float*174)(*[6 if bit else -6 for bit in parity+bad_message])
assert lib.qso2go_js8_test_bp(invalid,result) == 0
print('CRC12 rejects valid-LDPC invalid-checksum frame: PASS')

out = ctypes.create_string_buffer(256)
unsupported = expected_bits[:]; unsupported[:3] = [0,0,1]
assert lib.qso2go_js8_test_unpack((ctypes.c_uint8*87)(*unsupported),out,len(out)) == 0
# Modern dense payload with no termination pad must not yield fabricated text.
malformed = [1]*72+[1,0,0]+[0]*12
assert lib.qso2go_js8_test_unpack((ctypes.c_uint8*87)(*malformed),out,len(out)) == 0
print('unsupported compound and malformed dense frames: PASS')
# Capacity errors return failure; output always stays within the supplied buffer.
assert lib.qso2go_decode_js8_wav(os.fsencode(p),out,4) == -1
assert lib.qso2go_decode_js8_wav(None,out,len(out)) == -1
print('null path and small output buffer: PASS')
lib.qso2go_decode_js8_wav_speed.argtypes = [ctypes.c_char_p, ctypes.c_int, ctypes.c_char_p, ctypes.c_int]
lib.qso2go_decode_js8_wav_speed.restype = ctypes.c_int
for speed_name, code in [('Fast',1),('Turbo',2),('Slow',4),('Ultra',8)]:
    wav = ROOT/'fixtures'/f'js8-{speed_name.lower()}-cq-kn4crd.wav'
    expected = json.loads(wav.with_suffix('.json').read_text())['expected']
    out = ctypes.create_string_buffer(2048)
    n = lib.qso2go_decode_js8_wav_speed(os.fsencode(wav), code, out, len(out))
    assert (n, out.value.decode()) == (1, expected), (speed_name, n, out.value)
    print(speed_name, out.value.decode())
# A Fast waveform must not be accepted by the Normal decoder.
assert decode(ROOT/'fixtures/js8-fast-cq-kn4crd.wav')[1] != 'KN4CRD: CQ CQ CQ EM73'
print('Fast is not Normal: PASS')
lib.qso2go_decode_js8_wav_all.argtypes = [ctypes.c_char_p, ctypes.c_char_p, ctypes.c_int]
lib.qso2go_decode_js8_wav_all.restype = ctypes.c_int
def decode_all(path):
    out = ctypes.create_string_buffer(4096)
    n = lib.qso2go_decode_js8_wav_all(os.fsencode(path), out, len(out))
    return n, out.value.decode()
for speed_name in ['Normal', 'Fast', 'Turbo', 'Slow', 'Ultra']:
    wav = ROOT/'fixtures'/('js8-normal-cq-kn4crd.wav' if speed_name == 'Normal' else f'js8-{speed_name.lower()}-cq-kn4crd.wav')
    n, text = decode_all(wav)
    assert f'{speed_name}\tKN4CRD: CQ CQ CQ EM73' in text.splitlines(), (speed_name, n, text)
    others = [line for line in text.splitlines() if line and not line.startswith(speed_name + '\t')]
    assert others == [], (speed_name, others)
print('all speeds decode without a selected speed: PASS')
# A receive stream has no guaranteed UTC/transport alignment. A frame that
# begins a full speed-period into a double-period window must still decode.
import wave
for speed_name, code, period in [('Normal',0,15),('Fast',1,10),('Turbo',2,6),('Slow',4,30),('Ultra',8,4)]:
    wav = ROOT/'fixtures'/f'js8-{speed_name.lower()}-cq-kn4crd.wav'
    with wave.open(str(wav)) as source:
        audio = source.readframes(source.getnframes())
    shifted = BUILD/f'js8-{speed_name.lower()}-unaligned.wav'
    with wave.open(str(shifted),'wb') as target:
        target.setnchannels(1); target.setsampwidth(2); target.setframerate(12000)
        target.writeframes(bytes(period*12000*2)+audio)
    out = ctypes.create_string_buffer(2048)
    n = lib.qso2go_decode_js8_wav_speed(os.fsencode(shifted),code,out,len(out))
    assert (n,out.value.decode()) == (1,'KN4CRD: CQ CQ CQ EM73'), (speed_name,n,out.value)
print('all speeds decode when full frame begins one period late: PASS')

# Dozens of distinct Normal stations in one 3 kHz passband.
import math
crowd = json.loads((ROOT/'tests/js8/crowd_tones.json').read_text())
spacing = {'Normal': 6.25, 'Fast': 10.0, 'Turbo': 20.0, 'Ultra': 31.25}
symbols = {'Normal': 1920, 'Fast': 1200, 'Turbo': 600, 'Ultra': 384}
starts = {'Normal': 0.5, 'Fast': 0.2, 'Turbo': 0.1, 'Ultra': 0.1}

def mix_rows(rows):
    mix = [0.0] * (15 * 12000)
    for row in rows:
        phase = 0.0
        offset = round(starts[row['speed']] * 12000)
        step = symbols[row['speed']]
        span = 79 * step
        freq = row['frequency_hz']
        gap = spacing[row['speed']]
        for symbol, tone in enumerate(int(t) for t in row['tones']):
            for i in range(step):
                pos = offset + symbol * step + i
                if pos >= len(mix):
                    break
                phase += 2 * math.pi * (freq + gap * tone) / 12000
                edge = min((symbol * step + i) / 120, (span - 1 - (symbol * step + i)) / 120, 1)
                mix[pos] += 900 * math.sin(phase) * (0.5 - 0.5 * math.cos(math.pi * max(edge, 0)))
    peak = max(abs(x) for x in mix) or 1
    return array.array('h', [max(-32767, min(32767, round(x * 14000 / peak))) for x in mix])

def write_mix(name, rows):
    path = BUILD / name
    with wave.open(str(path), 'wb') as target:
        target.setnchannels(1); target.setsampwidth(2); target.setframerate(12000)
        target.writeframes(mix_rows(rows).tobytes())
    return path

normals = [row for row in crowd if row['speed'] == 'Normal']
out = ctypes.create_string_buffer(32768)
n = lib.qso2go_decode_js8_wav(os.fsencode(write_mix('js8-crowd-normal.wav', normals)), out, len(out))
found = set(out.value.decode().splitlines())
missing = [row['expected'] for row in normals if row['expected'] not in found]
assert not missing and n >= 24, (n, missing)
print(f'24 Normal stations in one 3 kHz passband: PASS ({n})')
separated = [dict(normals[0], frequency_hz=400)]
for row, freq in zip([r for r in crowd if r['speed'] != 'Normal'], (1100, 1800, 2500)):
    separated.append(dict(row, frequency_hz=freq))
n, text = decode_all(write_mix('js8-crowd-speeds.wav', separated))
lines = set(text.splitlines())
for row in separated:
    label = f"{row['speed']}\t{row['expected']}"
    assert label in lines, (label, n, text)
print('mixed speeds in one 3 kHz passband: PASS')
