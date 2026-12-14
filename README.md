# QSO2Go

QSO2Go is an open-source (GPL-3.0-or-later) digital-mode toolbox for ham radio on Android, by Matthew Drummonds (K4MBD).

*QSO: a successful two-way contact. QSO2Go helps you make one, on any mode, from your phone.*

It is **listen-only by default**. Its first audio input is public web SDRs (KiwiSDR), so it works without a radio on the bench: pick a band, mode and dial, watch the waterfall, and decode. Transmit is **planned as an opt-in** through PTT/CAT and USB audio, with Bluetooth later. Transmit automation is meant to match the desktop apps (WSJT-X, JS8Call, fldigi) and stay opt-in, with their safeguards (TX enable as a separate state, Halt TX, idle TX watchdog). A received decode never turns transmit on by itself. **Transmit is not implemented today.**

The plan and decisions are in [docs/ROADMAP.md](docs/ROADMAP.md).

## Status

| Item | State |
|---|---|
| This branch | 0.7.1 / versionCode 46. `ft8mon` FT8 decoder, JS8Call-improved JS8 decoder, host regression suite on real on-air clips. Not yet run on a phone. |
| `master` | 0.6.5 / versionCode 37. FT8 via the temporary `ft8_lib` bridge; JS8 via the older `js8_decode.c` bridge. |
| `wip/0.6.12` | 0.6.12 / versionCode 44. Replaces the JS8 bridge with the JS8Call-improved decoder (all five speeds, overlapping slot windows) and revises the Log confirmation dialog. **Not proven on the air yet**: the only on-device JS8 result recorded for it is a synthetic fixture pass. |
| FT8 decoder | `ft8mon` (MIT, C++) with a garbage-decode filter and a slot window that tolerates 3 s of SDR delay. On real 40 m and 80 m KiwiSDR recordings it found 626 and 563 unique messages against 609 and 561 from WSJT-X 2.7.0 `jt9` (method and tables in [docs/DECODER_BENCH.md](docs/DECODER_BENCH.md)). The previous `ft8_lib` decoder found 357 and 367. It costs about 3.7 s of CPU per slot on a Xeon, and the phone timing is unmeasured. |
| JS8 decoder | On a small 40 m JS8 Normal corpus (14 frames decoded by JS8Call 2.2.0), the 0.6.5 bridge got 1 of 14 and the JS8Call-improved port got 14 of 14 (host test). Fast, Turbo, Slow and Ultra were not tested on air. |
| Transmit | Not implemented. |

The sensitivity measurements were made on a Linux host using the same decoder code the app ships, not on the phone. The SDR input path (Kiwi AGC, passband, resampling, slot timing at the measured latency) did not measurably reduce decode counts.

## Features today

- **Main**: source/setup, searchable public SDR picker, separate Band / Mode / Dial selectors, manual dial, grid (typed or one-shot GPS fix), Start / Stop. Changing band or mode picks the main dial for that pair and retunes the active SDR connection.
- **Receive**: waterfall of the real input with a frequency reference on the same 0–3000 Hz axis, plus the decode list for the current dial. FT8 and JS8 decode from the web SDR; JS8 tries Normal, Fast, Turbo, Slow and Ultra together (no receive speed picker). The phone mic feeds the waterfall only. Other listed modes say **decoder unavailable** and never run FT8 under another name.
- **History**: persisted, searchable heard decodes, scoped to the current band and mode across that pair's dials.
- **Log**: a separate list of saved ADIF holding only contacts the operator confirmed. Logging requires completed-contact confirmation and an operator-entered UTC date. A heard decode is not a QSO, and decoded reports are not receiver SNR and are not copied into RST_RCVD. There is no ADIF import, export or editing yet.

Switching tabs does not stop receive; Stop stays in the fixed header. The activity is portrait-only.

## Planned modes

In roadmap order, after finishing 0.6.12 and building the decoder harness and FT8 base:

1. JS8, finished (all five speeds, multi-frame reconstruction)
2. CW
3. PSK31
4. The rest, roughly by popularity: RTTY, FT4 and WSPR, Olivia/Contestia, other fldigi modes, SSTV, FreeDV/RADE receive. Receive covers all modes on all bands, including analog voice (SSB, AM, FM, CW by ear) and VHF/UHF modes (APRS, packet, MSK144, Q65) through SDR inputs. Inputs are plain audio, a rig with CAT, and local or network SDRs; see the roadmap.
5. Opt-in transmit, then Bluetooth CAT and experimental Bluetooth audio.

