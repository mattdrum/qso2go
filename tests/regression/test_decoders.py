#!/usr/bin/env python3
"""Check the native host decoders against stored on-air references."""
from array import array
from concurrent.futures import ThreadPoolExecutor
import ctypes
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from threading import Barrier
import time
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


class CWPSKRegression(unittest.TestCase):
    fixtures = FIXTURES / "cwpsk"
    # ABI values from app/src/main/cpp/textmode_decoder.h.
    modes = {"CW": 0, "BPSK31": 1, "QPSK31": 2, "BPSK63": 3}
    streaming_cases = ("cw_20wpm_0dB", "bpsk31_-8dB")

    @classmethod
    def setUpClass(cls):
        if shutil.which("g++") is None:
            raise unittest.SkipTest("CW/PSK host build requires g++")
        sys.path.insert(0, str(ROOT / "tests"))
        try:
            from cwpsk.build_host import build
            from cwpsk import cer
        finally:
            sys.path.pop(0)
        cls.cer = cer
        cls.cases = json.loads((cls.fixtures / "ground_truth.json").read_text(
            encoding="utf-8"))["fixtures"]
        library, _ = build()
        cls.native = ctypes.CDLL(str(library))
        handle = ctypes.c_void_p
        integer = ctypes.c_int
        real = ctypes.c_double
        char_ptr = ctypes.c_char_p
        pcm_ptr = ctypes.POINTER(ctypes.c_int16)
        signatures = {
            "q2g_decode_text_wav": (integer, [char_ptr, integer, real, char_ptr, integer]),
            "q2g_textdec_create": (handle, [integer, integer, real]),
            "q2g_textdec_process": (integer, [handle, pcm_ptr, integer, char_ptr, integer]),
            "q2g_textdec_destroy": (None, [handle]),
            "q2g_textdec_set_afc": (None, [handle, integer]),
            "q2g_textdec_wpm": (real, [handle]),
        }
        for symbol, (result, arguments) in signatures.items():
            function = getattr(cls.native, symbol)
            function.restype = result
            function.argtypes = arguments

    def decode_wav(self, name, carrier):
        out = ctypes.create_string_buffer(OUT_LEN)
        count = self.native.q2g_decode_text_wav(
            os.fsencode(self.fixtures / f"{name}.wav"),
            self.modes[self.cases[name]["mode"]], carrier, out, len(out),
        )
        self.assertGreaterEqual(count, 0, out.value)
        self.assertEqual(count, len(out.value))
        return out.value

    def stream_wav(self, name, chunk_size, start=None):
        case = self.cases[name]
        with wave.open(str(self.fixtures / f"{name}.wav"), "rb") as wav:
            self.assertEqual((wav.getnchannels(), wav.getsampwidth()), (1, 2))
            rate = wav.getframerate()
            pcm = array("h")
            pcm.frombytes(wav.readframes(wav.getnframes()))
        if sys.byteorder != "little":
            pcm.byteswap()

        native = self.native
        decoder = native.q2g_textdec_create(self.modes[case["mode"]], rate, case["carrier_hz"])
        self.assertTrue(decoder)
        out = ctypes.create_string_buffer(1024)
        parts = []

        def feed(samples, offset, count):
            chunk = (ctypes.c_int16 * count).from_buffer(samples, offset * samples.itemsize)
            written = native.q2g_textdec_process(decoder, chunk, count, out, len(out))
            while written > 0:
                parts.append(out.raw[:written])
                written = native.q2g_textdec_process(decoder, None, 0, out, len(out))
            self.assertEqual(written, 0)

        try:
            if start is not None:
                start.wait()
            for offset in range(0, len(pcm), chunk_size):
                feed(pcm, offset, min(chunk_size, len(pcm) - offset))
            if case["mode"] == "CW":
                # Match the WAV helper's 1.2-second final key-up gap.
                native.q2g_textdec_set_afc(decoder, 0)
                silence = array("h", [0]) * chunk_size
                gap = rate * 6 // 5
                for offset in range(0, gap, chunk_size):
                    feed(silence, 0, min(chunk_size, gap - offset))
            return b"".join(parts), native.q2g_textdec_wpm(decoder)
        finally:
            native.q2g_textdec_destroy(decoder)

    def test_fixture_accuracy_and_cpu(self):
        cpu_seconds = audio_seconds = 0.0
        for name, case in self.cases.items():
            with self.subTest(wav=name):
                mode = case["mode"]
                carrier = case["carrier_hz"]
                limit = 0.12 if name == "cw_35wpm_3dB_hand" else 0.05
                fldigi_limit = case["fldigi_cer_vs_text"] + 0.03
                expected = self.cer.normalise(case["text"], mode)
                with wave.open(str(self.fixtures / f"{name}.wav"), "rb") as wav:
                    audio_seconds += wav.getnframes() / wav.getframerate()
                start = time.process_time()
                tuned = self.decode_wav(name, carrier)
                cpu_seconds += time.process_time() - start
                outputs = {
                    "tuned": tuned,
                    "mistuned": self.decode_wav(name, carrier + (60 if mode == "CW" else 15)),
                    "auto": self.decode_wav(name, 0),
                }
                rates = {
                    setting: self.cer.cer(self.cer.normalise(body.decode(), mode), expected)
                    for setting, body in outputs.items()
                }
                scores = ", ".join(f"{setting} {score:.4f} (margin {limit - score:+.4f})"
                                   for setting, score in rates.items())
                print(f"{name}: CER {scores}; fldigi {case['fldigi_cer_vs_text']:.4f} "
                      f"(margin {fldigi_limit - rates['tuned']:+.4f})", flush=True)
                for setting, score in rates.items():
                    with self.subTest(carrier=setting):
                        self.assertLessEqual(score, limit, outputs[setting])
                self.assertLessEqual(rates["tuned"], fldigi_limit, tuned)
        cpu_per_audio_second = cpu_seconds / audio_seconds
        print(f"CW/PSK: {cpu_per_audio_second:.6f} CPU s/audio s "
              f"over {audio_seconds:.2f} audio s", flush=True)
        self.assertLess(cpu_per_audio_second, 0.02)

    def test_streaming_chunk_sizes(self):
        for name in self.streaming_cases:
            expected = self.decode_wav(name, self.cases[name]["carrier_hz"])
            for chunk_size in (160, 37):
                with self.subTest(wav=name, chunk_size=chunk_size):
                    decoded, _ = self.stream_wav(name, chunk_size)
                    self.assertEqual(decoded, expected)

    def test_parallel_decoders(self):
        expected = [self.stream_wav(name, 160)[0] for name in self.streaming_cases]
        start = Barrier(2, timeout=5)
        with ThreadPoolExecutor(max_workers=2) as pool:
            futures = [pool.submit(self.stream_wav, name, 160, start)
                       for name in self.streaming_cases]
            self.assertEqual([future.result()[0] for future in futures], expected)

    def test_wav_contract(self):
        decode = self.native.q2g_decode_text_wav
        name = self.streaming_cases[0]
        carrier = self.cases[name]["carrier_hz"]
        mode = self.modes["CW"]
        out = ctypes.create_string_buffer(OUT_LEN)
        with tempfile.TemporaryDirectory(prefix="qso2go-cwpsk-contract-") as directory:
            missing = Path(directory) / "missing.wav"
            self.assertEqual(decode(os.fsencode(missing), mode, carrier, out, len(out)), -1)
            self.assertIn(b"wav error", out.value.lower())

        capacity = 16
        guard = b"\xa5" * 16
        out = ctypes.create_string_buffer(b"\xa5" * capacity + guard, capacity + len(guard))
        expected = self.decode_wav(name, carrier)
        self.assertGreater(len(expected), capacity - 1)
        count = decode(os.fsencode(self.fixtures / f"{name}.wav"), mode, carrier, out, capacity)
        self.assertEqual(count, capacity - 1)
        self.assertEqual(out.raw[:capacity], expected[:count] + b"\0")
        self.assertEqual(out.raw[capacity:], guard)

    def test_cw_tracked_wpm(self):
        for name, expected, tolerance in (("cw_20wpm_0dB", 20, 0.15),
                                          ("cw_8wpm_3dB", 8, 0.20)):
            with self.subTest(wav=name):
                _, tracked = self.stream_wav(name, 160)
                self.assertAlmostEqual(tracked, expected, delta=expected * tolerance)



