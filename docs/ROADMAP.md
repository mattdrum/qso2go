# QRG Roadmap: all-digital-modes toolbox for hams on Android

Status: draft, revised 2026-12-13 with Matthew's answers to the open questions and his decoder-quality requirement (section 7). Written against master (2f21830) plus the unproven wip/0.6.12 branch.
Scope decision (2026-12-13): QRG grows from an FT8/JS8 receive companion into a **digital-mode toolbox for hams on Android**. Listen-only stays the default. Transmit is opt-in (CAT/PTT plus USB audio; Bluetooth is a stretch goal).

**Transmit rule (Matthew, 2026-12-13; replaces the earlier "only an explicit operator tap keys TX" rule):** listen-only is the default and transmit is off until the operator enables it. Beyond that, QRG matches the desktop apps (WSJT-X, JS8Call, fldigi): auto-sequencing, JS8 auto-reply and heartbeat, CQ and WSPR beacons are available as **explicit opt-ins**, with the same behavior and safeguards those apps use (TX idle watchdog, Halt TX, TX enable as a separate state). A received decode alone never enables transmit: in WSJT-X and JS8Call, automated transmissions require the operator to have turned TX or AUTO on first, and their watchdog turns it back off when the operator has been idle (section 3.6).

**Decoder quality is a top-level principle (Matthew, 2026-12-13): "decoders need to be fixed and robust."** A mode ships only when its decoder matches the desktop reference (WSJT-X, JS8Call, fldigi) on decode count and accuracy over a shared corpus of real on-air recordings, including weak, crowded-band, QSB and drift cases, not just synthetic fixtures. The harness that enforces this is Phase 1 work and blocks adding new modes (section 3.7).

How to read the evidence: a link means I opened that page or repo during this research. Anything marked **(unverified)** is my inference or recollection and needs a check before it drives a decision. Porting-difficulty ratings are my own estimates, not measurements. Mode physical-layer numbers that are not cited are standard published values I did not re-check, and none of them drives a decision here.

---

## 0. Summary and surprises

