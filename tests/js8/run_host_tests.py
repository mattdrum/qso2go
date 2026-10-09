#!/usr/bin/env python3
"""Host/JNI regression runner. No network or installed Android device needed."""
import ctypes
import json
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
BUILD = Path(os.environ.get('TMPDIR', str(Path.home()/'.hermes/profiles/steward/cache/scratch'))) / 'qrg-js8-tests'
BUILD.mkdir(parents=True, exist_ok=True)
ft8 = ROOT / 'third_party/ft8_lib'
sources = [ROOT/'tests/js8/unit_seam.c', ft8/'ft8/constants.c',
           ft8/'common/monitor.c', ft8/'fft/kiss_fft.c', ft8/'fft/kiss_fftr.c']
subprocess.run(['gcc','-O2','-shared','-fPIC','-Wno-unused-result','-I'+str(ft8),
                *map(str,sources),'-lm','-o',str(BUILD/'libjs8test.so')], check=True)
lib = ctypes.CDLL(str(BUILD/'libjs8test.so'))
lib.qrg_decode_js8_wav.argtypes = [ctypes.c_char_p, ctypes.c_char_p, ctypes.c_int]
lib.qrg_decode_js8_wav.restype = ctypes.c_int

def decode(path):
    out = ctypes.create_string_buffer(2048)
    n = lib.qrg_decode_js8_wav(os.fsencode(path),out,len(out))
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

lib.qrg_js8_test_bp.argtypes = [ctypes.POINTER(ctypes.c_float), ctypes.POINTER(ctypes.c_uint8)]
lib.qrg_js8_test_unpack.argtypes = [ctypes.POINTER(ctypes.c_uint8), ctypes.c_char_p, ctypes.c_int]
manifest = json.loads((ROOT/'fixtures/js8-normal-cq-kn4crd.json').read_text())
tones = [int(t) for t in manifest['tones']]
code = [int(b) for t in tones[7:36]+tones[43:72] for b in f'{t:03b}']
result = (ctypes.c_uint8*87)()
llr = (ctypes.c_float*174)(*[6 if bit else -6 for bit in code])
assert lib.qrg_js8_test_bp(llr,result) == 1
expected_bits = list(result)
# Error correction must not merely accept perfectly sliced tones.
for i in [10,80,120]: llr[i] = -llr[i]
assert lib.qrg_js8_test_bp(llr,result) == 1 and list(result) == expected_bits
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
assert lib.qrg_js8_test_bp(invalid,result) == 0
print('CRC12 rejects valid-LDPC invalid-checksum frame: PASS')

out = ctypes.create_string_buffer(256)
unsupported = expected_bits[:]; unsupported[:3] = [0,0,1]
assert lib.qrg_js8_test_unpack((ctypes.c_uint8*87)(*unsupported),out,len(out)) == 0
# Modern dense payload with no termination pad must not yield fabricated text.
malformed = [1]*72+[1,0,0]+[0]*12
assert lib.qrg_js8_test_unpack((ctypes.c_uint8*87)(*malformed),out,len(out)) == 0
print('unsupported compound and malformed dense frames: PASS')
# Capacity errors return failure; output always stays within the supplied buffer.
assert lib.qrg_decode_js8_wav(os.fsencode(p),out,4) == -1
assert lib.qrg_decode_js8_wav(None,out,len(out)) == -1
print('null path and small output buffer: PASS')
lib.qrg_decode_js8_wav_speed.argtypes = [ctypes.c_char_p, ctypes.c_int, ctypes.c_char_p, ctypes.c_int]
lib.qrg_decode_js8_wav_speed.restype = ctypes.c_int
for speed_name, code in [('Fast',1),('Turbo',2),('Slow',4),('Ultra',8)]:
    wav = ROOT/'fixtures'/f'js8-{speed_name.lower()}-cq-kn4crd.wav'
    expected = json.loads(wav.with_suffix('.json').read_text())['expected']
    out = ctypes.create_string_buffer(2048)
    n = lib.qrg_decode_js8_wav_speed(os.fsencode(wav), code, out, len(out))
    assert (n, out.value.decode()) == (1, expected), (speed_name, n, out.value)
    print(speed_name, out.value.decode())
# A Fast waveform must not be accepted by the Normal decoder.
assert decode(ROOT/'fixtures/js8-fast-cq-kn4crd.wav')[1] != 'KN4CRD: CQ CQ CQ EM73'
print('Fast is not Normal: PASS')
lib.qrg_decode_js8_wav_all.argtypes = [ctypes.c_char_p, ctypes.c_char_p, ctypes.c_int]
lib.qrg_decode_js8_wav_all.restype = ctypes.c_int
def decode_all(path):
    out = ctypes.create_string_buffer(4096)
    n = lib.qrg_decode_js8_wav_all(os.fsencode(path), out, len(out))
    return n, out.value.decode()
for speed_name in ['Normal', 'Fast', 'Turbo', 'Slow', 'Ultra']:
    wav = ROOT/'fixtures'/('js8-normal-cq-kn4crd.wav' if speed_name == 'Normal' else f'js8-{speed_name.lower()}-cq-kn4crd.wav')
    n, text = decode_all(wav)
    assert f'{speed_name}\tKN4CRD: CQ CQ CQ EM73' in text.splitlines(), (speed_name, n, text)
    others = [line for line in text.splitlines() if line and not line.startswith(speed_name + '\t')]
    assert others == [], (speed_name, others)
print('all speeds decode without a selected speed: PASS')