See [docs/ROADMAP.md](docs/ROADMAP.md) for details.

## Decoder quality bar

Decoders need to be fixed and robust. A mode counts as done only when its decoder matches the desktop reference (WSJT-X, JS8Call, fldigi) on decode count and accuracy over a shared set of real on-air recordings, including weak, crowded, fading and drifting signals, not just synthetic fixtures. Fixtures stay as unit tests but do not prove a mode works; a live claim needs a real on-air decode on the installed build.

## Building

Requirements (from the build files and the recorded toolchain):

- JDK 17 (Java/Kotlin target 17)
- Android SDK, compileSdk/targetSdk 34, minSdk 26, arm64-v8a only
- Android NDK 26.3.11579264 and CMake 3.22.1 (native decoders)
- Gradle 8.7 (Android Gradle Plugin 8.5.2, Kotlin 1.9.24). There is no Gradle wrapper in the repo.

Point Gradle at the SDK with `local.properties` (`sdk.dir=...`); it is gitignored.

```bash
python3 -m unittest discover -s tests -p 'test_*.py'
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/qso2go-debug.apk`. Do not install an APK from a Gradle run whose unit tests failed.

Tests:

- `:app:testDebugUnitTest`: JVM unit tests. 76 tests on the 0.7.1 tree.
- Python tests: `tests/test_tabbed_ui.py` (source-wiring checks), `tests/test_js8call_phone_contract.py` and `tests/js8/test_js8_unpack.py`. `tests/js8/run_host_tests.py` builds and runs the host JS8 regression tests. `tests/regression/test_decoders.py` runs the host FT8 and JS8 regression suite on real on-air clips (also `gradle :app:hostDecoderRegression`; see `tests/regression/README.md`). `tests/js8/test_js8call_decoder.py` needs a host-built `libqso2gojs8call.so` (`QSO2GO_JS8CALL_LIB`).
- These are host and source-wiring checks, not a substitute for on-device testing. See [docs/UI_QA.md](docs/UI_QA.md).

Install over an existing build with `adb -s <device> install -r app/build/outputs/apk/debug/qso2go-debug.apk`, then `adb -s <device> shell am start -n com.drummonds.qso2go/.MainActivity`. Find the current device target each time; do not reuse an old wireless-adb port.

## Repository layout

| Path | Contents |
|---|---|
| `app/` | Android app: Kotlin/Compose UI (`app/src/main/java`), native decoders (`app/src/main/cpp`), JVM tests (`app/src/test`) |
| `tests/` | Python source-contract and host JS8 tests |
| `fixtures/` | Synthetic FT8/JS8 test audio |
| `third_party/` | Vendored decoder sources and license notices |
| `docs/` | [ROADMAP.md](docs/ROADMAP.md), [UI_QA.md](docs/UI_QA.md), [UI_REWORK.md](docs/UI_REWORK.md) |
| `.hermes/handoff.md` | Project handoff notes (October–December 2026 state) |

## Branches

| Branch | Purpose |
|---|---|
| `master` | Baseline, 0.6.5 / 37 |
| `rename/qso2go` | Current work: decoder fixes (0.7.x), roadmap and README |
| `fix/decoders` | ft8mon FT8 integration and decoder fixes (0.7.0) |
| `wip/0.6.12` | Unproven 0.6.12 JS8Call-improved decoder work |
| `docs/roadmap` | Roadmap and README drafts |

## License and third-party notices

QSO2Go is licensed under the GNU General Public License, version 3 or later. There is no top-level `LICENSE` file in the repo yet; the GPL-3 text is in the third-party copies below.

- `third_party/ft8_lib/`: ft8_lib, MIT License (`LICENSE`)
- `third_party/ft8mon/`: ft8mon FT8 decoder by Robert Morris (AB1HL), MIT License (`LICENSE.txt`)
- `third_party/js8call/`: JS8Call, GPL-3 (`COPYING`)
- `third_party/js8call-improved/` (0.6.12): JS8Call-improved decoder, GPL-3.0-or-later (`LICENSE`), plus vendored Boost and Eigen headers
- `app/src/main/jniLibs/` (0.6.12): float FFTW; notice in `third_party/js8call-improved/FFTW-COPYING` (GPL-2 or later)
- `third_party/wsjtx-3.0.2/`: WSJT-X GPL-3 `COPYING` only; WSJT-X code is not included