0. **Revision notes (2026-12-13).** Matthew decided the transmit rule, the mode order and the decoder-quality bar; section 7 records these and the defaults Volt took for the other questions. The mode order below follows his priorities (JS8, CW, PSK31 first). The one activity source I could read, [PSK Reporter statistics](https://pskreporter.info/stats), counts automated spot reports and is dominated by FT8, so it supports "FT8 first" but does not measure JS8 vs CW vs PSK31 popularity (section 6).

1. **The "gap" in the October design plan has closed.** The plan said no app covers both FT8-family and keyboard modes. [qFT8](https://qft8.com/) (HB9IPH, v3.46 dated 2026-12-13) now lists 281 modes (FT8, FT4, JS8, WSPR, CW, RTTY, PSK, Olivia, SSTV, FreeDV, APRS and more). It also lists 258 radio models with USB CAT, Bluetooth SPP/LE serial and Icom LAN, and it has KiwiSDR as a listen-only source. It is free but **not open source**: its [LICENSE](https://github.com/lquesada/qFT8/blob/main/LICENSE) says "All rights reserved", and the [README](https://github.com/lquesada/qFT8) says source will "eventually" be published. QRG's differentiators are therefore: GPL-3 and fully open, web SDRs as a first-class input, listen-first design, and a log that holds only operator-confirmed QSOs. The "nobody does this" argument is gone.
2. **Licensing is mostly easy, with one hard stop and two traps.** Hard stop: VARA is closed shareware ([terms](https://varamodem.com/wp-content/uploads/2026/04/Terms-of-use.pdf)). Trap 1: some packet/APRS code is **GPL-2.0-only**; APRSdroid's README says "GPLv2" and cannot be copied into a GPL-3 tree unless its files say "or later". Dire Wolf and multimon-ng headers do say "or later", so those are fine. Trap 2: [qFT8](https://github.com/lquesada/qFT8) is source-unavailable, so it can be studied for behavior but not copied. Everything else I checked (WSJT-X, JS8Call-improved, fldigi, AndFlmsg, MSHV, QSSTV: GPL-3; ft8_lib, FT8CN, ardopcf, Pat, usb-serial-for-android: MIT; Robot36: 0BSD; Oboe: Apache-2.0; rade_c and radae: BSD-2) fits a GPL-3 app if notices are kept.
3. **The WSJT-X decoders are Fortran, and the Android NDK has no Fortran compiler.** The WSJT-X tree has 674 .f90 files against 72 C/C++ files under lib/ (my count of the [tree listing](https://github.com/WSJTX/wsjtx)). This, not licensing, is the real obstacle to "FT8 at WSJT-X sensitivity" and to Q65/FST4/JT65/JT9/MSK144. Section 2.2 compares four ways around it. The simplest working bridge today, ft8_lib, found 18 of the 30 messages WSJT-X Improved found on one busy 20 m test file ([Kholia, 2025](https://rfcorner.in/posts/ft8-decoding-challenges/)); that is one file, not a benchmark.
4. **Most keyboard modes are already ported to NDK.** [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) (GPL-3) carries an NDK/JNI copy of fldigi's PSK, Olivia, Contestia, MFSK, Thor, DominoEX, MT63 and RSID modems. It does **not** include RTTY, CW or Hellschreiber; those must come from fldigi proper. This makes Phase 2 much cheaper than the "fldigi-sized project" warning in the skill notes.
5. **Digital voice is more feasible than the plan assumed.** Two independent apps already run FreeDV RADE (a neural mode) on-device on Android, including transmit: [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) (arm64, Android 8+, USB or network rig, hamlib CAT) and [FreeDV-RADEV1-Android](https://github.com/byf3332/FreeDV-RADEV1-Android). The FreeDV project's C port, [rade_c](https://github.com/freedv/rade_c), is BSD-2 but says Android is unsupported by the core team (Linux, Windows/wine and macOS only). The RADE weights license is still unverified.
6. **Android's USB audio support is narrower than it looks, and latency depends on the phone.** The AOSP docs claim only a subset of USB Audio Class 1: PCM, 16/24/32-bit, mono or stereo, 8 to 48 kHz ([source.android.com](https://source.android.com/docs/core/audio/usb)). That covers IC-7300-class codecs, Digirig's CM108 and SignaLink in principle (unverified on the S24). USB latency "can vary tremendously" by device HAL ([Oboe #1710](https://github.com/google/oboe/issues/1710)), which matters little for 15 s slot modes but a lot for tight TX timing.
7. **Hamlib is not a drop-in on Android.** Its Android build needs API 28+ and has **no libusb** ([README.android](https://github.com/Hamlib/Hamlib/blob/master/README.android)), so serial has to be fed from Java via usb-serial-for-android anyway. For the first rigs (two IC-7300s) a small native Kotlin CI-V layer is less work than bridging Hamlib.
8. **Bluetooth audio is the weakest link.** A2DP is output-only; a microphone exists only in SCO/HFP conversational mode ([jooray gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/) and the [Android BT audio guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager)). SCO is speech-codec audio (CVSD, mSBC, LC3 per [AOSP bta_ag_sco.cc](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc)). Whether FT8-style tones survive it is untested. Bluetooth **CAT** is the easy part: the IC-705 offers SPP and GATT serial ([Icom FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs)), and qFT8 and FT8CN both use it. Matthew's IC-7300s have no Bluetooth (unverified; the IC-7300 is not listed with Bluetooth in anything I opened).

---

## 1. Where QRG is today (from the repo)

| Area | State |
|---|---|
| Release baseline | master = 0.6.5 / versionCode 37 (README). The 0.6.12 tree (JS8Call-improved all-speeds decoder, Log confirmation dialog) is on branch wip/0.6.12 and is **not proven on the air**; no APK has been built from it ([handoff](../.hermes/handoff.md)). |
| Input | Public web SDRs (KiwiSDR-style) only. Phone mic feeds the waterfall, not a decoder. USB audio routing is not implemented. |
| Decoders | FT8 via the temporary ft8_lib bridge. JS8 via JS8Call-improved (GPL-3) in the 0.6.12 tree. Everything else says "decoder unavailable". |
| UI | Main / Receive / History / Log tabs; band, mode and dial are separate; History is scoped to band+mode; Log holds only operator-confirmed QSOs with an operator-entered UTC date. |
| License | GPL-3.0-or-later, one tree, no paywall. |

**Decisions in the October plan and skill notes that this roadmap supersedes** (they should be patched when Matthew approves the scope):
- "v1 does not transmit; no CAT, no PTT" becomes "listen-only default; TX opt-in, now Phase 6".
- "Out: JT65, JT9, FST4, Q65, MSK144, FT2" and "APRS/packet: other apps cover it" become "in scope, lower priority".
- "Nobody covers both families" is wrong as of qFT8 (see 0.1).
- README still says "local-only repository; no remotes" and "This is not a transmitter". Both are stale (the repo is now on GitHub, and TX is on the roadmap).

---

## 2. Mode catalog

Columns: **Ref impl** is the best open-source starting point. **GPL-3 fit** assumes QRG stays GPL-3-or-later. **NDK** is my porting-difficulty estimate (Low = C/C++ already and few dependencies; Med = C++ entangled with a GUI or needs new glue; High = Fortran, ML runtime or large dependency). RX and TX notes are separate because TX is gated behind Phase 6.

### 2.1 WSJT family

| Mode | Ref impl and license | GPL-3 fit | NDK | RX notes | TX notes |
|---|---|---|---|---|---|
| **FT8** | [WSJT-X 3.0.2](https://wsjt.sourceforge.io/wsjtx-doc/wsjtx-main-3.0.0.html) (GPL-3, Fortran, [release notes](https://raw.githubusercontent.com/WSJTX/wsjtx/HEAD/Release_Notes.txt)); [ft8_lib](https://github.com/kgoba/ft8_lib) (MIT, C, FT8+FT4 encode and decode); [MSHV](https://github.com/LZ2HV/MSHV) (GPL-3, C++/Qt) | Yes. Keep MIT notices for ft8_lib. | ft8_lib Low (already bridged). MSHV Med. WSJT-X Fortran High (2.2). | 15 s UTC slots. ft8_lib is light but finds fewer signals (one-file test: 18 vs 30). | ft8_lib has an encoder. TX audio must start at the right slot offset; the repo notes give about 12.64 s of signal per 15 s slot. Timing and PTT are the hard part, not modulation. |
| **FT4** | Same codebases as FT8 | Yes | Same as FT8 | 7.5 s slots, so clock accuracy matters more (unverified: how much more). | Same as FT8. |
| **JT65 / JT9** | WSJT-X (jt65_decode.f90, jt9_decode.f90 present in the tree); MSHV acknowledges both | Yes | High (Fortran) or Med (MSHV). Older WSJT-X relied on a closed helper for JT65 (unverified whether any remains in 3.0.x); check at pin time. | Thin daily HF use now. | Low priority. |
| **Q65** | WSJT-X (q65_decode.f90); WSJT-X 3.0 adds QMAP and "Q65 Pileup" ([notes](https://raw.githubusercontent.com/WSJTX/wsjtx/HEAD/Release_Notes.txt)) | Yes | High (Fortran) | Mostly VHF and up and EME; HF use is niche. Long periods (60 s and up). | Defer. |
| **MSK144** | WSJT-X (mskrtd.f90) | Yes | High | VHF meteor scatter. Public HF web SDRs cannot supply 6 m or 2 m audio, so it needs the phone mic or USB audio from a rig. | Defer. |
| **WSPR** | wsprd in WSJT-X: [lib/wsprd](https://github.com/WSJTX/wsjtx/tree/HEAD/lib/wsprd) has wsprd.c, fano.c, jelinek.c and an encoder simulator, wsprsim.c (GPL-3) | Yes | Low to Med (C, needs FFTW, which is already in jniLibs per the handoff) | Excellent fit for web SDRs: 2-minute slots, very weak signals. | Beacon-style transmission. A WSPR beacon is an opt-in the operator enables, with the desktop-style watchdog and Halt safeguards; see 3.6 and section 5 (97.221). |
| **FST4 / FST4W** | WSJT-X (fst4_decode.f90); aimed at LF/MF ([notes](https://raw.githubusercontent.com/WSJTX/wsjtx/HEAD/Release_Notes.txt)) | Yes | High (Fortran) | Low value for HF-only web SDRs. | Defer. |
| **FT2** | Appears in MSHV (credits IU8LMC) and qFT8; **not** in the WSJT-X 3.0.2 notes I read. Spec and status unverified. | Unknown | Unknown | Experimental. | Defer; revisit only if a documented spec appears. |

### 2.2 The Fortran decision (applies to every WSJT-X mode except WSPR)

| Option | What it is | Evidence | Risk |
|---|---|---|---|
| A. Keep ft8_lib | MIT C library, already bridged | Decodes fast; finds fewer signals (18 vs 30, one 20 m file) | FT8 and FT4 only. Sensitivity gap stays. |
| B. Extract the MSHV engine | GPL-3 C++ (Qt) implementation of FT8, FT4, JT65, JT9, Q65, MSK144 and more, no Fortran | MSHV's FT8 engine ran on Android via SDR++Brown at about 4.5 s for a 15 s file versus about 1 s on a desktop ([Kholia](https://rfcorner.in/posts/ft8-decoding-challenges/)) | Qt entanglement (the team already built a Qt shim for JS8Call-improved). Only FT8 timing is measured. MSHV is a one-maintainer codebase (21 stars on GitHub). |
| C. Cross-compile WSJT-X Fortran with LLVM flang-new | Same decoder as desktop, all modes at once | Termux builds flang-new for Android ([build.sh](https://github.com/termux/ndk-toolchain-clang-with-flang/blob/main/build-flang.sh)); one hobby project reports a device-verified Fortran test on Android 16 arm64 ([octave-android](https://github.com/tzhazuma/octave-android)) | **Unverified for WSJT-X**: flang runtime, OpenMP, FFTW linkage and static-buffer assumptions are unknown. Do a timeboxed spike first. |
| D. Hand-port or watch a rewrite | e.g. [mfsk-core](https://github.com/jl1nie/mfsk-core), a pure-Rust library claiming FT8/FT4/FST4/WSPR/JT9/JT65 | 0 stars, license not checked, maturity unknown | Watch only. |

**Recommendation:** keep A as the shipping bridge only until the parity bar in 3.7 is met; run a 1 to 2 day spike on C (cross-compile one WSJT-X decoder and time it on the S24 against a recorded slot), and fall back to B if C stalls. **The decoder-quality bar favors the real WSJT-X engine (C) or MSHV (B) over ft8_lib for FT8/FT4**, because ft8_lib is a lightweight decoder and found fewer messages than WSJT-X Improved on the one busy-band file above. Whether ft8_lib can reach parity is decided by the corpus, not assumed; it stays acceptable only as a debug bridge until then. Do not claim WSJT-X parity until a side-by-side on the same WAV says so (this is already a rule in the repo notes).

### 2.3 JS8

| Mode | Ref impl and license | GPL-3 fit | NDK | Notes |
|---|---|---|---|---|
| **JS8 (all five speeds)** | [JS8Call-improved](https://github.com/JS8Call-improved/JS8Call-improved) (GPL-3; derived from WSJT-X per its [site](https://js8call.com/JS8Call-improved/)) | Already integrated in wip/0.6.12 | Done (needs proof on the air) | RX: finish the on-air verification listed in the handoff first. TX: the encoder lives in the same code. JS8Call's heartbeat, auto-acknowledge and relay features are **automatic transmissions**; under the 2026-12-13 decision QRG may offer them as explicit opt-ins that behave like JS8Call, where they only transmit while AUTO or the heartbeat is enabled by the operator and the idle watchdog has not fired (3.6). |

### 2.4 Keyboard modes (fldigi family)

[fldigi](https://github.com/w1hkj/fldigi) is GPL-3 (COPYING checked; this GitHub repo is labeled a SourceForge mirror, so confirm the canonical source when pinning). [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) (GPL-3) already carries an NDK/JNI copy of the fldigi modems listed in the "In AndFlmsg" column, and the Olivia, MT63 and Contestia files I opened carry GPL-3-or-later headers.

| Mode | In AndFlmsg? | Ref impl | NDK | RX / TX notes |
|---|---|---|---|---|
| **PSK31/63/125/250, QPSK** | Yes (psk/) | fldigi psk.cxx | Low | One tap-tuned carrier. TX is a simple modulator once audio and PTT exist. |
| **RTTY** (45.45 baud, 170 Hz; other shifts) | **No** | fldigi cw_rtty/rtty.cxx | Med (pull from fldigi proper) | Needs a polarity-invert control. The IC-7300 also offers FSK keying through serial (USB Keying (RTTY) = RTS in the [AA2MF IC-7300 setup sheet](https://www.sparc-club.org/wp-content/uploads/2020/09/IC-7300-FSK-USB-SETUP-AA2MF.pdf)); AFSK over audio is simpler. |
| **Olivia, Contestia** | Yes (olivia/, contestia/) | fldigi | Low to Med | Weak-signal keyboard modes; common on 20 m and 40 m. |
| **MFSK (4 to 128), Thor, DominoEX** | Yes (mfsk/, thor/, dominoex/) | fldigi | Low to Med | Image-carrying MFSK variants exist; skip pictures at first. |
| **MT63** | Yes (mt63/) | fldigi (Pawel Jalocha's original, SP9VRC) | Med | Wide (up to 2 kHz variants), so show occupied bandwidth (section 5). |
| **Hellschreiber** | **No** | fldigi feld/feld.cxx | Med | Displays glyph pixels, not text; needs an image-style pane. |
| **RSID (mode auto-ID)** | Yes (rsid/) | fldigi | Low | Gives the "mode label with a reason" feature for free on fldigi modes. |
| *Optional later:* IFKP, FSQ, WSQ, Throb, NAVTEX, WEFAX | No | fldigi has all of them (tree listing) | Med | Only if asked. |

### 2.5 CW

| Mode | Ref impl and license | GPL-3 fit | NDK | Notes |
|---|---|---|---|---|
| **CW decode** | fldigi cw_rtty/cw.cxx (GPL-3); or a small own decoder (the repo notes already specify one: narrow envelope, element clustering, WPM lock about 5 to 40) | Yes | Low | Auto-decode is only "good enough"; require a stable WPM estimate before showing text. |
| **CW send** | Own sidetone generator for audio; or serial keying (IC-7300 menu has "USB Keying (CW)" = RTS per the AA2MF sheet); or a CI-V CW-message command (unverified; check the IC-7300 CI-V reference) | Yes | Low | Sidetone must never leak into the TX audio path unless the operator chose it. |

### 2.6 SSTV

| Mode | Ref impl and license | GPL-3 fit | NDK | Notes |
|---|---|---|---|---|
| **SSTV RX** | [Robot36](https://github.com/xdsopl/robot36) (0BSD; Java Android app). Decodes Robot 36/72, PD 50 to 290, Martin 1/2, Scottie 1/2/DX, Wraase SC2-180 with automatic mode detection ([overview](https://deepwiki.com/xdsopl/robot36)). [QSSTV](https://github.com/ON4QZ/QSSTV) (GPL-3, Qt) also does TX. MMSSTV is closed. | Yes | Low (DSP is plain code; port or call it from Kotlin) | Needs an image pane. Identify by VIS code, confirmed against a published spec before shipping. |
| **SSTV TX** | Write our own from the published mode specs, or study QSSTV | Yes | Low to Med | Image emission is restricted to certain segments (97.305(c)); see section 5. |

### 2.7 VHF packet and APRS

| Mode | Ref impl and license | GPL-3 fit | NDK | Notes |
|---|---|---|---|---|
| **AFSK 1200 (APRS)** | [Dire Wolf](https://github.com/wb2osz/direwolf) (C; source header says GPL **v2 or later**); [multimon-ng](https://github.com/EliasOenal/multimon-ng) (header says "any later version"); [APRSdroid](https://github.com/ge0rg/aprsdroid) (Scala; README says GPLv2; has an in-app AFSK demodulator, Bluetooth TNC and USB TNC code, KISS) | Dire Wolf and multimon-ng: yes. **APRSdroid: no, unless its files say "or later"; check headers before copying anything.** | Low to Med | Needs FM discriminator audio from a VHF radio or HT through USB audio or mic. HF web SDRs cannot supply it (KiwiSDR-class receivers are HF). |
| **9600 baud (G3RUH)** | Dire Wolf | Yes | Med | Needs wide, unfiltered discriminator audio. Voice-path audio from many rigs will not work (unverified per rig). Needs 48 kHz input. |
| **HF 300 baud packet** | Dire Wolf | Yes | Low | Works through an SSB audio path. |

The existing Android APRS ecosystem (APRSdroid, [codec2_talkie](https://github.com/sh123/codec2_talkie) with Bluetooth/BLE/USB/TCP KISS) shows that Bluetooth SPP KISS TNCs are a proven pattern. Both are GPL-2.0 as listed by GitHub, so treat them as references, not code sources.

### 2.8 Digital voice (FreeDV)

| Mode | Ref impl and license | GPL-3 fit | NDK | Notes |
|---|---|---|---|---|
| **FreeDV 700D/700E (Codec2)** | [codec2](https://github.com/drowe67/codec2) (LGPL-2.1) | The October plan relies on LGPL-2.1 section 3, which lets a distributor relicense its copy under GPL; I did not re-verify that wording, so confirm before shipping. | Low to Med (C) | Audio-out mode, so mic and speaker rules apply: no mic open while playing decoded voice. |
| **RADE (V1, V2 experimental)** | [radae](https://github.com/drowe67/radae) (BSD-2, Python and PyTorch reference); [rade_c](https://github.com/freedv/rade_c) (BSD-2, C port, builds neural vocoder FARGAN from Opus); Android proofs: [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) (LGPL-2.1), [FreeDV-RADEV1-Android](https://github.com/byf3332/FreeDV-RADEV1-Android) (BSD-2) | Code: yes. **Weights license unverified.** | Med to High (neural inference on CPU; proven by two apps on arm64) | RX and TX both demonstrated by others. TX needs a mic (phone or Bluetooth headset mic), so it is the mode where "mic is hot" safety matters most. |
| *freedv-gui (desktop app)* | GitHub reports license as NOASSERTION; the plan says LGPL-2.1; unverified | n/a | n/a | Reference for the FreeDV Reporter protocol only. |

### 2.9 Winlink-type and proprietary modes (notes only)

| Mode | Status | Position |
|---|---|---|
| **VARA HF/FM** | Closed-source **shareware** ("try before you buy", no modification) per its [terms](https://varamodem.com/wp-content/uploads/2026/04/Terms-of-use.pdf). | Do not implement or bundle. At most, recognize by bandwidth/waterfall and label "VARA (proprietary, not decoded)". |
| **ARDOP** | [ardopcf](https://github.com/pflarue/ardop) is MIT, C, with a public spec ([ARDOP_Specification_20171127.pdf](https://github.com/pflarue/ardop/tree/HEAD/docs)). The maintainers ask that the "ardop" name not be used for incompatible software. | Technically portable. But it is an **ARQ** protocol: the station transmits acknowledgments automatically in response to received frames. That is a form of automated transmission, so it is an opt-in the operator arms for a session, with the desktop-style safeguards (3.6). Not before Phase 5, and only with an explicit operator-armed session design. |
| **Pat / Winlink client** | [Pat](https://github.com/la5nta/pat) (MIT, Go) | Out of scope for the decoder roadmap. Notes only. |
| **PACTOR** | Proprietary (modem hardware); I did not open a license source, so this is **unverified**. | Do not implement. |

---

## 3. Architecture

### 3.1 Layers

```
 AudioSource (RX)            DecoderHost                 UI (tabs)
 ┌──────────────┐  PCM+meta  ┌─────────────────────┐    ┌──────────────┐
 │ WebSdrSource │──────────▶│ Resampler (per modem)│    │ Waterfall    │◀─ shared FFT
 │ PhoneMic     │            │ SlotScheduler (UTC)  │───▶│ Receive list │
 │ UsbAudio     │            │ Modem plugins        │    │ History/Log  │
 │ BluetoothSco │            └─────────────────────┘    └──────────────┘
 │ FileReplay   │                    │ events                   │ operator actions only
 └──────────────┘                    ▼                          ▼
                              Decode events          TxController ──▶ AudioSink (USB/BT)
 RigControl (CAT, PTT) ◀──── OperatorAction token ───┘              └▶ PTT driver (CAT/RTS/DTR/none)
```

### 3.2 Common audio input abstraction

One interface, many sources, so every decoder sees the same thing:

- **AudioSource** exposes: kind (web SDR, phone mic, USB audio, Bluetooth SCO, file replay), native sample rate, channel layout, and a stream of PCM chunks.
- Every chunk carries **sample position** (a running sample counter), **monotonic capture time**, and a **clock-quality tag** (for example NTP-synced phone clock, GPS, unknown). The repo's existing rule stays: callback arrival time is not the PCM sample time (web SDR transport delay is unmeasured).
- **Replay source** feeds recorded WAV slots through the exact live path. The repo already requires fixtures to decode in the native lib before a mode is "in"; keep that.
- Resampling happens once, at the edge of each modem (WSJT modes use 12 kHz in the ft8_lib test output above; other modems have their own rates, unverified). Oboe can deliver 48 kHz from USB devices and resample; do the DSP-grade resample in native code.
- The existing Kiwi PCM resampling-phase fix stays in the web SDR source, not in decoders.

### 3.3 Pluggable decoder and modem interface

Three decode shapes cover the catalog; each modem is a plugin that declares which one it is:

| Shape | Examples | Needs from the host |
|---|---|---|
| **Slot decoder** | FT8, FT4, JS8 (five speeds), WSPR, Q65, FST4 | UTC slot schedule, a window of PCM per slot, wideband (whole passband), a worker per speed or mode |
| **Stream decoder** | PSK, RTTY, Olivia, Contestia, MFSK, Thor, DominoEX, MT63, CW, Hell | Continuous PCM, a **carrier cursor** (tap-to-tune on the waterfall), RSID as optional auto-ID |
| **Image / packet decoder** | SSTV, APRS AFSK | Continuous PCM, VIS or sync trigger, an image pane or packet log |

Each plugin also declares: sample rate, bandwidth, TX capability (**none by default**), and CPU budget. A matching **Modulator** interface (message in, PCM out) is added only in Phase 6. Decode results keep the repo's existing honesty rules: unverified text is labeled; no invented SNR, DT or sender.

CPU budget is a real constraint: JS8 already runs five speeds in parallel, and the October notes say one slow worker must not block the others. A host-level scheduler should cap concurrent decoders and show the operator what is running.

### 3.4 Shared waterfall

Keep the single 0 to 3000 Hz waterfall (1024 bins) as one shared FFT pipeline fed by whatever AudioSource is active. Add: a carrier cursor for stream modes, slot ticks only when a slotted mode is selected, and a bandwidth overlay for the selected mode. The band strip, History and Log stay mode-agnostic.

### 3.5 Time sync

| Need | What the sources say | Plan |
|---|---|---|
| WSJT-family RX | The WSJT-X 3.0.0 [user guide](https://wsjt.sourceforge.io/wsjtx-doc/wsjtx-main-3.0.0.html) requires the computer clock to be within **±1 second of UTC**. | Phone clock is usually enough if network time is on. Android's automatic time prefers NTP over NITZ on Android 12+ ([AOSP time source](https://source.android.com/docs/core/connect/time-source)) and uses SNTP ([network time detection](https://source.android.com/docs/core/connect/time/network-time-detection)). |
| Clock quality display | The phone clock offset and the **SDR transport delay** are separate unknowns (existing repo rule). | Show "clock: NTP / GPS / unknown"; allow a manual nudge; do not decode slot modes with "clock unknown". Measure own NTP offset at app start rather than trusting the system clock blindly. |
| Web SDR sample time | KiwiSDR can attach GNSS timestamps in IQ recordings ([kiwiclient docs](https://github.com/jks-prv/kiwiclient)). Whether public Kiwis expose usable timestamps to audio-mode clients is **unverified**. | Research spike: if available, use it to measure true transport delay on live Kiwis. |
| TX | WSJT-X states the RX requirement only. A tighter TX window is likely (FT4 especially) but I have no cited number. **Unverified.** | Require a recent NTP check or GPS fix before enabling TX, and show clock offset in the TX screen. Pick the threshold after measuring. |
| USB audio path | USB codec latency is typically tens of ms (unverified); negligible against ±1 s. | Measure once with a loopback test per rig. |

### 3.6 Transmit safety layer (TX phase design constraints)

**Policy (Matthew, 2026-12-13):** match the desktop apps, as opt-in features. Listen-only is the default and transmit stays off until the operator enables it. Auto-sequencing, JS8 auto-reply and heartbeat, and CQ/WSPR beacons are then available as explicit opt-ins with the same behavior and safeguards the desktop apps use. The earlier rule ("only an explicit operator tap keys TX") is retired.

**What the desktop apps actually do (checked 2026-12-13):**

| App | Control | Behavior | Source |
|---|---|---|---|
| WSJT-X | **Enable Tx** | A separate TX-enable state. Transmission starts at the proper time only while it is active. Double-clicking a decoded call sets TX enable **only if** the option "Double-click on call sets Tx enable" is checked. | [WSJT-X guide](https://wsjt.sourceforge.io/wsjtx-doc/wsjtx-main-3.0.0.html), section 9 tutorial |
| WSJT-X | **Auto Seq** | Operator aid. "When Auto-Seq is enabled, the program de-activates Enable Tx at the end of each QSO. WSJT-X will not make consecutive, fully automated QSOs." | guide section 10.3 |
| WSJT-X | **Halt Tx** | Stops the transmission (also the Tune test transmission). | guide, Tune/Halt Tx text; button in [mainwindow.ui](https://github.com/WSJTX/wsjtx/blob/HEAD/widgets/mainwindow.ui) |
| WSJT-X | **TX watchdog** | Setting "Tx watchdog" in minutes; source default is 6. It counts idle minutes and, once the limit is reached, disables transmit ("Runaway Tx watchdog"). It is not applied in WSPR or FST4W. The countdown only runs while Enable Tx is active. A separate tune watchdog (default 90 s) stops Tune. | [Configuration.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/Configuration.cpp), [mainwindow.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/widgets/mainwindow.cpp), [status bar doc](https://github.com/WSJTX/wsjtx/blob/HEAD/doc/user_guide/en/controls-functions-status-bar.adoc) |
| WSJT-X | Wait and Reply / Wait and Call / Wait and Pounce | Optional features; when enabled, DX Call and Enable Tx turn yellow "to warn you that an automatic transmission may occur". | guide section 10.4 |
| JS8Call-improved | **AUTO** (auto-reply) | Directed queries (SNR?, GRID?, relay, etc.) are answered automatically **if** AUTO is enabled by the operator. | [JS8Call user guide](https://js8call.com/JS8Call-improved/d6/d14/md_docs_2user__guide_2JS8Call__User__Guide.html) |
| JS8Call-improved | Heartbeat | "HB off by default"; an idle timer can disable heartbeat after no mouse or keyboard movement. | JS8Call user guide |
| JS8Call-improved | **TX idle watchdog** | Setting "TxIdleWatchdog", source default 60 (minutes). When it fires it stops TX and turns off auto-reply, heartbeat and CQ; any key or mouse press resets it. Transmit also requires the TX-monitor button to be on (ensureCanTransmit). | [JS8_UI/mainwindow.cpp](https://github.com/JS8Call-improved/JS8Call-improved/blob/HEAD/JS8_UI/mainwindow.cpp), [Configuration.cpp](https://github.com/JS8Call-improved/JS8Call-improved/blob/HEAD/JS8_UI/Configuration.cpp) |
| fldigi | Not researched for this revision | Keyboard modes are operator-typed; its TX controls and any automatic modes are **unverified** here. | none |

**What QRG copies:**

- **TX is a separate, visible state.** A transmit master switch (like JS8Call's TX monitor / WSJT-X Enable Tx) is off at every start and after a crash or restart. Enabling transmit is an explicit operator action. Listen-only is the default.
- **A decode alone never enables TX.** A received decode can advance an already-enabled, operator-armed sequence (auto-sequencing, JS8 AUTO reply), exactly as the desktop apps do; it cannot turn TX on by itself. Double-tap-to-reply exists only if the operator turns on that option.
- **Opt-in automation list:** FT8/FT4 auto-sequencing (ends with TX disabled at the end of each QSO, as WSJT-X does), JS8 AUTO replies and heartbeat (heartbeat off by default), repeated CQ, WSPR beacon. Each is off until enabled, and each shows clearly when it is armed.
- **Idle TX watchdog:** configurable minutes, with a visible countdown; when it fires it stops TX and disarms auto-reply, heartbeat and CQ, as JS8Call does. Default values: start from the desktop defaults (WSJT-X 6 min, JS8Call 60 min) and let Matthew pick per mode.
- **Halt TX:** always visible, stops TX immediately and releases PTT, and disarms automation.
- **QRG-specific platform safeguards** (phone-specific, on top of the desktop behavior): PTT released on USB detach, Bluetooth drop, audio underrun, app crash or process death; a maximum single-transmission duration per mode; and the rig's own time-out timer as the backstop (the IC-7300 has a Time-Out Timer setting, visible in the AA2MF sheet).
- **TxController is still the only code that can call setPtt(true),** and it checks the TX-enabled state, the watchdog and Halt every time. This is an implementation guard, not a per-transmission tap requirement.
- **Audio hygiene:** the TX audio path carries only QRG's modulator. Android system and other-app sounds must not reach the USB audio device while PTT is down. Whether notification sounds route to a USB codec by default is **unverified** (the [Oboe guide](https://android.googlesource.com/platform/external/oboe/+/refs/heads/master/docs/FullGuide.md) says other apps' sounds still play when an exclusive stream is open); test it and consider requesting exclusive access to the endpoint.
- **Level control:** the app volume sets drive into the rig; FT8CN users tune the volume slider until ALC reads zero ([user report](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn)). Provide a calibrated output slider and a tune tone, with a warning, not a block.
- **Log:** transmitted messages are recorded locally; the confirmed-QSO log stays operator-confirmed.

### 3.7 Decoder test harness and regression benchmark (Phase 1; blocks new modes)

**Principle:** decoders must be fixed and robust. A mode ships only when its decoder matches the desktop reference on decode count and accuracy over real on-air recordings, including hard cases. Synthetic fixtures stay as unit tests but do not count as proof.

**Corpus.**
- Real on-air recordings (WAV) per mode, captured from public web SDRs and from Matthew's own radios where possible, with the source, dial, band, UTC and input path recorded.
- Case tags per recording: **normal**, **weak** (near the mode's threshold), **crowded band** (many overlapping signals), **QSB/fading**, **drift/Doppler**, **off-frequency or mistuned**, **interference/QRM**, and **transport artifacts** (packet jitter, dropouts, resampling edges from web SDR or USB audio).
- Synthetic cases (known encoder output, added noise, controlled drift) are kept for unit tests and for measuring the sensitivity curve, but are reported separately from on-air results.
- Size target: start with at least 20 on-air recordings per mode across the tags, and grow it; the exact count is a judgment call to revisit after the first pass.
- Licensing: recordings of amateur transmissions are fine to keep privately; redistribution terms for recordings from third-party receivers are **unverified**, so keep the corpus out of any public release until checked.

**Ground truth.**
- Run the pinned desktop reference on the identical WAV: WSJT-X (pinned release, e.g. 3.0.2, command-line decoder jt9) for FT8/FT4/WSPR and the other WSJT modes; JS8Call-improved for each JS8 speed; fldigi for the keyboard modes and CW. Record the reference version and settings.
- Ground truth is "what the reference decoded", plus manual review of disagreements. For keyboard modes, exact text matching is not meaningful, so use character error rate against a reference transcript. For CW, fldigi's decoder is itself only approximate, so manual transcripts are needed for part of the corpus.
- Weak-signal messages that the reference misses but QRG decodes are **not** counted as false unless a human or a second reference says they are wrong; they are listed for review.

**Metrics, per mode and per case tag.**
- Decode recall: QRG decodes that match the reference, divided by reference decodes.
- False decodes: QRG outputs not in the reference and not confirmed by review (wrong callsign, garbage text, phantom signal).
- Accuracy of reported fields (SNR, DT, audio frequency) where the mode reports them.
- Runtime on the host and on the phone, against the slot budget.
- Determinism: same input gives the same output.

**Proposed thresholds (starting points, to be tuned with Matthew; not measurements):**

| Mode group | Decode recall vs reference | False decodes | Notes |
|---|---|---|---|
| FT8, FT4 | at least 98% overall; no tag below 95% | 0 unreviewed false decodes on the corpus | Reference: WSJT-X at the same depth setting |
| JS8 (each speed separately) | at least 98% overall; no tag below 95% | 0 unreviewed | Each speed needs its own corpus |
| WSPR | at least 98% | 0 unreviewed | Reference: wsprd |
| CW, PSK31, RTTY and other keyboard modes | character error rate no worse than the fldigi reference on the same recording, by a set margin | garbled output counted via character error rate | Copy quality, not message count |
| SSTV | image similarity vs reference decoder; VIS identification correct | wrong mode identified counts as a failure | Compare against Robot36/QSSTV output |

**Runs and CI.**
- **Host-side:** the same native decoder sources built for Linux, run over the corpus by a script that writes a machine-readable report (per recording, per tag, per mode) and compares with a stored baseline. Any drop in recall or rise in false decodes fails the run.
- **CI:** run the host benchmark on every change to decoder, audio-capture or resampling code. The GitHub repo is private; whether GitHub Actions minutes or a self-hosted runner on Matthew's machines is preferred is open (section 7).
- **On-phone parity:** run the same corpus through the phone build (JNI, real sample-rate conversion, real capture path via the replay source) and require the same decodes as the host run, within the thresholds, plus a timing check that the worst-case decode finishes before the next slot. A host pass does not replace the phone pass, and a phone pass does not replace a live on-air check on the installed build (existing repo rule).
- **Regression ownership:** every fixed decoder bug adds its recording to the corpus.

**Consequence for the FT8/FT4 decoder choice:** the bar favors the real WSJT-X engine or the MSHV engine over ft8_lib, which found 18 of 30 messages on one busy 20 m file ([Kholia](https://rfcorner.in/posts/ft8-decoding-challenges/)). ft8_lib stays only as a temporary bridge until the corpus shows otherwise.

---

## 4. Android radio I/O feasibility

### 4.1 USB audio (RX and TX audio)

| Item | Finding |
|---|---|
| Class support | Android 5.0+ supports a **subset of USB Audio Class 1**: host mode, PCM, 16/24/32-bit, mono or stereo, rates 8/11.025/12/16/22.05/24/32/44.1/48 kHz ([AOSP](https://source.android.com/docs/core/audio/usb)). |
| API | Use [Oboe](https://github.com/google/oboe) (Apache-2.0) over AAudio; select the device with setDeviceId from AudioDeviceInfo ids; exclusive sharing needs API 26+ ([Oboe guide](https://android.googlesource.com/platform/external/oboe/+/refs/heads/master/docs/FullGuide.md)). AudioDeviceInfo reports supported sample rates, so read it instead of assuming 48 kHz. |
| Latency | "Can vary tremendously": a direct-to-DSP path on some Qualcomm phones, a slower legacy HAL on others ([Oboe #1710](https://github.com/google/oboe/issues/1710)). Not critical for 15 s slot modes; matters for TX start timing. Measure on the S24 (the US model is Qualcomm-based, unverified). |
| Real interfaces | **Digirig Mobile** is a USB hub with a CM108 sound card and a CP2102 serial port, with hardware PTT ([Digirig](https://digirig.net/getting-started-with-digirig-mobile/)); its sound card is recognized by Android and works with any app via VOX, with RTS PTT supported by several apps ([Digirig forum](https://forum.digirig.net/t/android-software/141)). **SignaLink USB** is audio only: no CAT, relay PTT with an adjustable "Auto-PTT" delay ([FAQ](https://tigertronics.com/slusbfaq.htm), [product page](https://tigertronics.com/slusbmain.htm)). **IC-7300** exposes a CP210x serial port ([AA2MF sheet](https://www.sparc-club.org/wp-content/uploads/2020/09/IC-7300-FSK-USB-SETUP-AA2MF.pdf)) plus a USB audio codec (codec sample rates unverified; read them from the S24). |
| Two rigs | Matthew has two IC-7300s. Two identical "USB Audio CODEC" names on one phone need disambiguation by device id and USB serial; behavior with two codecs plus two CP210x on one hub is **unverified** (power and hub support too). Good test bench: radio A to a dummy load, radio B receiving. |
| Power | One USB-C port feeds both the radio and charging; needs a hub with PD pass-through. **Unverified** on the S24. |
| Background | Capturing needs RECORD_AUDIO plus a foreground service of type microphone; Android's while-in-use rule means it cannot be started from the background ([FGS types](https://developer.android.com/develop/background-work/services/fgs/service-types)). USB/BT peripheral access fits type connectedDevice. This hits the repo's known open item (receive survival across Home/process death). |

### 4.2 USB serial for CAT, CI-V and PTT

- **[usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)** (MIT, v3.12.0 per its README) is the standard library: FTDI, Prolific PL2303, Silabs CP210x, Qinheng CH340/CH341 and generic CDC/ACM (including CH343/CH9102), no root, no kernel drivers. That covers IC-7300 (CP210x), Digirig (CP2102) and typical CAT cables.
- **IC-7300 CI-V settings** that matter (from the [AA2MF sheet](https://www.sparc-club.org/wp-content/uploads/2020/09/IC-7300-FSK-USB-SETUP-AA2MF.pdf)): CI-V address 94h, CI-V USB baud rate, "CI-V USB Echo Back", "CI-V USB Port" set to Unlink from Remote, and "USB Serial Function > CI-V USB Send" which can select DTR (or RTS) as a PTT line. A first-run wizard should read and display these settings and explain what to change on the rig. The CI-V PTT command itself (my recollection: 1C 00 xx) must be confirmed against the Icom CI-V reference before coding.
- **Rig protocol layer:** write a small Kotlin layer (frequency, mode, PTT, optional meter reads) with Icom CI-V first. FT8CN is MIT and supports many rigs over USB, Bluetooth and WiFi ([forum](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn)); its rig code is a convenient reference and can be reused with notices. Hamlib has no Android libusb ([README.android](https://github.com/Hamlib/Hamlib/blob/master/README.android)), so using it means writing the same Java serial bridge plus the native glue.
- **Read-only CAT first:** reading VFO frequency and mode needs no transmit capability, removes manual dial entry for real rigs, and is the first thing to try on the IC-7300.

**PTT methods**

| Method | How | Notes |
|---|---|---|
| CAT command | CI-V (and Yaesu/Kenwood/Elecraft equivalents) | Latched in the rig: if the phone dies, the rig keeps transmitting until its own timeout. Pair with the rig's time-out timer. |
| RTS/DTR line | usb-serial-for-android setRTS/setDTR on CP210x/FTDI/CH34x ports (Digirig, IC-7300 DTR option) | Drops when the cable is pulled; simplest and common on Android ([Digirig forum](https://forum.digirig.net/t/android-software/141)). Capability varies by chip (the library has a feature matrix; check the chip). |
| VOX / interface auto-PTT | The rig or interface keys from audio (SignaLink relay, rig VOX) | No control line, so QRG cannot confirm PTT state; the TX audio itself becomes the key. Treat the first audio sample as the keying action and prepend a short silence. |
| Bluetooth CAT | SPP or BLE serial to the rig (IC-705) | Same CI-V bytes; link drops are the main risk. |

### 4.3 Bluetooth audio and CAT

| Topic | Finding |
|---|---|
| A2DP | Output only. A microphone exists only in conversational mode (SCO or LE Audio) ([gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/)). So a Bluetooth link can carry RX audio **to the phone only through SCO/HFP**, not A2DP. |
| API | From Android 13 apps must move from startBluetoothSco/setBluetoothScoOn to setCommunicationDevice ([guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager)). |
| Codecs | The Android stack knows CVSD, mSBC and LC3 for SCO ([AOSP](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc)). The usual figures are 8 kHz mono for CVSD and 16 kHz for mSBC (from the Bluetooth HFP spec; **unverified here**). That is enough bandwidth in principle for 200 to 3000 Hz tones but speech processing (AGC, noise suppression, band limiting) may smear weak digital signals. **Untested for FT8-class modes.** |
| Radios | IC-705: Bluetooth 4.2 with HFP, HSP, SPP and GATT serial, up to 4 paired devices plus one headset ([Icom FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs)). A user reports using FT8CN with an IC-705 over both Bluetooth and USB ([forum](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn)); which parts (CAT vs audio) ran over Bluetooth is not stated. |
| Permissions | Bluetooth connect/scan permissions are runtime permissions on Android 12+ (see the FGS prerequisites page). |
| Verdict | Bluetooth **CAT** (SPP/BLE) is realistic in Phase 7. Bluetooth **audio** for weak-signal digital modes is a stretch goal that needs a measured test (record an FT8 slot through SCO, count decodes versus the same slot over USB). It must never be the only path for any mode. |

### 4.4 Network rigs (cheap wins)

qFT8 lists Icom LAN, Kenwood LAN, Elecraft K4 Ethernet, FlexRadio SmartSDR, TCI, rigctl, FLrig XML-RPC and SDR++ among its network options. For QRG, a **rigctl-protocol client** and a **FLrig client** are small text protocols and could cover many rigs without Android-side USB. Audio still needs its own path (network audio or USB), so treat these as CAT-only helpers at first.

### 4.5 Existing Android apps and what they prove

| App | License | What it proves |
|---|---|---|
| [FT8CN](https://github.com/N0BOY/FT8CN) (BG7YOZ, hosted by N0BOY) | MIT | FT8 RX and TX on Android with CAT over USB, Bluetooth and WiFi for many rigs; users report both success (IC-705 on phone and tablet) and failures on other radios. |
| [qFT8](https://qft8.com/) (HB9IPH) | Closed (all rights reserved) | Broad rig coverage, 281 modes, KiwiSDR listening in one app: the feature bar to meet. Studying behavior is fine; copying code is not. |
| [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) (VK2ETA) | GPL-3 | fldigi modems (PSK, Olivia, MT63, MFSK, Thor, DominoEX, Contestia) run on Android; Digirig RTS PTT works with it ([forum](https://forum.digirig.net/t/android-software/141)). |
| [APRSdroid](https://github.com/ge0rg/aprsdroid) | GPL-2.0 | In-app AFSK1200 demodulator, Bluetooth and USB TNC support. A fork adds RTS PTT but has no releases ([forum](https://forum.digirig.net/t/android-software/141)). |
| [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) | LGPL-2.1 | Neural digital voice RX and TX on arm64 with USB rig, Icom network, and hamlib CAT. |

---

## 5. Regulatory notes (47 CFR Part 97, US)

I read the current text through the [eCFR](https://www.ecfr.gov/current/title-47/part-97) (versioner query dated 2026-12-01). This section is short on purpose. It is not legal advice, it covers the US only (QRG will be used elsewhere), and it only applies to **transmitting**; I did not research anything about receive-only use.

| Section | What it says, in short | What it means for QRG |
|---|---|---|
| [§97.3(a)(6)](https://www.ecfr.gov/current/title-47/part-97/section-97.3) and (a)(31) | "Automatic control" means compliance is achieved without the control operator at a control point; "local control" means a control operator directly manipulates the station. | A phone app with the operator present and using it is local control. |
| [§97.109(a)-(d)](https://www.ecfr.gov/current/title-47/part-97/section-97.109) | Each station needs a control point. Only stations "specifically designated elsewhere in this part" may be automatically controlled. | Software that sends without the operator at the controls must fit a designated category. |
| [§97.221(b)-(c)](https://www.ecfr.gov/current/title-47/part-97/section-97.221) | An automatically controlled station may transmit RTTY/data on 6 m and shorter, and in listed HF segments (for example 28.120 to 28.189, 21.090 to 21.100, 14.0950 to 14.0995, 14.1005 to 14.112, 10.140 to 10.150, 7.100 to 7.105, 3.585 to 3.600 MHz). Elsewhere only in response to interrogation by a locally or remotely controlled station, and no transmission over 500 Hz bandwidth. | Relevant to unattended operation: an unattended QRG would have to fit these segments. It does **not** forbid auto-sequencing while the operator is present. FT8 and JS8 calling frequencies are mostly outside these segments, so unattended beacons or auto-replies there are a problem. |
| [§97.305(c)](https://www.ecfr.gov/current/title-47/part-97/section-97.305) and [§97.307(f)](https://www.ecfr.gov/current/title-47/part-97/section-97.307) | Which emission types are authorized by band; per-band standards. In the 80 m and 40 m rows I read, RTTY/data are limited by (f)(3): only "specified digital codes" with an authorized bandwidth of **2.8 kHz** (except 2200 m and 630 m). Phone and image have their own segments and rows. | QRG should show each mode's occupied bandwidth and warn when it exceeds the limit for the band and segment (warn, do not block). I did not read every band row; look up the exact paragraph per band before shipping any automated check. |
| [§97.309](https://www.ecfr.gov/current/title-47/part-97/section-97.309) | (a)(4): any technique "whose technical characteristics have been documented publicly" (CLOVER, G-TOR, PACTOR are named) may be used. (b): unspecified codes are allowed in limited cases but must not be used to obscure meaning. | Public specs matter: FT8, JS8, PSK, Olivia and others have public documentation. A mode with no public spec should be noted as such. |
| [§97.113(a)(4)](https://www.ecfr.gov/current/title-47/part-97/section-97.113) | Messages "encoded for the purpose of obscuring their meaning" are prohibited, with exceptions elsewhere in the part. | Do not add encryption or obfuscation to any on-air payload. Codec2/RADE compress speech; they are not privacy modes. |
| [§97.119](https://www.ecfr.gov/current/title-47/part-97/section-97.119) | Transmit your call sign at the end of each communication and at least every 10 minutes during one; allowed methods depend on emission type (RTTY/data may ID in RTTY using a specified code). | Offer an ID reminder or timer; do not claim the app handles identification for the operator. |

---

## 6. Phased plan (revised 2026-12-13 for Matthew's priorities)

Sizing is relative (S, M, L), not calendar time. **Gate for every mode:** it is "in" only after it passes the decoder harness in 3.7 (host run, on-phone parity, then a live on-air check on the installed build). Phase 1 builds that harness, and no new mode is added before it exists and the existing FT8 and JS8 decoders have been measured with it.

**Mode order.** Matthew's priority is JS8, then CW, then PSK31, "basically in order of popularity", after the platform and FT8 base. The rest follows roughly by popularity. The only activity data I could read is [PSK Reporter statistics](https://pskreporter.info/stats), "Modes over last 2 hours" (read 2026-12-13, about 21:35 ET): FT8 2,121,916; WSPR 78,927; JS8 22,078; FT4 19,618; MSK144 9,694; CW 7,228; VARAC 2,786; then small numbers for FreeDV (202), PSK31 (86), RTTY (15), JT65 (15), Olivia (2). PSK Reporter counts automated spot reports, so modes that are spotted automatically (FT8, WSPR, FT4, JS8) are heavily over-represented and keyboard/CW modes are under-counted. It therefore supports FT8 as the base but does **not** establish the order of JS8, CW, PSK31, RTTY and Olivia. **Beyond Matthew's three named modes, the order below is by judgment.**

**Phase 0: Finish what is already started (S)**
- Resolve the open handoff items: read back what is installed on the S24, run clean :app:testDebugUnitTest plus assembleDebug, prove live 40 m JS8 receive and the Log confirmation dialog on the installed build. wip/0.6.12 stays the home of the unproven decoder until the S24 is attached; merge only when Matthew says so.
- Update README and the October plan for the new scope (3 stale statements, see section 1).

**Phase 1: Platform, FT8 base, and the decoder harness (L)**
- Audio input abstraction with a replay source (3.2) and the plugin interface (3.3); move FT8 and JS8 behind it with no behavior change.
- **Decoder harness (3.7):** corpus, ground truth from desktop references, host runner, CI, on-phone parity. Blocks all new modes.
- Read-only rig link: USB audio RX plus CI-V frequency/mode read from an IC-7300 (4.1, 4.2). No transmit code.
- Time-sync service with clock quality display (3.5).
- Decoder spike (2.2 option C, 1 to 2 days) and decision, MSHV as fallback; then FT8 at WSJT-X-level parity on the corpus.
- *Why:* everything else builds on this, and the quality bar has to exist before more modes are added.

**Phase 2: JS8, finished (M)**
- Take the wip/0.6.12 JS8Call-improved all-speeds decoder through the harness for all five speeds, fix what the corpus exposes, and prove live on-air receive.
- Multi-frame JS8 message reconstruction (listed as not implemented in the handoff).

**Phase 3: CW (M)**
- CW decode (fldigi cw_rtty/cw.cxx or own decoder), WPM estimate, and copy-quality scoring against manual transcripts (3.7). CW send comes with transmit in the TX phase.

**Phase 4: PSK31 (M)**
- PSK31 first (PSK63/QPSK as cheap follow-ons), from the AndFlmsg/fldigi PSK modem; carrier cursor on the waterfall; scrolling text pane.

**Phase 5: The rest, roughly by popularity (L)**
- Suggested order, by judgment: RTTY, then FT4 and WSPR (FT4 rides on the FT8 decoder work; WSPR uses the C wsprd), then Olivia (and Contestia), then the remaining fldigi modes (MFSK, Thor, DominoEX, MT63, Hell, RSID), then SSTV, then FreeDV/RADE receive.
- JT65, JT9, Q65, FST4/FST4W only if the Fortran/MSHV route makes them cheap.
- **VHF modes (APRS, MSK144) are skipped until a VHF audio path exists** (default).

**Phase 6: Transmit, opt-in (L)**
- Transmit master switch, TxController, idle TX watchdog, Halt TX, opt-in automation as in 3.6; PTT drivers: CAT, RTS/DTR, VOX/none.
- USB audio output, calibrated level, tune tone, dummy-load test mode; bench checks from the hardware matrix (section 6.1).
- Order follows the receive order: FT8, JS8, CW, PSK31, then the rest.
- *Why TX is not earlier:* it adds safety obligations and needs decoders that already meet the quality bar. Read-only CAT in Phase 1 de-risks the radio side early.

**Phase 7: Stretch (S to L each)**
- **Bluetooth CAT first (SPP/BLE, e.g. IC-705); Bluetooth audio stays experimental** (default).
- Network rig clients (rigctl, FLrig, Icom LAN).
- RADE or FreeDV TX; ARDOP only with an operator-armed ARQ session.
- More rigs (Yaesu/Kenwood/Elecraft ASCII CAT).
- Optional: map, full-band chart, PSK Reporter-style upload (all off by default).

**Biggest risks:** (1) Fortran toolchain for the WSJT-X decoders, now tied to the parity bar; (2) building a real on-air corpus with trustworthy ground truth, especially for CW and keyboard modes; (3) S24 USB audio latency and behavior with two IC-7300s; (4) Bluetooth audio quality for weak-signal modes; (5) scope creep versus the closed qFT8's 281 modes (pick a mode set that is deliberately smaller and better verified).

### 6.1 Hardware support and test matrix (starting point, not a test plan)

Matthew has on hand: two IC-7300s, an IC-705, a Digirig and a SignaLink. He has no test plan yet. This table lists what each combination would exercise; the details, order and pass criteria are still to be written.

| Rig / interface | Audio path (RX / TX) | CAT path | PTT path | What to verify |
|---|---|---|---|---|
| IC-7300 (x2), direct USB to phone | Rig's USB audio codec, both directions | CI-V over the rig's CP210x serial port | CI-V command, or DTR/RTS if "CI-V USB Send" is set that way (AA2MF sheet) | Phone sees codec and serial together; sample rates offered; RX level and clipping; CI-V read of frequency/mode; PTT on/off and release on unplug; two identical rigs told apart by device id |
| IC-705, USB | Rig's USB audio codec | CI-V over USB serial | CI-V command | Same as IC-7300; USB-C cable; RF susceptibility of the cable (a user reported problems with an unchoked cable, [forum](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn)) |
| IC-705, Bluetooth | Bluetooth audio via SCO/HFP (experimental) | SPP or GATT serial (Phase 7) | CI-V over Bluetooth | CAT first: connect, read frequency, PTT on/off, behavior on link drop. Audio: record a slot over SCO and compare decode count with the same slot over USB |
| Digirig (Mobile) with a rig | CM108 USB sound card, both directions | CP2102 serial port, if the rig cable carries CAT | RTS on the CP2102, or rig VOX | Phone enumerates sound card and serial; RTS PTT; audio levels; which rig it is cabled to |
| SignaLink USB with a rig | USB sound card, both directions | None (SignaLink has no CAT) | Interface relay keyed by audio (VOX-style) | Phone sees the sound card; TX audio level keys PTT reliably; PTT release delay ("Auto-PTT" hang time); no CAT means frequency is entered by hand |
| Two IC-7300s together | Two USB codecs on one phone/hub | Two serial ports | As above | Device disambiguation, hub power, one rig on dummy load and the other receiving (bench idea only) |
| Public web SDR (no rig) | Network audio, RX only | None | None | Baseline receive path; corpus capture |

Open items for the matrix: which phone/tablet is the test device (the S24 Ultra from the handoff, or another), USB hub and charging arrangement, and whether any interface needs a powered hub. All unverified until tried.

---

## 7. Decisions and remaining questions

### 7.1 Matthew's decisions (2026-12-13)

1. **TX automation:** match the desktop apps (WSJT-X, JS8Call, fldigi) as opt-in features. Listen-only is the default and transmit is off until enabled. Auto-sequencing, JS8 auto-reply/heartbeat, and CQ/WSPR beacons are explicit opt-ins with the same behavior and safeguards the desktop apps use (TX watchdog, Halt TX). This replaces the earlier "only an explicit operator tap keys TX" rule; a received decode alone never enables TX. See 3.6.
2. **Mode priority:** JS8, CW, PSK31 first, then the rest roughly by popularity. Reflected in section 6.
3. **Hardware:** two IC-7300s, an IC-705, a Digirig and a SignaLink are available; no test plan yet. Starting matrix in 6.1.
4. **Decoder quality:** "decoders need to be fixed and robust." Made a top-level principle with a harness and parity bar (3.7), Phase 1, blocking new modes.

### 7.2 Defaults Volt took for the other questions (change any of them)

| Topic | Default |
|---|---|
| Decoder route | 1 to 2 day Fortran/flang spike, then MSHV C++ fallback; ft8_lib only as a temporary bridge (2.2, 3.7). |
| Bluetooth | Bluetooth CAT first; Bluetooth audio experimental (Phase 7). |
| Positioning vs qFT8 | Open, listen-first, web-SDR-first toolbox; not a race to 281 modes. |
| License and distribution | GPL-3, private repository for now; no store decision. |
| wip/0.6.12 | Stays the home of the unproven decoder until the S24 is attached. |
| VHF modes | Skip APRS and MSK144 until a VHF audio path exists. |

### 7.3 Still open

1. **Harness thresholds:** are the proposed recall and false-decode limits in 3.7 acceptable, and how large should the corpus be per mode?
2. **Corpus capture:** can Matthew record on-air audio from his own radios for the corpus, or should it come only from public web SDRs?
3. **CI location:** GitHub Actions on the private repo, or a self-hosted runner on one of Matthew's machines?
4. **Watchdog defaults:** keep the desktop defaults (WSJT-X 6 min, JS8Call 60 min), or pick QRG's own per mode?
5. **Two IC-7300s:** dual-rig support (for example one RX and one TX), or only a bench setup?
6. **Test device and hardware matrix:** which phone/tablet, and when to turn 6.1 into a real test plan.
7. **README hygiene:** OK to edit the stale README lines on a separate docs branch later?

---

## 8. Sources

Repos and apps: [qFT8](https://qft8.com/) and [source repo](https://github.com/lquesada/qFT8) · [FT8CN](https://github.com/N0BOY/FT8CN) · [ft8_lib](https://github.com/kgoba/ft8_lib) · [MSHV](https://github.com/LZ2HV/MSHV) · [WSJT-X user guide](https://wsjt.sourceforge.io/wsjtx-doc/wsjtx-main-3.0.0.html) · [WSJT-X release notes](https://raw.githubusercontent.com/WSJTX/wsjtx/HEAD/Release_Notes.txt) · [JS8Call-improved](https://github.com/JS8Call-improved/JS8Call-improved) · [fldigi](https://github.com/w1hkj/fldigi) · [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) · [Robot36](https://github.com/xdsopl/robot36) · [QSSTV](https://github.com/ON4QZ/QSSTV) · [Dire Wolf](https://github.com/wb2osz/direwolf) · [multimon-ng](https://github.com/EliasOenal/multimon-ng) · [APRSdroid](https://github.com/ge0rg/aprsdroid) · [codec2_talkie](https://github.com/sh123/codec2_talkie) · [codec2](https://github.com/drowe67/codec2) · [radae](https://github.com/drowe67/radae) · [rade_c](https://github.com/freedv/rade_c) · [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) · [FreeDV-RADEV1-Android](https://github.com/byf3332/FreeDV-RADEV1-Android) · [ardopcf](https://github.com/pflarue/ardop) · [Pat](https://github.com/la5nta/pat) · [VARA terms](https://varamodem.com/wp-content/uploads/2026/04/Terms-of-use.pdf) · [mfsk-core](https://github.com/jl1nie/mfsk-core)

Android and I/O: [USB audio (AOSP)](https://source.android.com/docs/core/audio/usb) · [Oboe](https://github.com/google/oboe) and [Oboe full guide](https://android.googlesource.com/platform/external/oboe/+/refs/heads/master/docs/FullGuide.md) · [Oboe #1710 (USB latency)](https://github.com/google/oboe/issues/1710) · [Android USB host](https://developer.android.com/develop/connectivity/usb/host) · [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) · [Hamlib README.android](https://github.com/Hamlib/Hamlib/blob/master/README.android) · [Bluetooth audio manager guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager) · [AOSP SCO codec map](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc) · [Bluetooth mic gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/) · [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types) · [Android time source](https://source.android.com/docs/core/connect/time-source) · [network time detection](https://source.android.com/docs/core/connect/time/network-time-detection) · [kiwiclient](https://github.com/jks-prv/kiwiclient) · [Termux flang build](https://github.com/termux/ndk-toolchain-clang-with-flang/blob/main/build-flang.sh) · [octave-android Fortran gate](https://github.com/tzhazuma/octave-android)

Popularity and desktop TX behavior: [PSK Reporter statistics](https://pskreporter.info/stats) · [JS8Call-improved user guide](https://js8call.com/JS8Call-improved/d6/d14/md_docs_2user__guide_2JS8Call__User__Guide.html) · [WSJT-X Configuration.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/Configuration.cpp) · [WSJT-X mainwindow.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/widgets/mainwindow.cpp) · [JS8Call-improved mainwindow.cpp](https://github.com/JS8Call-improved/JS8Call-improved/blob/HEAD/JS8_UI/mainwindow.cpp)

Hardware and field reports: [Digirig Mobile guide](https://digirig.net/getting-started-with-digirig-mobile/) · [Digirig Android software thread](https://forum.digirig.net/t/android-software/141) · [SignaLink FAQ](https://tigertronics.com/slusbfaq.htm) · [SignaLink USB](https://tigertronics.com/slusbmain.htm) · [IC-7300 USB setup sheet (AA2MF)](https://www.sparc-club.org/wp-content/uploads/2020/09/IC-7300-FSK-USB-SETUP-AA2MF.pdf) · [IC-705 FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs) · [FT8CN rig-control thread](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn) · [FT8 on Android decode test (Kholia)](https://rfcorner.in/posts/ft8-decoding-challenges/)

Regulation: [47 CFR Part 97 (eCFR)](https://www.ecfr.gov/current/title-47/part-97)