SPEED_CODES = {"Normal": 0, "Fast": 1, "Turbo": 2, "Slow": 4, "Ultra": 8}
SPEED_PERIODS = {"Normal": 15, "Fast": 10, "Turbo": 6, "Slow": 30, "Ultra": 4}


class FT4Regression(unittest.TestCase):
    """Real off-air FT4 slots; reference = WSJT-X jt9 --ft4 -d 3 on the 7.5 s UTC slot."""
    @classmethod
    def setUpClass(cls):
        sys.path.insert(0, str(ROOT / "tests" / "ft8"))
        try:
            from build_host import build
        finally:
            sys.path.pop(0)
        cls.library, _ = build()

    def test_on_air_matches_jt9(self):
        decode = load_decoder(self.library, "qso2go_decode_ft4_wav")
        total = recovered_total = 0
        for name, case in TRUTH["ft4"].items():
            with self.subTest(wav=name):
                out = ctypes.create_string_buffer(OUT_LEN)
                count = decode(os.fsencode(FIXTURES / name), out, len(out))
                body = out.value.decode()
                self.assertNotIn("wav error", body.lower())
                decoded = {normalize_ft8(line.split("\t")[0]) for line in body.splitlines()} - {"", "no decode"}
                expected = {normalize_ft8(line) for line in case["jt9"]}
                recovered = decoded & expected
                total += len(expected)
                recovered_total += len(recovered)
                print(f"{name}: {count} decoded, {len(recovered)}/{len(expected)} jt9 matched, "
                      f"{len(decoded - expected)} extra", flush=True)
                self.assertGreaterEqual(len(recovered), case["min_recovered"], body)
        self.assertGreater(total, 0)

    def test_native_contract(self):
        decode = load_decoder(self.library, "qso2go_decode_ft4_wav")
        out = ctypes.create_string_buffer(OUT_LEN)
        self.assertEqual(decode(os.fsencode(FIXTURES / "ground_truth.json"), out, len(out)), -1)
        self.assertIn("wav error", out.value.decode())


