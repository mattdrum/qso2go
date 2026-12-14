#!/usr/bin/env python3
"""Check the native host decoders against stored on-air references."""
import ctypes
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
import wave

ROOT = Path(__file__).resolve().parents[2]
FIXTURES = ROOT / "fixtures" / "regression"
TRUTH = json.loads((FIXTURES / "ground_truth.json").read_text(encoding="utf-8"))
OUT_LEN = 16384


def normalize_ft8(message):
    message = " ".join(message.split())
    message = re.sub(r"(?: (?:a[1-9]|\?))+$", "", message)
    return re.sub(r"<\.\.\.\d+>", "<...>", message)


def load_decoder(library, symbol, *, with_speed=False):
    decoder = getattr(ctypes.CDLL(str(library)), symbol)
    decoder.argtypes = [ctypes.c_char_p]
    if with_speed:
        decoder.argtypes.append(ctypes.c_int)
    decoder.argtypes.extend([ctypes.c_char_p, ctypes.c_int])
    decoder.restype = ctypes.c_int
    return decoder


class FT8Regression(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        sys.path.insert(0, str(ROOT / "tests" / "ft8"))
        try:
            from build_host import build
        finally:
            sys.path.pop(0)
        cls.library, cls.cli = build()

    def test_on_air(self):
        cases = TRUTH["ft8"]
        paths = [FIXTURES / name for name in cases]
        env = {key: value for key, value in os.environ.items()
               if not key.startswith("QSO2GO_FT8MON_")}
        result = subprocess.run(
            [self.cli, str(OUT_LEN), *paths], check=True, capture_output=True,
            text=True, env=env, timeout=120,
        )
        blocks = re.findall(
            r"^### ([^\n]+) (-?\d+)\n(.*?)\nDT (\S+) (\d+)$",
            result.stdout, re.MULTILINE | re.DOTALL,
        )
        self.assertEqual([path for path, *_ in blocks], list(map(str, paths)),
                         result.stdout)
        busiest = max(cases, key=lambda name: (len(cases[name]["jt9"]),
                                               -cases[name]["window_s"]))
        total_decoded = total_expected = 0
        for name, (_, count, body, median, dt_count) in zip(cases, blocks):
            case = cases[name]
            lines = body.splitlines()
            decoded = {normalize_ft8(line) for line in lines} - {"", "no decode"}
            expected = {normalize_ft8(line) for line in case["jt9"]}
            recovered = decoded & expected
            extra = decoded - expected
            extended = case["window_s"] == 18
            if not extended:
                total_decoded += len(decoded)
                total_expected += len(expected)
            print(f"{name}: {len(decoded)} decoded, {len(recovered)}/{len(expected)} "
                  f"matched, {len(extra)} extra, DT {median} s", flush=True)

            with self.subTest(wav=name):
                self.assertEqual(len(expected), len(case["jt9"]),
                                 "duplicate reference messages")
                self.assertEqual(int(count), len(decoded), body)
                percent = 85 if extended else 90
                self.assertGreaterEqual(len(decoded), (percent * len(expected) + 99) // 100)
                self.assertGreaterEqual(len(recovered) * 100, 85 * len(expected),
                                        f"missing: {sorted(expected - decoded)}")
                self.assertLessEqual(len(extra), max(3, 12 * len(decoded) // 100),
                                     f"extra: {sorted(extra)}")
                if extended:
                    self.assertGreater(int(dt_count), 0)
                    self.assertLessEqual(abs(float(median) - (0.23 + case["added_delay_s"])),
                                         0.6)
                if name == busiest:
                    self.assertEqual(len(lines), int(count))
                    # A full buffer can leave a partial line after the reported messages.
                    self.assertLess(len(body.encode("utf-8")) + 1, OUT_LEN)
                    last = lines[-1]
                    self.assertTrue(normalize_ft8(last) in expected or
                                    re.fullmatch(r"[!-~]+(?: [!-~]+)*",
                                                 normalize_ft8(last)), repr(last))

        print(f"FT8 15 s total: {total_decoded} decoded / {total_expected} reference",
              flush=True)
        self.assertGreaterEqual(total_decoded * 100, 95 * total_expected)

    def test_native_contract(self):
        decode = load_decoder(self.library, "qso2go_decode_ft8_wav")
        with tempfile.TemporaryDirectory(prefix="qso2go-ft8-contract-") as directory:
            silence = Path(directory) / "silence.wav"
            with wave.open(str(silence), "wb") as wav:
                wav.setparams((1, 2, 12000, 0, "NONE", "not compressed"))
                wav.writeframes(bytes(12000 * 2))
            out = ctypes.create_string_buffer(OUT_LEN)
            self.assertEqual(decode(os.fsencode(silence), out, len(out)), 0)
            self.assertEqual(out.value, b"no decode")
            self.assertEqual(decode(os.fsencode(silence.with_name("missing.wav")),
                                    out, len(out)), -1)


class JS8Regression(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        compiler = shutil.which("g++")
        if compiler is None:
            raise unittest.SkipTest("JS8 host build requires g++")
        probe = subprocess.run(
            [compiler, "-E", "-x", "c++", "-"], input="#include <fftw3.h>\n",
            text=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
        )
        if probe.returncode:
            if "fftw3.h: No such file or directory" in probe.stderr:
                raise unittest.SkipTest("JS8 host build requires fftw3.h (libfftw3-dev)")
            raise RuntimeError(probe.stderr)

        output = (Path(os.environ.get("TMPDIR") or "/tmp") / "qso2go-js8-host").resolve()
        output.mkdir(parents=True, exist_ok=True)
        cls.library = output / "libqso2gojs8call.so"
        native = ROOT / "app" / "src" / "main" / "cpp"
        vendor = ROOT / "third_party" / "js8call-improved"
        subprocess.run(
            [compiler, "-std=c++20", "-O2", "-fPIC", "-shared", "-w", "-fexceptions",
             "-frtti", "-DHAVE_STPCPY", "-I", native, "-I", native / "qt_shim",
             "-I", vendor, "-I", vendor / "JS8_Mode", native / "js8call_decode.cpp",
             native / "js8_frame_unpack.cpp", vendor / "JS8_JSC" / "JSC_map.cpp",
             vendor / "JS8_Mode" / "FrequencyTracker.cpp", "-lfftw3f", "-lm",
             "-lpthread", "-o", cls.library],
            check=True,
        )

    def test_normal_on_air(self):
        decode = load_decoder(self.library, "qso2go_decode_js8_wav_speed", with_speed=True)
        for name, case in TRUTH["js8"].items():
            with self.subTest(wav=name):
                self.assertEqual(case["speed"], "Normal")
                out = ctypes.create_string_buffer(OUT_LEN)
                count = decode(os.fsencode(FIXTURES / name), 0, out, len(out))
                body = out.value.decode()
                expected = set(case["messages"])
                recovered = expected & set(body.splitlines())
                print(f"{name}: {count} decoded, {len(recovered)}/{len(expected)} matched",
                      flush=True)
                self.assertNotIn("wav error", body.lower())
                self.assertGreaterEqual(count, len(expected))
                self.assertEqual(recovered, expected, body)


if __name__ == "__main__":
    unittest.main(verbosity=2)
