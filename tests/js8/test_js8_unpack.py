#!/usr/bin/env python3
"""Protocol vectors encoded from JS8Call-improved Varicode wire layout (not regex)."""
import ctypes
import os
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CPP = ROOT / 'app/src/main/cpp'
OUT = Path(os.environ.get('TMPDIR', '/home/mdrummonds/.hermes/profiles/steward/cache/scratch')) / 'qso2go-js8-unpack.so'
subprocess.run(['g++', '-std=c++20', '-shared', '-fPIC', '-I'+str(ROOT / 'third_party/js8call-improved'), str(CPP / 'js8_frame_unpack.cpp'), str(ROOT / 'third_party/js8call-improved/JS8_JSC/JSC_map.cpp'), '-o', str(OUT)], check=True)
lib = ctypes.CDLL(str(OUT))
lib.qso2go_js8_unpack_frame.argtypes = [ctypes.c_char_p, ctypes.c_int, ctypes.c_float, ctypes.c_char_p, ctypes.c_int]
lib.qso2go_js8_unpack_frame.restype = ctypes.c_int
ALPHA = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-+'
assert len(ALPHA) == 64

def frame(value, typ=0):
    return ''.join(ALPHA[(value >> (66 - 6*i)) & 63] for i in range(12)).encode(), typ

def decode(raw, typ=0, quality=1):
    out = ctypes.create_string_buffer(256)
    ok = lib.qso2go_js8_unpack_frame(raw, typ, quality, out, len(out))
    return ok, out.value.decode('utf-8')

# [3 frame type][50 callsign][16 grid/command][3 CQ subtype]
alpha = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ /@'
def compound_call(call):
    word = call[:3].ljust(3) + ' ' + call[3:6].ljust(3) + ' ' + call[6:9].ljust(3)
    bases = [39, 38, 38, 2, 38, 38, 38, 2, 38, 38, 38]
    value = 0
    for ch, base in zip(word, bases):
        value = value * base + (int(ch == '/') if base == 2 else alpha.index(ch))
    return value

call = compound_call('KN4CRD')
# JS8Call packGrid: longitude is reversed: 179 - (E*10+7).
grid = (179-(4*10+7))*180 + (12*10+3)
assert decode(*frame((call << 19) | (grid << 3)))[1] == 'KN4CRD: @HB HEARTBEAT EM73'
assert decode(*frame((call << 19) | ((grid | 0x8000) << 3)))[1] == 'KN4CRD: @ALLCALL CQ CQ CQ EM73'
assert decode(*frame((1 << 69) | (call << 19) | (grid << 3)))[1] == 'KN4CRD: EM73'
# Directed: known reserved group @ALLCALL maps to nbasecall+2.
nbase = 37*36*10*27*27*27
def base_call(s):
    s = s.ljust(6)
    v = alpha.index(s[0])
    for ch, base, bias in zip(s[1:], (36, 10, 27, 27, 27), (0, 0, 10, 10, 10)):
        v = v*base + alpha.index(ch)-bias
    return v
from_call = base_call('KN4CRD')
assert decode(*frame((3 << 69) | (from_call << 41) | ((nbase+2) << 13) | (28 << 8)))[1] == 'KN4CRD: @ALLCALL 73'
assert decode(*frame((3 << 69) | (from_call << 41) | ((nbase+2) << 13) | (28 << 8) | 34))[1] == 'KN4CRD: @ALLCALL 73 3'
# All 11 packed positions are valid in a two-slash compound callsign.
long_call = 'KN4/CRD/ABC'
packed_long = 0
for ch, base in zip(long_call, [39,38,38,2,38,38,38,2,38,38,38]):
    packed_long = packed_long*base + (int(ch == '/') if base == 2 else alpha.index(ch))
assert decode(*frame((packed_long << 19) | (grid << 3)))[1] == 'KN4/CRD/ABC: @HB HEARTBEAT EM73'
assert decode(*frame((3 << 69) | (from_call << 41) | ((nbase+2) << 13) | (25 << 8) | 34))[1] == 'KN4CRD: @ALLCALL SNR +03'
# A type-4 free-data frame: first JSC codeword for E is 0000|0, then stop bit + pad.
assert decode(frame((1 << 66)-1)[0], 4)[1] == 'E'
# Legacy [1 data][0 Huffman][100 E][0 terminator][1 padding].
assert decode(frame((1 << 71) | (1 << 69) | ((1 << 66)-1))[0])[1] == 'E'
# Compound command num uses nusergrid + [1][0/1][6-bit signed report].
nusergrid = 180*180+10
for encoded, expected in [(128+34, 'KN4CRD SNR +03'), (192+34, 'KN4CRD HEARTBEAT SNR +03')]:
    raw, typ = frame((2 << 69) | (call << 19) | ((nusergrid+encoded) << 3))
    assert decode(raw, typ) == (1, expected), (encoded, decode(raw, typ))
# The unresolved placeholder is not a verified sender.
raw, typ = frame((3 << 69) | ((nbase+1) << 41) | ((nbase+2) << 13) | (28 << 8))
assert decode(raw, typ) == (0, raw.decode()), decode(raw, typ)
# JSC's Latin-1 ¡ entry (index 10704) must cross JNI as valid UTF-8.
# Represent index in JSC's variable-radix code: continuation nibble 7..15,
# terminal nibble 0..6, then a zero separator bit and 0/1 padding.
index = 10704
base = [0, 7, 70, 637, 5740, 51667, 465010]
k = max(i for i, value in enumerate(base) if value <= index)
q, terminal = divmod(index-base[k], 7)
nibbles = [terminal]
for _ in range(k):
    q, digit = divmod(q, 9)
    nibbles.insert(0, digit+7)
assert q == 0
bits = ''.join(f'{n:04b}' for n in nibbles) + '0'
bits = bits + '0' + '1'*(72-len(bits)-1)
raw, typ = frame(int(bits, 2), 4)
out = ctypes.create_string_buffer(256)
assert lib.qso2go_js8_unpack_frame(raw, typ, ctypes.c_float(1), out, len(out)) == 1
assert out.value.decode('utf-8') == '¡', repr(out.value)

assert decode(raw, 0, 0.16) == (0, raw.decode())
# A CRC-valid arbitrary payload can unpack into plausible but unauthenticated
# text. The app must label it as unverified, not as confirmed RF traffic.
assert decode(b'TESTTEST1234', 0) == (1, 'OQ8MPV/P: H36BZB/P SNR? -27')
assert decode(b'2UHQbL1nOm48', 0)[1] != ''
assert decode(b'not a frame', 0) == (0, 'not a frame')
print('JS8 unpack: heartbeat, CQ, compound, directed, free data, low quality, malformed PASS')