class JS8SubmodeRegression(JS8Regression):
    """Every JS8 submode, from upstream-encoder synthetic fixtures (desktop JS8Call 2.2.0 decodes all)."""
    def decode(self, path, speed):
        decode = load_decoder(self.library, "qso2go_decode_js8_wav_speed", with_speed=True)
        out = ctypes.create_string_buffer(OUT_LEN)
        count = decode(os.fsencode(path), SPEED_CODES[speed], out, len(out))
        body = out.value.decode()
        self.assertNotIn("wav error", body.lower())
        return count, set(body.splitlines()) - {"no decode"}

    def test_each_submode(self):
        cases = TRUTH["js8_synth"]
        self.assertEqual({case["speed"] for case in cases.values()}, set(SPEED_CODES))
        last_stats = ctypes.CDLL(str(self.library)).qso2go_js8_last_stats
        last_stats.argtypes = [ctypes.c_char_p, ctypes.c_int]
        last_stats.restype = ctypes.c_int
        stats_buffer = ctypes.create_string_buffer(256)
        for name, case in cases.items():
            with self.subTest(wav=name):
                _, decoded = self.decode(FIXTURES / name, case["speed"])
                length = last_stats(stats_buffer, len(stats_buffer))
                self.assertEqual(length, len(stats_buffer.value))
                stats = dict(field.split("=", 1) for field in stats_buffer.value.decode().split())
                expected = set(case["messages"])
                self.assertGreaterEqual(int(stats["frames"]), len(expected), stats)
                self.assertGreaterEqual(int(stats["candidates"]), 1, stats)
                print(f"{name}: {len(decoded & expected)}/{len(expected)} at {case['snr_db_2500hz']} dB", flush=True)
                self.assertEqual(decoded & expected, expected, decoded)
                self.assertFalse(decoded - expected, decoded)

    def test_simultaneous_all_speeds(self):
        # Same audio, every speed on its own slot boundaries, two-period windows like SlotPcmWindow.
        case = TRUTH["js8_mix"]
        with wave.open(str(FIXTURES / case["file"])) as wav:
            pcm = wav.readframes(wav.getnframes())
        with tempfile.TemporaryDirectory() as tmp:
            for speed, minimum in case["min_unique"].items():
                stride = SPEED_PERIODS[speed] * 12000
                found = set()
                for end in range(2 * stride, len(pcm) // 2 + 1, stride):
                    path = Path(tmp) / f"{speed}.wav"
                    with wave.open(str(path), "wb") as out:
                        out.setparams((1, 2, 12000, 0, "NONE", "not compressed"))
                        out.writeframes(pcm[2 * (end - 2 * stride):2 * end])
                    found |= self.decode(path, speed)[1]
                expected = set(case["messages"][speed])
                print(f"mix {speed}: {len(found & expected)}/{len(expected)} unique, "
                      f"{len(found - expected)} false", flush=True)
                self.assertGreaterEqual(len(found & expected), minimum, found)
                self.assertFalse(found - expected, found)


class JS8MicPipelineRegression(JS8Regression):
    """The phone-mic JS8 path: 48 kHz capture -> StreamingPcmResampler(48000, 12000) -> per-speed
    SlotPcmWindow (two periods, advance one period) -> native decode, with speakers/rooms ignored.
    The Kotlin side of this chain is gated by test_tabbed_ui.py (the mic loop must feed JS8) and MicJs8PipelineTest."""

    def decode(self, path, speed):
        decode = load_decoder(self.library, "qso2go_decode_js8_wav_speed", with_speed=True)
        out = ctypes.create_string_buffer(OUT_LEN)
        count = decode(os.fsencode(path), SPEED_CODES[speed], out, len(out))
        body = out.value.decode()
        self.assertNotIn("wav error", body.lower())
        return count, set(body.splitlines()) - {"no decode"}

    @staticmethod
    def mic_stream(wav_path, repeats, lead_s):
        with wave.open(str(wav_path)) as wav:
            raw = array("h"); raw.frombytes(wav.readframes(wav.getnframes()))
        # Phone capture: 4x oversampled (linear), then the app's linear 48k->12k resampler picks every 4th sample.
        up = array("h")
        for i, a in enumerate(raw):
            b = raw[i + 1] if i + 1 < len(raw) else a
            up.extend(int(a + (b - a) * k / 4) for k in range(4))
        down = array("h", up[::4])
        return array("h", [0] * int(lead_s * 12000)) + down * repeats

    def decode_stream(self, pcm, speed):
        stride = SPEED_PERIODS[speed] * 12000
        found = set()
        with tempfile.TemporaryDirectory() as tmp:
            for end in range(2 * stride, len(pcm) + 1, stride):
                path = Path(tmp) / "slot.wav"
                with wave.open(str(path), "wb") as out:
                    out.setparams((1, 2, 12000, 0, "NONE", "not compressed"))
                    out.writeframes(pcm[end - 2 * stride:end].tobytes())
                found |= self.decode(path, speed)[1]
        return found

    def test_mic_real_js8_normal(self):
        for name, case in TRUTH["js8"].items():
            with self.subTest(wav=name):
                pcm = self.mic_stream(FIXTURES / name, repeats=2, lead_s=7)
                found = self.decode_stream(pcm, "Normal")
                expected = set(case["messages"])
                print(f"mic path {name}: {len(found & expected)}/{len(expected)}", flush=True)
                self.assertEqual(found & expected, expected, found)

    def test_mic_clock_offsets(self):
        # The mic's stream start is arbitrary relative to UTC slots (FT8 on the S24 sees DT +0.5 s);
        # JS8 windows are two periods long, so any offset must still decode every message.
        name, case = next(iter(TRUTH["js8"].items()))
        for lead in (0.0, 0.5, 3.37, 7.5, 11.9):
            pcm = self.mic_stream(FIXTURES / name, repeats=2, lead_s=lead)
            found = self.decode_stream(pcm, "Normal")
            expected = set(case["messages"])
            print(f"mic path offset {lead}s: {len(found & expected)}/{len(expected)}", flush=True)
            self.assertEqual(found & expected, expected, (lead, found))

    def test_mic_all_speeds_overlapping(self):
        case = TRUTH["js8_mix"]
        pcm = self.mic_stream(FIXTURES / case["file"], repeats=2, lead_s=3)
        for speed, minimum in case["min_unique"].items():
            found = self.decode_stream(pcm, speed)
            expected = set(case["messages"][speed])
            print(f"mic path mix {speed}: {len(found & expected)}/{len(expected)}", flush=True)
            self.assertGreaterEqual(len(found & expected), minimum, found)
            self.assertFalse(found - expected, found)


if __name__ == "__main__":
    unittest.main(verbosity=2)
