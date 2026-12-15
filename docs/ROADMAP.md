# QSO2Go Roadmap: all-digital-modes toolbox for hams on Android

Status: draft, revised 2026-12-13 with Matthew's answers to the open questions and his decoder-quality requirement, then widened the same day to three equal input sources (plain audio, rig, SDRs), all modes and all bands on receive, analog listening modes, and voice transcription for accessibility (section 7). Written against master (2f21830) plus the unproven wip/0.6.12 branch and the README rewrite in 18a6b7b.

**Name (2026-12-13):** the project and apps are now **QSO2Go**. QSO is a successful two-way contact; the app helps establish one across modes on a phone. Domains qso2go.com/.app/.radio looked unregistered and no app or repo used the name on 2026-12-13 (not a trademark search).
Scope decisions (2026-12-13): QSO2Go grows from an FT8/JS8 receive companion into a **general-coverage receiver plus digital-mode toolbox for hams on Android**. Receive covers all modes and all bands, and analog listening (SSB, AM, FM, CW by ear) as well as digital decoding. Three input sources are equal and first-class: plain audio, a rig with audio plus CAT, and SDRs (local USB and network). The goal is a full Android ham shack; transmit is built in stages and is opt-in (CAT/PTT plus USB audio; Bluetooth is a stretch goal).

**Transmit rule (Matthew, 2026-12-13; replaces the earlier "only an explicit operator tap keys TX" rule):** transmit is off until the operator enables it. Beyond that, QSO2Go matches the desktop apps (WSJT-X, JS8Call, fldigi): auto-sequencing, JS8 auto-reply and heartbeat, CQ and WSPR beacons are available as **explicit opt-ins**, with the same behavior and safeguards those apps use (TX idle watchdog, Halt TX, TX enable as a separate state). A received decode alone never enables transmit: in WSJT-X and JS8Call, automated transmissions require the operator to have turned TX or AUTO on first, and their watchdog turns it back off when the operator has been idle (section 3.6).

**Decoder quality is a top-level principle (Matthew, 2026-12-13): "decoders need to be fixed and robust."** A mode ships only when its decoder matches the desktop reference (WSJT-X, JS8Call, fldigi) on decode count and accuracy over a shared corpus of real on-air recordings, including weak, crowded-band, QSB and drift cases, not just synthetic fixtures. The harness that enforces this is Phase 1 work and blocks adding new modes (section 3.7).

**Easy and open (Matthew, 2026-12-14):** QSO2Go should be easy enough for a new ham to pick up on a phone, and fully open source (GPL-3). Every feature is checked against both. The phone UI stays clean and uncluttered: advanced controls live in sheets, menus and Settings, not on the main screens. Other apps are a source of ideas only, taken from their public documentation, never their code, assets or text.

How to read the evidence: a link means I opened that page or repo during this research. Anything marked **(unverified)** is my inference or recollection and needs a check before it drives a decision. Porting-difficulty ratings are my own estimates, not measurements. Mode physical-layer numbers that are not cited are standard published values I did not re-check, and none of them drives a decision here.

---

## 0. Summary and surprises

0a. **Scope widening (2026-12-13, later).** Receive now includes SDR inputs, VHF/UHF modes and analog listening. Findings from the research in 4.6 to 4.8: RTL-SDR and HackRF are proven on Android through the open RTL-SDR driver app; Airspy has an old Android port; SDRplay's API is binary-only and Android support exists only through SDRplay's own driver app, which QSO2Go cannot bundle; the RX888 MKII needs USB 3 speed and about 256 MB/s at full rate, so it is realistic only at reduced sample rates and is unproven on a phone. On-device speech-to-text (whisper.cpp, Vosk, Android's on-device recognizer) is license-compatible, but published tests show ham SSB is much harder than clean speech (section 3.8).

0. **Revision notes (2026-12-13).** Matthew decided the transmit rule, the mode order and the decoder-quality bar; section 7 records these and the defaults Volt took for the other questions. The mode order below follows his priorities (JS8, CW, PSK31 first). The one activity source I could read, [PSK Reporter statistics](https://pskreporter.info/stats), counts automated spot reports and is dominated by FT8, so it supports "FT8 first" but does not measure JS8 vs CW vs PSK31 popularity (section 6).

1. **The "gap" in the October design plan has closed.** The plan said no app covers both FT8-family and keyboard modes. [qFT8](https://qft8.com/) (HB9IPH, v3.46 dated 2026-12-13) now lists 281 modes (FT8, FT4, JS8, WSPR, CW, RTTY, PSK, Olivia, SSTV, FreeDV, APRS and more). It also lists 258 radio models with USB CAT, Bluetooth SPP/LE serial and Icom LAN, and it has KiwiSDR as a listen-only source. It is free but **not open source**: its [LICENSE](https://github.com/lquesada/qFT8/blob/main/LICENSE) says "All rights reserved", and the [README](https://github.com/lquesada/qFT8) says source will "eventually" be published. QSO2Go's differentiators are therefore: GPL-3 and fully open, web SDRs as a first-class input, listen-first design, and a log that holds only operator-confirmed QSOs. The "nobody does this" argument is gone.
2. **Licensing is mostly easy, with one hard stop and two traps.** Hard stop: VARA is closed shareware ([terms](https://varamodem.com/wp-content/uploads/2026/04/Terms-of-use.pdf)). Trap 1: some packet/APRS code is **GPL-2.0-only**; APRSdroid's README says "GPLv2" and cannot be copied into a GPL-3 tree unless its files say "or later". Dire Wolf and multimon-ng headers do say "or later", so those are fine. Trap 2: [qFT8](https://github.com/lquesada/qFT8) is source-unavailable, so it can be studied for behavior but not copied. Everything else I checked (WSJT-X, JS8Call-improved, fldigi, AndFlmsg, MSHV, QSSTV: GPL-3; ft8_lib, FT8CN, ardopcf, Pat, usb-serial-for-android: MIT; Robot36: 0BSD; Oboe: Apache-2.0; rade_c and radae: BSD-2) fits a GPL-3 app if notices are kept.
3. **The WSJT-X decoders are Fortran, and the Android NDK has no Fortran compiler.** The WSJT-X tree has 674 .f90 files against 72 C/C++ files under lib/ (my count of the [tree listing](https://github.com/WSJTX/wsjtx)). This, not licensing, is the real obstacle to "FT8 at WSJT-X sensitivity" and to Q65/FST4/JT65/JT9/MSK144. Section 2.2 compares four ways around it. The simplest working bridge today, ft8_lib, found 18 of the 30 messages WSJT-X Improved found on one busy 20 m test file ([Kholia, 2025](https://rfcorner.in/posts/ft8-decoding-challenges/)); that is one file, not a benchmark.
4. **Most keyboard modes are already ported to NDK.** [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) (GPL-3) carries an NDK/JNI copy of fldigi's PSK, Olivia, Contestia, MFSK, Thor, DominoEX, MT63 and RSID modems. It does **not** include RTTY, CW or Hellschreiber; those must come from fldigi proper. This makes Phase 2 much cheaper than the "fldigi-sized project" warning in the skill notes.
5. **Digital voice is more feasible than the plan assumed.** Two independent apps already run FreeDV RADE (a neural mode) on-device on Android, including transmit: [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) (arm64, Android 8+, USB or network rig, hamlib CAT) and [FreeDV-RADEV1-Android](https://github.com/byf3332/FreeDV-RADEV1-Android). The FreeDV project's C port, [rade_c](https://github.com/freedv/rade_c), is BSD-2 but says Android is unsupported by the core team (Linux, Windows/wine and macOS only). The RADE weights license is still unverified.
6. **Android's USB audio support is narrower than it looks, and latency depends on the phone.** The AOSP docs claim only a subset of USB Audio Class 1: PCM, 16/24/32-bit, mono or stereo, 8 to 48 kHz ([source.android.com](https://source.android.com/docs/core/audio/usb)). That covers IC-7300-class codecs, Digirig's CM108 and SignaLink in principle (unverified on the S24). USB latency "can vary tremendously" by device HAL ([Oboe #1710](https://github.com/google/oboe/issues/1710)), which matters little for 15 s slot modes but a lot for tight TX timing.
7. **Hamlib is not a drop-in on Android.** Its Android build needs API 28+ and has **no libusb** ([README.android](https://github.com/Hamlib/Hamlib/blob/master/README.android)), so serial has to be fed from Java via usb-serial-for-android anyway. For the first rigs (two IC-7300s) a small native Kotlin CI-V layer is less work than bridging Hamlib.
8. **Bluetooth audio is the weakest link.** A2DP is output-only; a microphone exists only in SCO/HFP conversational mode ([jooray gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/) and the [Android BT audio guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager)). SCO is speech-codec audio (CVSD, mSBC, LC3 per [AOSP bta_ag_sco.cc](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc)). Whether FT8-style tones survive it is untested. Bluetooth **CAT** is the easy part: the IC-705 offers SPP and GATT serial ([Icom FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs)), and qFT8 and FT8CN both use it. Matthew's IC-7300s have no Bluetooth (unverified; the IC-7300 is not listed with Bluetooth in anything I opened).

---

## 1. Where QSO2Go is today (from the repo)

| Area | State |
|---|---|
| Release baseline | master = 0.6.5 / versionCode 37 (README). The 0.6.12 tree (JS8Call-improved all-speeds decoder, Log confirmation dialog) is on branch wip/0.6.12 and is **not proven on the air**; no APK has been built from it ([handoff](../.hermes/handoff.md)). |
| Input | Public web SDRs (KiwiSDR-style) only. Phone mic feeds the waterfall, not a decoder. USB audio routing is not implemented. |
| Decoders | FT8 via the temporary ft8_lib bridge. JS8 via JS8Call-improved (GPL-3) in the 0.6.12 tree. Everything else says "decoder unavailable". Later work on branch fix/decoders integrates ft8mon (MIT) as the FT8 replacement; the [README](../README.md) reports ft8_lib found 59% (40 m) and 65% (80 m) of the unique FT8 messages WSJT-X 2.7.0 jt9 decoded on real KiwiSDR recordings, and ft8mon matched or beat jt9 in host tests, with about 1% garbage among its extra decodes. Phone CPU cost is unmeasured. |
| UI | Main / Receive / History / Log tabs; band, mode and dial are separate; History is scoped to band+mode; Log holds only operator-confirmed QSOs with an operator-entered UTC date. |
| License | GPL-3.0-or-later, one tree, no paywall. |

**Decisions in the October plan and skill notes that this roadmap supersedes** (they should be patched when Matthew approves the scope):
- "v1 does not transmit; no CAT, no PTT" becomes "TX is opt-in and off until the operator enables it, now Phase 8".
- "Out: JT65, JT9, FST4, Q65, MSK144, FT2" and "APRS/packet: other apps cover it" become "in scope, lower priority".
- "Nobody covers both families" is wrong as of qFT8 (see 0.1).
- The README was rewritten in 18a6b7b for the toolbox scope. It still lists VHF modes (APRS, MSK144) as waiting for a VHF audio path; that default is reversed by the 2026-12-13 decision to receive all modes on all bands (section 7). README is not changed by this roadmap update.

---

## 2. Mode catalog

Columns: **Ref impl** is the best open-source starting point. **GPL-3 fit** assumes QSO2Go stays GPL-3-or-later. **NDK** is my porting-difficulty estimate (Low = C/C++ already and few dependencies; Med = C++ entangled with a GUI or needs new glue; High = Fortran, ML runtime or large dependency). RX and TX notes are separate because TX is gated behind Phase 8.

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
| **JS8 (all five speeds)** | [JS8Call-improved](https://github.com/JS8Call-improved/JS8Call-improved) (GPL-3; derived from WSJT-X per its [site](https://js8call.com/JS8Call-improved/)) | Already integrated in wip/0.6.12 | Done (needs proof on the air) | RX: finish the on-air verification listed in the handoff first. TX: the encoder lives in the same code. JS8Call's heartbeat, auto-acknowledge and relay features are **automatic transmissions**; under the 2026-12-13 decision QSO2Go may offer them as explicit opt-ins that behave like JS8Call, where they only transmit while AUTO or the heartbeat is enabled by the operator and the idle watchdog has not fired (3.6). |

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
| **AFSK 1200 (APRS)** | [Dire Wolf](https://github.com/wb2osz/direwolf) (C; source header says GPL **v2 or later**); [multimon-ng](https://github.com/EliasOenal/multimon-ng) (header says "any later version"); [APRSdroid](https://github.com/ge0rg/aprsdroid) (Scala; README says GPLv2; has an in-app AFSK demodulator, Bluetooth TNC and USB TNC code, KISS) | Dire Wolf and multimon-ng: yes. **APRSdroid: no, unless its files say "or later"; check headers before copying anything.** | Low to Med | Needs FM audio from a VHF radio or HT (USB audio or mic) or, from an SDR, an FM demodulator on the SDR's IQ stream (4.8). HF web SDRs cannot supply it (KiwiSDR-class receivers are HF); VHF-capable SDRs and network SDRs can. |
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

### 2.10 Analog voice and listening modes (receive)

Added 2026-12-13: receive also covers analog listening, so QSO2Go is a general-coverage receiver plus a decoder. **Where the demodulation happens depends on the input.** With a rig input, the radio does the demodulation and sends audio; the app only plays that audio (speaker or headphones) or feeds it to the decoders, and the rig's own filter, AGC and mode settings apply. With plain audio from a receiver's speaker or line out, the same is true. With an SDR input (local USB or network IQ), the app must demodulate: tune, filter, decimate, demodulate, then play and decode (4.8).

| Mode | What it is | DSP source (license) | Notes |
|---|---|---|---|
| **SSB (USB/LSB)** | Single-sideband voice | [SDR++ core demodulators](https://github.com/AlexandreRouma/SDRPlusPlus) (GPL-3): ssb.h; [csdr](https://github.com/ha7ilm/csdr) (mostly BSD, some optional GPL parts; the maintained fork [jketterl/csdr](https://github.com/jketterl/csdr) is GPL-3); [liquid-dsp](https://github.com/jgaeddert/liquid-dsp) (MIT) has filters, NCO and AGC building blocks | Needs a selectable passband (filter width) |
| **AM** | Envelope detection | SDR++ am.h; csdr | |
| **Synchronous AM** | Phase-locked carrier AM, better on fading signals | liquid-dsp or own PLL-based demodulator (estimate; not checked in the sources above) | Later than plain AM |
| **Narrow FM** | VHF/UHF voice, repeaters, APRS audio | SDR++ fm.h; csdr fmdemod | Feeds APRS/packet decoders from IQ |
| **Wide FM** | Broadcast FM | SDR++ broadcast_fm.h; csdr deemphasis | Not a ham mode; cheap once NFM exists |
| **CW by ear** | Audible tone from a CW signal | SDR++ cw.h | Pitch control; separate from CW *decoding* (2.5) |

**Receiver controls** (SDR inputs; for a rig input the rig provides them): filter width, AGC, noise reduction or noise blanker, squelch, and audio out to speaker or headphones. SDR++ core has noise-reduction, noise-blanker and squelch (power and CTCSS) code ([core dsp listing](https://github.com/AlexandreRouma/SDRPlusPlus/tree/HEAD/core/src/dsp)); liquid-dsp has AGC. Which noise-reduction algorithm to use (spectral subtraction, LMS, and so on) is not decided. Speaker playback while a mic input is open is still forbidden by the existing mic rule.

### 2.11 VHF/UHF and other modes now in scope (receive)

SDRs (and rigs with VHF/UHF coverage) supply VHF/UHF audio, so these come back into scope. Each still has to pass the decoder bar in 3.7.

| Mode | Band | Open decoder and license | Notes |
|---|---|---|---|
| **APRS / AX.25 packet, AFSK 1200** | 2 m mainly | Dire Wolf (GPL-2 or later), multimon-ng (GPL-2 or later) | See 2.7 |
| **Packet 9600 (G3RUH)** | VHF/UHF | Dire Wolf | Needs wide discriminator audio or SDR FM demodulation |
| **MSK144** | VHF (meteor scatter) | WSJT-X (Fortran, 2.2) or MSHV | Slot mode; needs the Fortran/MSHV decision |
| **Q65 (VHF submodes)** | VHF and up, EME | WSJT-X or MSHV | Same decoder route as 2.2 |
| **POCSAG / FLEX paging** | VHF/UHF | multimon-ng (GPL-2 or later) | Pagers may carry non-amateur traffic; decoding for personal listening is a receive matter, not researched here |
| **M17** | VHF/UHF | Open from spec to voice codec (Codec2, LGPL-2.1) per [N6JET's notes](https://www.n6jet.com/open-closed-dv-software.html); [M17 spec](https://spec.m17project.org/files/M17_spec.pdf); SDR++ has an m17_decoder module | Open digital voice |
| **FreeDV / RADE** | HF mainly, also VHF | See 2.8 | |
| **SSTV on ISS / satellites** | 2 m | Robot36 (0BSD) | Needs Doppler-aware tuning for satellites (estimate) |
| **Satellites, weather satellites** | VHF/UHF/L | SDR++ has weather_sat_decoder and meteor_demodulator modules (GPL-3) | Only if cheap; image modes |
| **DMR, D-STAR, System Fusion voice** | VHF/UHF | **AMBE/AMBE+2 voice codec is closed and patented** (DVSI); [N6JET](https://www.n6jet.com/open-closed-dv-software.html) lists the half-rate AMBE+2 patent as active until 2028-05-20 | Only open data and headers (callsigns, talkgroups, IDs) are decodable without the codec. Voice decoding is out unless a licensed codec is used. |

---

## 3. Architecture

### 3.1 Layers and input abstraction

Three equal input families feed one pipeline. Every source produces either **audio** (already demodulated) or **IQ** (raw samples that still need tuning and demodulation). The input layer turns both into the same thing: a receiver audio stream for listening, and decoder audio for the decoders.

```mermaid
flowchart LR
  subgraph A["(a) Plain audio"]
    MIC["Phone mic"]
    USDA["USB sound device<br/>Digirig, SignaLink, IC-7300/705 USB codec"]
    BT["Bluetooth SCO"]
  end
  subgraph B["(b) Rig: audio + CAT"]
    RIG["Rig USB codec audio"]
    CAT["CAT / CI-V<br/>frequency, mode, filter"]
  end
  subgraph C["(c) SDRs"]
    USBSDR["Local USB SDR<br/>RTL-SDR, Airspy, SDRplay, HackRF, RX888"]
    NETSDR["Network SDR<br/>KiwiSDR, OpenWebRX, rtl_tcp, SpyServer"]
  end
  REPLAY["File replay (WAV / IQ)"]

  MIC --> AUD["AudioSource<br/>demodulated PCM"]
  USDA --> AUD
  BT --> AUD
  RIG --> AUD
  USBSDR --> IQ["IqSource<br/>IQ samples + tuning metadata"]
  NETSDR --> IQ
  NETSDR -. "servers that send demodulated audio" .-> AUD
  REPLAY --> AUD
  REPLAY --> IQ

  IQ --> DDC["Tune, filter, decimate"]
  DDC --> WF2["Wideband SDR spectrum"]
  DDC --> DEMOD["Demodulator stage<br/>SSB / AM / SAM / NFM / WFM / CW<br/>filter width, AGC, NR/NB, squelch"]
  AUD --> LISTEN["Listening audio<br/>rig already demodulated"]
  DEMOD --> LISTEN
  LISTEN --> SPK["Speaker / headphones"]
  LISTEN --> STT["Voice transcription<br/>(accessibility, 3.8)"]
  AUD --> DECIN["Decoder audio"]
  DEMOD --> DECIN
  DECIN --> DEC["DecoderHost<br/>slot / stream / image / packet decoders"]
  DEC --> UI["Receive list, History, Log"]
  WF2 --> WF["Shared waterfall"]
  DECIN --> WF
  CAT -. "read-only tuning state" .-> UI
  TXC["TxController (opt-in TX)"] --> SINK["AudioSink + PTT driver"]
```

Notes on the diagram:
- **Network SDRs differ.** Some send demodulated audio for one channel (KiwiSDR audio mode, as QSO2Go uses today); others send IQ (KiwiSDR IQ mode, rtl_tcp, SpyServer). A network source can therefore land on either side, and the app should ask the server for the stream type it needs.
- **Rig input:** the radio demodulates. The app plays or decodes the audio and may read the rig's frequency and mode over CAT. The app's own filter, AGC and noise reduction are not applied to a rig's audio unless Matthew wants optional post-processing.
- **Decoder audio and listening audio can differ.** Decoders want flat, unprocessed audio; listening wants filtering and noise reduction. So the demodulator stage has two outputs: one for the speaker and one for the decoders. Whether decoders should ever see noise-reduced audio is a test question for the harness (3.7).
- **Wideband vs channel:** a local SDR or IQ network source gives a wide spectrum; the waterfall can show the SDR's whole span with a channel cursor, or the channel audio as today. The 0 to 3000 Hz waterfall stays for audio inputs.

### 3.2 Common audio input abstraction

One interface, many sources, so every decoder sees the same thing:

- **AudioSource** exposes: kind (web SDR audio, phone mic, USB audio, rig USB audio, Bluetooth SCO, file replay), native sample rate, channel layout, and a stream of PCM chunks.
- **IqSource** (new) exposes: kind (local USB SDR, network IQ), sample format (8/12/16-bit integer or float), complex sample rate, center frequency, gain settings, and a stream of IQ chunks with the same sample-position and clock-quality metadata. IQ chunks are converted to channel audio by the tuning and demodulator stages (4.8) before they reach decoders, so decoders never see IQ directly.
- All three input families are equal: none is a fallback for another, and a mode's decoder must give the same result on the same audio whichever source produced it (tested with the replay source).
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
| **Image / packet decoder** | SSTV, APRS AFSK, 9600 packet | Continuous PCM, VIS or sync trigger, an image pane or packet log |
| **Voice / listening path** | SSB, AM, SAM, NFM, WFM, CW by ear | Not a decoder: the demodulator stage output goes to the speaker, and optionally to voice transcription (3.8) |

Each plugin also declares: sample rate, bandwidth, TX capability (**none by default**), and CPU budget. A matching **Modulator** interface (message in, PCM out) is added only in Phase 8. Decode results keep the repo's existing honesty rules: unverified text is labeled; no invented SNR, DT or sender.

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

**Policy (Matthew, 2026-12-13):** match the desktop apps, as opt-in features. transmit stays off until the operator enables it. Auto-sequencing, JS8 auto-reply and heartbeat, and CQ/WSPR beacons are then available as explicit opt-ins with the same behavior and safeguards the desktop apps use. The earlier rule ("only an explicit operator tap keys TX") is retired.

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

**What QSO2Go copies:**

- **TX is a separate, visible state.** A transmit master switch (like JS8Call's TX monitor / WSJT-X Enable Tx) is off at every start and after a crash or restart. Enabling transmit is an explicit operator action.
- **A decode alone never enables TX.** A received decode can advance an already-enabled, operator-armed sequence (auto-sequencing, JS8 AUTO reply), exactly as the desktop apps do; it cannot turn TX on by itself. Double-tap-to-reply exists only if the operator turns on that option.
- **Opt-in automation list:** FT8/FT4 auto-sequencing (ends with TX disabled at the end of each QSO, as WSJT-X does), JS8 AUTO replies and heartbeat (heartbeat off by default), repeated CQ, WSPR beacon. Each is off until enabled, and each shows clearly when it is armed.
- **Idle TX watchdog:** configurable minutes, with a visible countdown; when it fires it stops TX and disarms auto-reply, heartbeat and CQ, as JS8Call does. Default values: start from the desktop defaults (WSJT-X 6 min, JS8Call 60 min) and let Matthew pick per mode.
- **Halt TX:** always visible, stops TX immediately and releases PTT, and disarms automation.
- **QSO2Go-specific platform safeguards** (phone-specific, on top of the desktop behavior): PTT released on USB detach, Bluetooth drop, audio underrun, app crash or process death; a maximum single-transmission duration per mode; and the rig's own time-out timer as the backstop (the IC-7300 has a Time-Out Timer setting, visible in the AA2MF sheet).
- **TxController is still the only code that can call setPtt(true),** and it checks the TX-enabled state, the watchdog and Halt every time. This is an implementation guard, not a per-transmission tap requirement.
- **Audio hygiene:** the TX audio path carries only QSO2Go's modulator. Android system and other-app sounds must not reach the USB audio device while PTT is down. Whether notification sounds route to a USB codec by default is **unverified** (the [Oboe guide](https://android.googlesource.com/platform/external/oboe/+/refs/heads/master/docs/FullGuide.md) says other apps' sounds still play when an exclusive stream is open); test it and consider requesting exclusive access to the endpoint.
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
- Weak-signal messages that the reference misses but QSO2Go decodes are **not** counted as false unless a human or a second reference says they are wrong; they are listed for review.

**Metrics, per mode and per case tag.**
- Decode recall: QSO2Go decodes that match the reference, divided by reference decodes.
- False decodes: QSO2Go outputs not in the reference and not confirmed by review (wrong callsign, garbage text, phantom signal).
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

### 3.8 Accessibility: voice transcription and related features

Added 2026-12-13: live transcription of received voice (SSB, AM, FM) as an accessibility feature, for deaf and hard-of-hearing operators and for noisy environments. It is an aid, not a replacement for the operator's own listening, and transcribed text is shown as machine output.

**On-device speech-to-text options for Android**

| Option | License | Size / resources | Fit for QSO2Go |
|---|---|---|---|
| [whisper.cpp](https://github.com/ggml-org/whisper.cpp) | MIT | Memory table in its README: tiny about 75 MiB, small about 466 MiB (plus model file); supports integer quantization (4- and 5-bit); has an [Android example](https://github.com/ggml-org/whisper.cpp/tree/master/examples/whisper.android) | Good fit: runs fully on the phone, no network, permissive license. Start with tiny.en or base.en, quantized. |
| [Vosk](https://github.com/alphacep/vosk-api) | Apache-2.0 | Small English model vosk-model-small-en-us-0.15 is 40 MB, "lightweight wideband model for Android", about 300 MB runtime memory for small models ([models](https://alphacephei.com/vosk/models)); [Android demo](https://alphacephei.com/vosk/android) | Good fit for streaming (Kaldi-based, low latency); weaker on noisy narrowband audio is expected but unmeasured |
| Android on-device [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) | Platform API | createOnDeviceSpeechRecognizer and isOnDeviceRecognitionAvailable; availability depends on the device and installed language packs (unverified per device) | Zero app size, but behavior and quality vary by phone and vendor; use only as an optional extra |

All three are compatible with a GPL-3 app (MIT, Apache-2.0, and a platform API). Model files carry their own licenses: check each model before bundling; one Vosk English model listed is LGPL-3.0 and one larger one is AGPL. Downloading models on first use keeps the APK small.

**Ham and noisy narrowband voice.** A [preliminary test (Nov 2026)](http://www.hamskey.com/2026/11/preliminary-test-small-local-speech-to.html) ran small local speech-to-text engines on real KiwiSDR audio: shortwave broadcast was easy for all engines, but ham SSB was much harder. On 11 SSB clips the best non-Whisper engine (NVIDIA Parakeet) had a word error rate of 0.443, and the Whisper rows were marked as reference-contaminated. The test ran on a GPU box, not a phone, and used large models. I found no published, verified fine-tuned Whisper for ham audio or callsign/phonetic post-processing in this pass (**unverified**). Plan: treat transcription of ham SSB as experimental, measure word error rate on a recorded corpus with human transcripts, and add post-processing that recognizes callsigns, phonetics ("kilo four mike bravo delta"), signal reports and Q-codes, which are the parts operators most need.

**Latency and CPU on phones.** Whisper works on windows of audio (not truly word-by-word), so expect a delay of a few seconds; streaming needs overlapping windows. Real phone timings for tiny/base models on the S24 are **unmeasured**. Transcription competes with decoders for CPU and battery, so it must be switchable and should pause when the app is in the background.

**Decision (2026-12-13): Whisper, on-device, most modern phones.** Matthew's requirement is that most modern phones can run it, not just flagships. Plan: whisper.cpp with quantized models, with the tier picked automatically from device RAM and a short first-run benchmark (for example tiny or base on mid-range and older phones, small or large-v3-turbo quantized on flagships), and the user can override it. Transcription stays fully on the phone; there is no server option. Real-time factor per tier must be measured on at least one mid-range phone and the S24 before this ships.

**Related accessibility features**

| Feature | Who it helps | Notes |
|---|---|---|
| Decoded-text views for CW, RTTY, PSK and other text modes | Deaf/hard-of-hearing | Already the natural output of those decoders; make text large and high contrast |
| Voice transcription of SSB/AM/FM | Deaf/hard-of-hearing, noisy places | Above |
| TalkBack support | Blind/low-vision | Label every control, announce new decodes politely, keep focus stable while lists update |
| Large text and scalable layout | Low-vision | Respect the system font scale; field mode already plans larger type |
| Haptic or flash alert when your callsign is decoded | Deaf/hard-of-hearing, busy shack | Needs the operator's callsign; vibrate or flash; never triggers transmit |
| Text-to-speech readout of decodes and transcriptions | Blind/low-vision | Android TTS; must obey the mic rule (no speaker playback while the mic is open) |
| Color-independent status | Color-vision deficiency | Use words and shapes, not color alone (already a rule for the map legend) |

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
| VOX / interface auto-PTT | The rig or interface keys from audio (SignaLink relay, rig VOX) | No control line, so QSO2Go cannot confirm PTT state; the TX audio itself becomes the key. Treat the first audio sample as the keying action and prepend a short silence. |
| Bluetooth CAT | SPP or BLE serial to the rig (IC-705) | Same CI-V bytes; link drops are the main risk. |

### 4.3 Bluetooth audio and CAT

| Topic | Finding |
|---|---|
| A2DP | Output only. A microphone exists only in conversational mode (SCO or LE Audio) ([gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/)). So a Bluetooth link can carry RX audio **to the phone only through SCO/HFP**, not A2DP. |
| API | From Android 13 apps must move from startBluetoothSco/setBluetoothScoOn to setCommunicationDevice ([guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager)). |
| Codecs | The Android stack knows CVSD, mSBC and LC3 for SCO ([AOSP](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc)). The usual figures are 8 kHz mono for CVSD and 16 kHz for mSBC (from the Bluetooth HFP spec; **unverified here**). That is enough bandwidth in principle for 200 to 3000 Hz tones but speech processing (AGC, noise suppression, band limiting) may smear weak digital signals. **Untested for FT8-class modes.** |
| Radios | IC-705: Bluetooth 4.2 with HFP, HSP, SPP and GATT serial, up to 4 paired devices plus one headset ([Icom FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs)). A user reports using FT8CN with an IC-705 over both Bluetooth and USB ([forum](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn)); which parts (CAT vs audio) ran over Bluetooth is not stated. |
| Permissions | Bluetooth connect/scan permissions are runtime permissions on Android 12+ (see the FGS prerequisites page). |
| Verdict | Bluetooth **CAT** (SPP/BLE) is realistic in Phase 9. Bluetooth **audio** for weak-signal digital modes is a stretch goal that needs a measured test (record an FT8 slot through SCO, count decodes versus the same slot over USB). It must never be the only path for any mode. |

### 4.4 Network rigs (cheap wins)

qFT8 lists Icom LAN, Kenwood LAN, Elecraft K4 Ethernet, FlexRadio SmartSDR, TCI, rigctl, FLrig XML-RPC and SDR++ among its network options. For QSO2Go, a **rigctl-protocol client** and a **FLrig client** are small text protocols and could cover many rigs without Android-side USB. Audio still needs its own path (network audio or USB), so treat these as CAT-only helpers at first.

### 4.5 Existing Android apps and what they prove

| App | License | What it proves |
|---|---|---|
| [FT8CN](https://github.com/N0BOY/FT8CN) (BG7YOZ, hosted by N0BOY) | MIT | FT8 RX and TX on Android with CAT over USB, Bluetooth and WiFi for many rigs; users report both success (IC-705 on phone and tablet) and failures on other radios. |
| [qFT8](https://qft8.com/) (HB9IPH) | Closed (all rights reserved) | Broad rig coverage, 281 modes, KiwiSDR listening in one app: the feature bar to meet. Studying behavior is fine; copying code is not. |
| [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) (VK2ETA) | GPL-3 | fldigi modems (PSK, Olivia, MT63, MFSK, Thor, DominoEX, Contestia) run on Android; Digirig RTS PTT works with it ([forum](https://forum.digirig.net/t/android-software/141)). |
| [APRSdroid](https://github.com/ge0rg/aprsdroid) | GPL-2.0 | In-app AFSK1200 demodulator, Bluetooth and USB TNC support. A fork adds RTS PTT but has no releases ([forum](https://forum.digirig.net/t/android-software/141)). |
| [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) | LGPL-2.1 | Neural digital voice RX and TX on arm64 with USB rig, Icom network, and hamlib CAT. |

### 4.6 Local USB SDRs on Android

Android apps reach USB devices through USB host mode and a file descriptor; native SDR libraries need libusb built to accept that descriptor. The [RTL-SDR driver for Android](https://github.com/signalwareltd/rtl_tcp_andro-) does exactly this: it vendors libusb 1.0.30 and opens Android file descriptors with libusb_wrap_sys_device, then serves the samples to client apps over a local TCP connection using an extended rtl_tcp protocol. QSO2Go can either bundle the drivers itself or talk to an installed driver app (see below).

| SDR | Driver / library and license | Android evidence | Realistic on a phone? (estimate) |
|---|---|---|---|
| **RTL-SDR** (RTL2832U) | [librtlsdr](https://github.com/osmocom/rtl-sdr) (source header GPL-2 or later); Android port in the RTL-SDR driver app (GPL-2.0 as listed by GitHub) | The driver app is used by SDR Touch, RF Analyzer, welle.io and others ([readme list](https://github.com/signalwareltd/rtl_tcp_andro-)); [SDR Touch](https://play.google.com/store/apps/details?id=marto.androsdr2) lists RTL-SDR, SDRplay and HackRF support | **Yes.** Most proven USB SDR on Android. Low sample rates (about 2.4 MS/s) keep CPU and USB load small. |
| **HackRF** | [libhackrf](https://github.com/greatscottgadgets/hackrf) (BSD-style header); [hackrf_android](https://github.com/demantz/hackrf_android) (GPL-2.0 as listed), used by the RTL-SDR driver app | SDR Touch lists HackRF | **Yes**, with more USB bandwidth (up to 20 MS/s) and higher CPU load than RTL-SDR. |
| **Airspy R2 / Mini** | [libairspy](https://github.com/airspy/airspyone_host) (BSD-style header); [airspy_android](https://github.com/demantz/airspy_android) (old port, 2015, no license listed by GitHub) | Old port only; SDR++ has an airspy_source module and an Android build | **Probably**, but needs a fresh NDK build and a test. 10 MS/s class. |
| **Airspy HF+** | [airspyhf](https://github.com/airspy/airspyhf) (BSD-3-Clause); SDR++ has airspyhf_source | No Android evidence found | **Probably**, low sample rate (hundreds of kS/s), light load; unverified on Android. |
| **SDRplay RSP family** | SDRplay [Hardware API](https://sdrplay.com/hardware-api/) is a vendor binary API (downloads for Windows, Linux, macOS only; no Android package listed) | Android support exists through SDRplay's own driver app, which the RTL-SDR driver readme mentions as a separate iqsrc driver; SDR Touch lists SDRplay | **Only through the vendor's driver app**, as a separate install that QSO2Go talks to over local TCP. QSO2Go cannot bundle or redistribute the closed library without permission. Direct support is not realistic. |
| **RX888 MKII** (Matthew owns one) | Open firmware [rx888-firmware](https://github.com/ringof/rx888-firmware) (MIT), [rx888_stream](https://github.com/rhgndf/rx888_stream) (GPL-3), [librx888](https://github.com/cozycactus/librx888) (GPL-2.0 as listed); SDR++ has an sddc_source module | No Android app or port found | **Doubtful at full rate; maybe at reduced rates.** See 4.7. |

**Two integration routes.** (1) **Bundle** the open drivers (RTL-SDR, HackRF, Airspy) in QSO2Go using the Android USB file descriptor; more work, no extra app. (2) **Driver-app client**: QSO2Go connects to the installed RTL-SDR driver app (or SDRplay's driver) over localhost TCP using the iqsrc intent protocol described in its readme. Route 2 is faster to build and is the only route for SDRplay, but adds a dependency on another app. Recommendation (estimate): route 2 first for a spike, then route 1 for RTL-SDR.

**Android SDR apps that prove the platform:** SDR Touch (closed, 1M+ downloads), the RTL-SDR driver app, and SDR++ which has an [android directory](https://github.com/AlexandreRouma/SDRPlusPlus/tree/HEAD/android) and GPL-3 license; the [SDR++ Brown](https://github.com/sannysanoff/SDRPlusPlusBrown) fork documents a local Android build using the [android-sdr-kit](https://github.com/AlexandreRouma/android-sdr-kit). They show USB SDR reception, demodulation and display on phones. Whether each one handles every listed device on current Android is unverified.

### 4.7 RX888 MKII on Android

Facts: the RX888 MKII uses a 16-bit LTC2208 ADC and streams over **USB 3.0**; it covers 10 kHz to 64 MHz directly and up to 1.8 GHz with its tuner ([rx-888.com](https://www.rx-888.com/rx/)). The FX3 has no firmware of its own: host software loads SDDC_FX3.img into RAM. The stream is **up to 256 MB/s**, and the device must be on a USB 3 port ([OnAir RX888 notes](https://on-air.dev/docs/radios/rx888/)). Sample rates run from 0.25 to 64 Msps.

What that means for a phone:
- **USB speed.** The Galaxy S24 has a USB-C port rated USB 3.2 Gen 1, 5 Gbps ([Cablebabe](https://cablebabe.com/devices/samsung-galaxy-s24-2024/)); the S24 Ultra in the handoff is assumed similar (unverified). 256 MB/s is about 2 Gbps, within 5 Gbps on paper, but real sustained bulk throughput through a phone's USB host stack is unmeasured.
- **Firmware load.** Uploading FX3 firmware from Android over libusb is standard USB control traffic and should work (estimate), but no Android implementation was found.
- **CPU.** At full rate the phone must process 64 million 16-bit samples per second through FFTs and digital down-conversion. Desktop PCs do this; a phone may manage a reduced rate. Rough estimate: at 8 to 16 Msps the data rate drops to about 16 to 32 MB/s and the FFT load falls in proportion, which is plausible on a modern phone. **Not measured.**
- **Power and heat.** Bus power for the RX888 from a phone is unverified; a powered hub may be needed.
- **Verdict:** treat the RX888 as a **stretch** target. First spike: enumerate it on the S24, load firmware, stream at the lowest sample rate, and measure dropouts and CPU. Until that works, RX888 users can still use it through a network path (a PC running an IQ server), which is unverified as a setup.

### 4.8 Network SDRs and the DSP chain

| Network SDR | Protocol | License / openness | Notes |
|---|---|---|---|
| **KiwiSDR** | WebSocket; audio and IQ modes; [kiwiclient](https://github.com/jks-prv/kiwiclient) tools | kiwiclient LICENSE is the GNU Library (LGPL) text | Already used by QSO2Go for audio |
| **OpenWebRX** | WebSocket for audio and spectrum ([overview](https://deepwiki.com/jketterl/openwebrx/3.1-connection-handling)) | Server is AGPL-3.0 ([luarvique/openwebrx](https://github.com/luarvique/openwebrx), [jketterl/openwebrx](https://github.com/jketterl/openwebrx)). A client that only speaks the protocol over the network is a separate program; protocol details need to be read from the server source or a client | Public OpenWebRX receivers exist; protocol documentation is informal |
| **rtl_tcp** | TCP: server sends a 12-byte dongle-info header, then unsigned 8-bit IQ; client sends 5-byte commands (1 command byte + 4-byte parameter) ([rtl_tcp.c](https://github.com/osmocom/rtl-sdr/blob/master/src/rtl_tcp.c)); the Android driver extends it | rtl-sdr GPL-2 or later | Simple; also how the Android driver app serves local USB devices |
| **SpyServer** | Documented by the GPL-3 client header in SDR++ ([spyserver_protocol.h](https://github.com/AlexandreRouma/SDRPlusPlus/blob/master/source_modules/spyserver_source/src/spyserver_protocol.h)), copyright Youssef Touil; the server itself is closed | Client implementation can follow the GPL-3 header | Serves IQ and audio streams |
| **WebSDR.org** | Proprietary web client protocol; no official public spec found (**unverified**) | Closed | "Maybe": reverse-engineering a public web protocol is legally unclear; a lower priority. [sdrstream](https://github.com/Chaim12345/sdrstream) (AGPL-3.0) streams WebSDR and OpenWebRX audio and can be studied, but AGPL code cannot be copied into QSO2Go without keeping AGPL terms for the combined work; treat it as a reference only (estimate of license effect; confirm) |

**DSP chain for SDR input** (IQ to decoder audio and speaker audio):
1. **Tune:** shift the wanted channel to baseband with a numerically controlled oscillator (NCO) / mixer.
2. **Filter and decimate:** channel filter plus multistage decimation from the SDR rate (for example 2.4 MS/s) down to a decoder-friendly rate (12 kHz or 48 kHz). Polyphase FIR or FFT-based down-converters.
3. **Demodulate:** SSB, AM, synchronous AM, NFM, WFM or CW (2.10) for listening; for digital modes on SSB the SSB demodulator output is the decoder audio.
4. **Receiver controls:** filter width, AGC, noise reduction/blanker, squelch.
5. **Output:** speaker/headphones and the decoder input, plus spectrum/waterfall.

**Libraries (GPL-compatible):**

| Library | License | Provides |
|---|---|---|
| [SDR++ core](https://github.com/AlexandreRouma/SDRPlusPlus) | GPL-3 | Demodulators (ssb, am, fm, broadcast_fm, cw), noise reduction, noise blanker, squelch, filters, multirate blocks; built for Android by its author and the Brown fork |
| [liquid-dsp](https://github.com/jgaeddert/liquid-dsp) | MIT | NCO, filters, resamplers, AGC, equalizers; portable C |
| [csdr](https://github.com/ha7ilm/csdr) / [jketterl/csdr](https://github.com/jketterl/csdr) | BSD (mostly) / GPL-3 | Shift, FIR decimation, FM/AM/SSB demodulation, used by OpenWebRX |
| FFTW (float) | GPL-2 or later | Already in the tree for JS8 |

Recommendation (estimate): SDR++ core or liquid-dsp for the channelizer; both avoid writing DSP from scratch. Keep FFT sizes and CPU budgets in the harness timing checks, since SDR input adds continuous DSP load next to the decoders.

---

## 5. Regulatory notes (47 CFR Part 97, US)

I read the current text through the [eCFR](https://www.ecfr.gov/current/title-47/part-97) (versioner query dated 2026-12-01). This section is short on purpose. It is not legal advice, it covers the US only (QSO2Go will be used elsewhere), and it only applies to **transmitting**; I did not research anything about receive-only use.

| Section | What it says, in short | What it means for QSO2Go |
|---|---|---|
| [§97.3(a)(6)](https://www.ecfr.gov/current/title-47/part-97/section-97.3) and (a)(31) | "Automatic control" means compliance is achieved without the control operator at a control point; "local control" means a control operator directly manipulates the station. | A phone app with the operator present and using it is local control. |
| [§97.109(a)-(d)](https://www.ecfr.gov/current/title-47/part-97/section-97.109) | Each station needs a control point. Only stations "specifically designated elsewhere in this part" may be automatically controlled. | Software that sends without the operator at the controls must fit a designated category. |
| [§97.221(b)-(c)](https://www.ecfr.gov/current/title-47/part-97/section-97.221) | An automatically controlled station may transmit RTTY/data on 6 m and shorter, and in listed HF segments (for example 28.120 to 28.189, 21.090 to 21.100, 14.0950 to 14.0995, 14.1005 to 14.112, 10.140 to 10.150, 7.100 to 7.105, 3.585 to 3.600 MHz). Elsewhere only in response to interrogation by a locally or remotely controlled station, and no transmission over 500 Hz bandwidth. | Relevant to unattended operation: an unattended QSO2Go would have to fit these segments. It does **not** forbid auto-sequencing while the operator is present. FT8 and JS8 calling frequencies are mostly outside these segments, so unattended beacons or auto-replies there are a problem. |
| [§97.305(c)](https://www.ecfr.gov/current/title-47/part-97/section-97.305) and [§97.307(f)](https://www.ecfr.gov/current/title-47/part-97/section-97.307) | Which emission types are authorized by band; per-band standards. In the 80 m and 40 m rows I read, RTTY/data are limited by (f)(3): only "specified digital codes" with an authorized bandwidth of **2.8 kHz** (except 2200 m and 630 m). Phone and image have their own segments and rows. | QSO2Go should show each mode's occupied bandwidth and warn when it exceeds the limit for the band and segment (warn, do not block). I did not read every band row; look up the exact paragraph per band before shipping any automated check. |
| [§97.309](https://www.ecfr.gov/current/title-47/part-97/section-97.309) | (a)(4): any technique "whose technical characteristics have been documented publicly" (CLOVER, G-TOR, PACTOR are named) may be used. (b): unspecified codes are allowed in limited cases but must not be used to obscure meaning. | Public specs matter: FT8, JS8, PSK, Olivia and others have public documentation. A mode with no public spec should be noted as such. |
| [§97.113(a)(4)](https://www.ecfr.gov/current/title-47/part-97/section-97.113) | Messages "encoded for the purpose of obscuring their meaning" are prohibited, with exceptions elsewhere in the part. | Do not add encryption or obfuscation to any on-air payload. Codec2/RADE compress speech; they are not privacy modes. |
| [§97.119](https://www.ecfr.gov/current/title-47/part-97/section-97.119) | Transmit your call sign at the end of each communication and at least every 10 minutes during one; allowed methods depend on emission type (RTTY/data may ID in RTTY using a specified code). | Offer an ID reminder or timer; do not claim the app handles identification for the operator. |

---

## 6. Phased plan (revised 2026-12-13 for Matthew's priorities and widened scope)

Sizing is relative (S, M, L), not calendar time. **Gate for every mode:** it is "in" only after it passes the decoder harness in 3.7 (host run, on-phone parity, then a live on-air check on the installed build). Phase 1 builds that harness, and no new mode is added before it exists and the existing FT8 and JS8 decoders have been measured with it. The decoder quality bar and the popularity order (JS8, CW, PSK31 first after the FT8 base) are unchanged.

**Mode order.** Matthew's priority is JS8, then CW, then PSK31, "basically in order of popularity", after the platform and FT8 base. The only activity data I could read is [PSK Reporter statistics](https://pskreporter.info/stats), "Modes over last 2 hours" (read 2026-12-13, about 21:35 ET): FT8 2,121,916; WSPR 78,927; JS8 22,078; FT4 19,618; MSK144 9,694; CW 7,228; VARAC 2,786; then small numbers for FreeDV (202), PSK31 (86), RTTY (15), JT65 (15), Olivia (2). PSK Reporter counts automated spot reports, so modes that are spotted automatically are heavily over-represented and keyboard/CW modes are under-counted. Beyond Matthew's three named modes, the order below is by judgment.

**Where the inputs land (summary).**

| Input | Lands in |
|---|---|
| Network SDR audio (KiwiSDR), as today | Already present; kept as the reference input |
| Input abstraction for all three families (3.1, 3.2) | Phase 1 (interfaces and replay), sources added later |
| Plain audio: phone mic decode, USB audio (Digirig, SignaLink, IC-7300/705 codec) | Phase 1 (USB audio RX, read-only), mic decode when convenient |
| Rig with audio plus CAT (read-only CAT) | Phase 1 |
| Network SDR IQ: KiwiSDR IQ, rtl_tcp, SpyServer; OpenWebRX | Phase 5 (needs the DSP chain) |
| Local USB SDR: RTL-SDR first, then HackRF, Airspy | Phase 5 |
| SDRplay via libmirisdr-6 (open source, all RSP models) | Phase 5 |
| RX888 MKII | Phase 9 stretch, after the spike in 4.7 |
| WebSDR.org | Phase 9, only if protocol and terms are acceptable |
| Bluetooth audio | Experimental (Phase 9) |
| Analog listening (demodulators, receiver controls) | Phase 5, with the SDR DSP chain |
| Accessibility: transcription and related features | Phase 7 |

**Phase 0: Finish what is already started (S)**
- Resolve the open handoff items: read back what is installed on the S24, run clean tests and build, prove live 40 m JS8 receive and the Log confirmation dialog. wip/0.6.12 stays the home of the unproven decoder until the S24 is attached.
- Update README for the widened scope (VHF line, inputs, analog listening).

**Phase 1: Platform, input abstraction, FT8 base, and the decoder harness (L)**
- Input abstraction with a replay source for audio and IQ (3.1, 3.2) and the plugin interface (3.3); move FT8 and JS8 behind it with no behavior change.
- **Decoder harness (3.7):** corpus, ground truth from desktop references, host runner, CI, on-phone parity. Blocks all new modes. Extend the corpus to include recordings captured through each input type, so input paths are checked too.
- Plain audio and rig inputs: USB audio RX from an IC-7300 codec, Digirig or SignaLink, plus read-only CI-V frequency/mode (4.1, 4.2). No transmit code.
- Time-sync service with clock quality display (3.5).
- FT8 replacement: ft8mon is being integrated on fix/decoders (README); confirm on the harness and measure phone CPU.

**Phase 2: JS8, finished (M)**
- Take the wip/0.6.12 JS8Call-improved all-speeds decoder through the harness for all five speeds, fix what the corpus exposes, and prove live on-air receive. Multi-frame JS8 reconstruction.

**Phase 3: CW (M)**
- CW decode, WPM estimate, copy-quality scoring against manual transcripts (3.7). CW send comes with transmit.

**Phase 4: PSK31 (M)**
- PSK31 first (PSK63/QPSK as cheap follow-ons); carrier cursor; scrolling text pane.

**Phase 5: SDR inputs, DSP chain and analog listening (L)**
- DSP chain (4.8): tune, filter, decimate, demodulate. Analog listening modes: SSB USB/LSB, AM, NFM, CW by ear, then synchronous AM and WFM. Receiver controls: filter width, AGC, noise reduction/blanker, squelch, speaker/headphone output.
- Network IQ sources: rtl_tcp, KiwiSDR IQ, SpyServer; OpenWebRX.
- Local USB SDR: RTL-SDR first (driver-app client or bundled), then HackRF and Airspy R2/Mini/HF+; SDRplay through the open-source [libmirisdr-6](https://github.com/BertoldVdb/libmirisdr-6) (GPL-2 or later; RSP1, 1A, 1B, 2, dx, dx-R2, nRSP-ST, RSPduo), no vendor API needed.
- Wideband waterfall with a channel cursor for SDR inputs.
- *Why here:* SDR input is what makes all bands available, and it needs its own DSP; doing it after the popular HF text modes keeps the decoder order Matthew chose.

**Phase 6: The rest of the HF modes, roughly by popularity, plus VHF/UHF modes (L)**
- HF, by judgment: RTTY, then FT4 and WSPR, then Olivia (and Contestia), then the remaining fldigi modes (MFSK, Thor, DominoEX, MT63, Hell, RSID), then SSTV, then FreeDV/RADE receive.
- **VHF/UHF (brought back; the earlier "skip until a VHF audio path exists" default is reversed):** APRS/AX.25 AFSK1200, 9600 packet, MSK144, Q65 VHF submodes, FM digital data such as POCSAG/FLEX headers, M17, ISS SSTV. DMR/D-STAR/Fusion: see Phase 6b for the digital voice plan.
- JT65, JT9, FST4/FST4W only if the Fortran/MSHV route makes them cheap.

**Phase 6b: Digital voice, D-STAR / DMR / Fusion / P25 (M to L)** (added 2026-12-14)

Codec route: [mbelib](https://github.com/szechyjs/mbelib) (ISC license, with a patent notice that leaves patent checks to the user). Patent status from public write-ups ([AE4JC, Nov 2026](https://ae4jc.com/articles/the-patent-between-your-sdr-and-dmr-audio/), [OpenBLIP25 patent notice](https://github.com/OpenBLIP25/blip25-vocoder/blob/main/PATENT_NOTICE.md)); not legal advice:
- D-STAR AMBE (full rate) and P25 Phase 1 IMBE: US patents expired (D-STAR's by Dec 2017). Can ship in the APK.
- AMBE+2 half rate (DMR, Fusion, NXDN, P25 Phase 2): US 8,359,197 is in force until 2028-05-20 (expired in Europe and Canada, March 2024). DVSI's US 12,451,151 (tone-frame detection, to 2042) touches the same bitstream; whether a decoder uses its method is unchecked.
- Packaging: D-STAR voice built in. DMR/Fusion/NXDN voice as an optional add-on the user downloads and enables, kept out of the public APK until the 2028 expiry. Alternative for users who want a licensed path: a ThumbDV / DV3000 USB vocoder (AMBE-3000 chip).

Checkpoints (each must pass before the next starts):
1. **Prereq:** USB SDR IQ path and NFM demodulator working on the phone (Phase 5).
2. **Data only, no codec:** decode DMR (color code, slot, source/talkgroup IDs, talker alias, GPS) and D-STAR headers and slow data (callsigns, message, D-PRS). Show who is talking. Harness corpus of recorded IQ with known contents.
3. **D-STAR voice:** mbelib AMBE 3600x2400 decode to the speaker, built into the APK. Pass: intelligible audio on recorded and live repeater traffic; CPU under budget with the waterfall running.
4. **P25 Phase 1 voice (IMBE):** same bar as checkpoint 3.
5. **Add-on mechanism:** an optional, separately downloaded module that the user installs and enables, with a plain notice about the US patent. The main APK never contains AMBE+2 code.
6. **DMR / Fusion / NXDN voice via the add-on:** AMBE+2 half-rate decode. Pass: intelligible DMR on both slots, Fusion DN mode.
7. **ThumbDV / DV3000 option:** USB serial vocoder path as the licensed alternative for all AMBE modes.
8. **After 2028-05-20:** re-check patents (including US 12,451,151) and fold AMBE+2 into the main APK if clear.

Receive only. Digital voice TX belongs to Phase 8 and needs a licensed vocoder or the post-2028 status.

**Phase 7: Accessibility (M)**
- Voice transcription of received SSB/AM/FM with an on-device engine (whisper.cpp or Vosk), off by default, measured on a ham-voice corpus (3.8).
- TalkBack labels, large text, haptic/flash alert when your callsign is decoded, text-to-speech readout of decodes.
- Can run in parallel with earlier phases if Matthew wants it sooner.

**Phase 8: Transmit, opt-in (L)**
- Transmit master switch, TxController, idle TX watchdog, Halt TX, opt-in automation as in 3.6; PTT drivers: CAT, RTS/DTR, VOX/none.
- USB audio output, calibrated level, tune tone, dummy-load test mode; bench checks from the hardware matrix (6.1).
- Order follows the receive order: FT8, JS8, CW, PSK31, then the rest. SDRs are receive-only inputs; transmitting goes through a rig.
- **Phrase and macro picker (every mode, Matthew 2026-12-14):** a bottom-sheet picker of common phrases next to the message entry, so most transmissions are a tap or two instead of typing on a phone.
  - FT8/FT4: the standard WSJT-X Tx1–Tx6 sequence (CQ, grid, report, R+report, RR73/RRR, 73), with free-text and the operator's own saved messages.
  - CW, PSK, RTTY and other keyboard modes: fldigi-style macros with variables (`<MYCALL>`, `<CALL>`, `<RST>`, `<NAME>`, `<QTH>`, `<GRID>`, `<TIME>`), defaults for CQ, answer-CQ, exchange, brag, 73/SK and QRZ?, all editable and reorderable.
  - Per-mode macro sets, import/export, and a "recent" row; selecting a skimmer or decode row fills `<CALL>` and sets the TX offset to that signal.
- **JS8 full parity with JS8Call (Matthew 2026-12-14):** everything the JS8Call desktop app does, as opt-ins under 3.6.
  - Directed messages and the standard commands (for example SNR?, INFO?, GRID?, STATUS?, HEARING?, QUERY MSGS, MSG, ACK, AGN?), @ALLCALL and group calls, and relaying through other stations.
  - Heartbeat (@HB) with replies, AUTO reply to directed queries, saved and canned messages, and the full speed selection.
  - Band activity and call activity views, a per-callsign conversation view, and the message inbox with store-and-forward.
  - Spotting and grid reporting when the operator enables them; verify each command and behavior against the JS8Call-improved source before shipping.
- **TX entry point on Receive (Matthew 2026-12-14):** a TX button on the Receive filter row (beside the search icon and "To me") opens a popup sheet with the message entry, the phrase picker, the TX offset, Enable TX and Halt. The waterfall shows the dashed TX offset line.
- **Reply from a decode (Matthew 2026-12-14):** tapping or long-pressing a received message opens reply actions for that station: in FT8/FT4, start the standard sequence with them (Tx1 or the reply to their CQ/report, as WSJT-X does on double-click); in JS8, reply directed, query (SNR?, GRID?, INFO?), or open the conversation; in CW/PSK, fill `<CALL>` into the macros. Choosing a reply sets the TX offset to that signal (or keeps your own offset if the operator prefers, as the WSJT-X "Hold Tx Freq" option does) but never keys TX unless TX is already enabled.
- Each skimmer and receive engine exposes a target offset (the selected signal), so TX can reply on that frequency without new receive code.

**Phase 9: Stretch (S to L each)**
- RX888 MKII on Android (4.7 spike first); WebSDR.org.
- Bluetooth CAT first (SPP/BLE, e.g. IC-705); Bluetooth audio experimental.
- Network rig clients (rigctl, FLrig, Icom LAN); more rigs (Yaesu/Kenwood/Elecraft ASCII CAT).
- Satellite modes and weather satellites if cheap; RADE/FreeDV TX; ARDOP only with an operator-armed ARQ session.
- Optional: map, full-band chart, PSK Reporter-style upload (all off by default).

**Biggest risks:** (1) decoder parity with desktop references, including Fortran/MSHV route; (2) building a real on-air corpus with trustworthy ground truth; (3) SDR DSP load and CPU/thermal limits on the phone while decoders run; (4) SDRplay closed API and RX888 USB 3 / CPU demands; (5) speech transcription quality on noisy ham SSB; (6) scope creep: all modes, all bands, analog listening and accessibility is a large product, so keep the gates.

**Receive-side additions (2026-12-14, from a review of qFT8's public manual; can land alongside any phase, none needs transmit)**
Chosen because each one helps today's receive-only app and fits without cluttering the main screens. The full review, with the reasons and the items not chosen, is kept outside the repo.
- **Heard-QSO log (M):** rebuild complete QSOs between other stations from decodes, shown as a view inside the Log tab.
- **Recorder and playback (M):** save audio as WAV and IQ as SigMF, with crop and share. It also feeds the real-data test corpus and the decoder harness (3.7).
- **Bundled demo clips (S):** short FT8, JS8, CW and PSK31 recordings in the app, so anyone can try the decoders without a radio. Use only recordings we have the right to ship.
- **Thermal and battery handling (S):** lower decode effort when the phone gets hot, and a help screen for battery-optimization settings that stop background receive.
- **Station list sheet (S):** per-callsign QSO state in a sheet or History view, not a new main tab.

Later candidates from the same review, not scheduled: spots feed with tap-to-tune on a nearby public Kiwi; backups, settings export and profiles; a rig check wizard and CAT console; clock sync from decoded FT8 timing; logbook uploads (Wavelog/Cloudlog, QRZ, Club Log, then LoTW); WSJT-X UDP output; opt-in mode-detector labels on the waterfall; a space weather card from NOAA; POTA/SOTA support; LQ8 receive from its published spec (check the reference library's licence first). Any online service must use its official API and primary data sources.

### 6.1 Hardware support and test matrix (starting point, not a test plan)

Matthew has on hand: two IC-7300s, an IC-705, a Digirig, a SignaLink, and an RX888 MKII. He has no test plan yet. This table lists what each combination would exercise; the details, order and pass criteria are still to be written.

| Rig / interface | Audio path (RX / TX) | CAT path | PTT path | What to verify |
|---|---|---|---|---|
| IC-7300 (x2), direct USB to phone | Rig's USB audio codec, both directions; rig demodulates | CI-V over the rig's CP210x serial port | CI-V command, or DTR/RTS if "CI-V USB Send" is set that way (AA2MF sheet) | Phone sees codec and serial together; sample rates offered; RX level and clipping; CI-V read of frequency/mode; PTT on/off and release on unplug; two identical rigs told apart by device id |
| IC-705, USB | Rig's USB audio codec; rig demodulates | CI-V over USB serial | CI-V command | Same as IC-7300; USB-C cable; RF susceptibility of the cable |
| IC-705, Bluetooth | Bluetooth audio via SCO/HFP (experimental) | SPP or GATT serial | CI-V over Bluetooth | CAT first: connect, read frequency, PTT on/off, link drop. Audio: compare decode count over SCO vs USB |
| Digirig (Mobile) with a rig | CM108 USB sound card, both directions | CP2102 serial port, if the rig cable carries CAT | RTS on the CP2102, or rig VOX | Phone enumerates sound card and serial; RTS PTT; audio levels |
| SignaLink USB with a rig | USB sound card, both directions | None (SignaLink has no CAT) | Interface relay keyed by audio (VOX-style) | Phone sees the sound card; TX audio keys PTT; release delay; frequency entered by hand |
| Two IC-7300s together | Two USB codecs on one phone/hub | Two serial ports | As above | Device disambiguation, hub power, one rig on dummy load and the other receiving |
| Phone mic | Built-in mic, RX only | None | None | Acoustic coupling from a rig speaker; mic rule (no speaker while mic open) |
| Public web SDR (KiwiSDR) | Network audio, RX only | None | None | Baseline receive path; corpus capture |
| Network SDR IQ (rtl_tcp, SpyServer, Kiwi IQ, OpenWebRX) | Network IQ, demodulated in app | Server tuning commands | None | Stream type, sample format, tuning latency, dropouts |
| RTL-SDR (USB) | USB IQ, demodulated in app | n/a | None | Driver route (bundled vs driver app); HF via direct sampling or upconverter (unverified per dongle); CPU load |
| HackRF (USB) | USB IQ | n/a | None | USB bandwidth, CPU load |
| Airspy R2 / Mini / HF+ (USB) | USB IQ | n/a | None | Fresh NDK build of libairspy; HF+ low-rate streaming |
| SDRplay RSP (USB) | USB IQ through libmirisdr-6 over libusb | n/a | None | Each RSP model Matthew owns: enumerate, firmware load, stream, antenna ports, gain |
| RX888 MKII (USB 3) | USB IQ, up to 256 MB/s at full rate | n/a | None | Enumerate, load FX3 firmware, stream at lowest rate, measure dropouts, CPU, power (4.7) |
| Speaker / headphones | Audio out | n/a | n/a | Listening latency; Bluetooth headphones latency; USB audio output routing |

Open items for the matrix: which phone/tablet is the test device, USB hub and charging arrangement, whether any device needs a powered hub, and which SDRs Matthew owns besides the RX888 MKII. All unverified until tried.

---

## 7. Decisions and remaining questions

### 7.1 Matthew's decisions (2026-12-13)

1. **TX automation:** match the desktop apps (WSJT-X, JS8Call, fldigi) as opt-in features. transmit is off until enabled. Auto-sequencing, JS8 auto-reply/heartbeat, and CQ/WSPR beacons are explicit opt-ins with the same behavior and safeguards the desktop apps use (TX watchdog, Halt TX). This replaces the earlier "only an explicit operator tap keys TX" rule; a received decode alone never enables TX. See 3.6.
2. **Mode priority:** JS8, CW, PSK31 first, then the rest roughly by popularity. Reflected in section 6.
3. **Hardware:** two IC-7300s, an IC-705, a Digirig and a SignaLink are available; no test plan yet. Starting matrix in 6.1.
4. **Decoder quality:** "decoders need to be fixed and robust." Made a top-level principle with a harness and parity bar (3.7), Phase 1, blocking new modes.
5. **Three equal input sources:** (a) plain audio (phone mic, USB sound devices, Bluetooth), (b) rig with audio plus CAT, (c) SDRs, local USB (RTL-SDR, Airspy, SDRplay, HackRF, RX888 MKII) and network (KiwiSDR, OpenWebRX, rtl_tcp, SpyServer, maybe WebSDR.org). All feed the same decoders and waterfall (3.1).
6. **Receive: all modes, all bands,** including VHF/UHF now that SDRs provide them (2.11). Reverses the earlier "skip VHF until an audio path exists" default.
7. **Analog voice and listening modes on receive:** SSB, AM, synchronous AM, narrow and wide FM, CW by ear, with filter width, AGC, noise reduction/blanker, squelch and audio out (2.10). For a rig input the radio demodulates and the app plays or decodes the audio.
8. **Accessibility:** live transcription of received voice, plus related features (3.8).

### 7.2 Defaults Volt took for the other questions (change any of them)

| Topic | Default |
|---|---|
| Decoder route | 1 to 2 day Fortran/flang spike, then MSHV C++ fallback; ft8_lib only as a temporary bridge; ft8mon is the current FT8 replacement on fix/decoders (2.2, 3.7). |
| Bluetooth | Bluetooth CAT first; Bluetooth audio experimental. |
| Positioning vs qFT8 | Open, full-shack toolbox that adds modes in order of quality; not a race to 281 modes. Web SDR is one of three equal inputs, no longer the headline by itself. |
| License and distribution | GPL-3, private repository for now; no store decision. |
| wip/0.6.12 | Stays the home of the unproven decoder until the S24 is attached. |
| VHF modes | **Reversed 2026-12-13:** in scope for receive (Phase 6), because SDRs provide VHF/UHF. |
| SDR driver route | Try the driver-app client route first for a spike, then bundle RTL-SDR (4.6). Estimate. |
| Transcription engine | Whisper (whisper.cpp) on-device by default, per Matthew 2026-12-13 (Whisper works well in his SIGINT setup). Model tier picked automatically from phone RAM and a quick benchmark, so most modern phones work. Fully on-device; no server option (Matthew, 2026-12-13). Vosk is the fallback for very low-end phones. |

### 7.3 Still open

1. **Harness thresholds:** are the proposed recall and false-decode limits in 3.7 acceptable, and how large should the corpus be per mode?
2. **Corpus capture:** can Matthew record on-air audio from his own radios and SDRs for the corpus, or should it come only from public web SDRs?
3. **CI location:** GitHub Actions on the private repo, or a self-hosted runner on one of Matthew's machines?
4. **Watchdog defaults:** keep the desktop defaults (WSJT-X 6 min, JS8Call 60 min), or pick QSO2Go's own per mode?
5. **Two IC-7300s:** dual-rig support (for example one RX and one TX), or only a bench setup?
6. **Test device and hardware matrix:** which phone/tablet, and when to turn 6.1 into a real test plan.
7. **SDR inventory:** which of RTL-SDR, Airspy, SDRplay and HackRF does Matthew own, besides the RX888 MKII?
8. **Accessibility priority:** should transcription and TalkBack work move earlier than Phase 7?
9. **Listening audio processing:** should optional noise reduction be offered on rig audio, or only on SDR audio?

---

## 8. Sources

Repos and apps: [qFT8](https://qft8.com/) and [source repo](https://github.com/lquesada/qFT8) · [FT8CN](https://github.com/N0BOY/FT8CN) · [ft8_lib](https://github.com/kgoba/ft8_lib) · [MSHV](https://github.com/LZ2HV/MSHV) · [WSJT-X user guide](https://wsjt.sourceforge.io/wsjtx-doc/wsjtx-main-3.0.0.html) · [WSJT-X release notes](https://raw.githubusercontent.com/WSJTX/wsjtx/HEAD/Release_Notes.txt) · [JS8Call-improved](https://github.com/JS8Call-improved/JS8Call-improved) · [fldigi](https://github.com/w1hkj/fldigi) · [AndFlmsg](https://github.com/VK2ETA/AndFlmsg) · [Robot36](https://github.com/xdsopl/robot36) · [QSSTV](https://github.com/ON4QZ/QSSTV) · [Dire Wolf](https://github.com/wb2osz/direwolf) · [multimon-ng](https://github.com/EliasOenal/multimon-ng) · [APRSdroid](https://github.com/ge0rg/aprsdroid) · [codec2_talkie](https://github.com/sh123/codec2_talkie) · [codec2](https://github.com/drowe67/codec2) · [radae](https://github.com/drowe67/radae) · [rade_c](https://github.com/freedv/rade_c) · [RADE_decode_Android](https://github.com/pepefrog1234/RADE_decode_Android) · [FreeDV-RADEV1-Android](https://github.com/byf3332/FreeDV-RADEV1-Android) · [ardopcf](https://github.com/pflarue/ardop) · [Pat](https://github.com/la5nta/pat) · [VARA terms](https://varamodem.com/wp-content/uploads/2026/04/Terms-of-use.pdf) · [mfsk-core](https://github.com/jl1nie/mfsk-core)

Android and I/O: [USB audio (AOSP)](https://source.android.com/docs/core/audio/usb) · [Oboe](https://github.com/google/oboe) and [Oboe full guide](https://android.googlesource.com/platform/external/oboe/+/refs/heads/master/docs/FullGuide.md) · [Oboe #1710 (USB latency)](https://github.com/google/oboe/issues/1710) · [Android USB host](https://developer.android.com/develop/connectivity/usb/host) · [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) · [Hamlib README.android](https://github.com/Hamlib/Hamlib/blob/master/README.android) · [Bluetooth audio manager guide](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager) · [AOSP SCO codec map](https://chromium.googlesource.com/aosp/platform/packages/modules/Bluetooth/+/e145a3ec0711471c0d9242b629697261c9dd7d80/system/bta/ag/bta_ag_sco.cc) · [Bluetooth mic gist](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b/) · [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types) · [Android time source](https://source.android.com/docs/core/connect/time-source) · [network time detection](https://source.android.com/docs/core/connect/time/network-time-detection) · [kiwiclient](https://github.com/jks-prv/kiwiclient) · [Termux flang build](https://github.com/termux/ndk-toolchain-clang-with-flang/blob/main/build-flang.sh) · [octave-android Fortran gate](https://github.com/tzhazuma/octave-android)

Popularity and desktop TX behavior: [PSK Reporter statistics](https://pskreporter.info/stats) · [JS8Call-improved user guide](https://js8call.com/JS8Call-improved/d6/d14/md_docs_2user__guide_2JS8Call__User__Guide.html) · [WSJT-X Configuration.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/Configuration.cpp) · [WSJT-X mainwindow.cpp](https://github.com/WSJTX/wsjtx/blob/HEAD/widgets/mainwindow.cpp) · [JS8Call-improved mainwindow.cpp](https://github.com/JS8Call-improved/JS8Call-improved/blob/HEAD/JS8_UI/mainwindow.cpp)

Hardware and field reports: [Digirig Mobile guide](https://digirig.net/getting-started-with-digirig-mobile/) · [Digirig Android software thread](https://forum.digirig.net/t/android-software/141) · [SignaLink FAQ](https://tigertronics.com/slusbfaq.htm) · [SignaLink USB](https://tigertronics.com/slusbmain.htm) · [IC-7300 USB setup sheet (AA2MF)](https://www.sparc-club.org/wp-content/uploads/2020/09/IC-7300-FSK-USB-SETUP-AA2MF.pdf) · [IC-705 FAQ](https://icomamericasupport.zendesk.com/hc/en-us/articles/35050966822036-IC-705-Instructions-and-FAQs) · [FT8CN rig-control thread](https://forums.ham2k.com/t/rig-control-for-android-via-code-from-n0boy-ft8cn) · [FT8 on Android decode test (Kholia)](https://rfcorner.in/posts/ft8-decoding-challenges/)

SDRs, DSP and network protocols: [RTL-SDR driver for Android](https://github.com/signalwareltd/rtl_tcp_andro-) · [osmocom rtl-sdr](https://github.com/osmocom/rtl-sdr) · [rtl_tcp.c](https://github.com/osmocom/rtl-sdr/blob/master/src/rtl_tcp.c) · [SDR Touch](https://play.google.com/store/apps/details?id=marto.androsdr2) · [libairspy](https://github.com/airspy/airspyone_host) · [airspyhf](https://github.com/airspy/airspyhf) · [airspy_android](https://github.com/demantz/airspy_android) · [HackRF](https://github.com/greatscottgadgets/hackrf) · [hackrf_android](https://github.com/demantz/hackrf_android) · [SDRplay Hardware API](https://sdrplay.com/hardware-api/) · [SDR++](https://github.com/AlexandreRouma/SDRPlusPlus) · [SDR++ Brown](https://github.com/sannysanoff/SDRPlusPlusBrown) · [android-sdr-kit](https://github.com/AlexandreRouma/android-sdr-kit) · [SpyServer protocol header](https://github.com/AlexandreRouma/SDRPlusPlus/blob/master/source_modules/spyserver_source/src/spyserver_protocol.h) · [RX-888 MKII](https://www.rx-888.com/rx/) · [OnAir RX888 notes](https://on-air.dev/docs/radios/rx888/) · [rx888-firmware](https://github.com/ringof/rx888-firmware) · [rx888_stream](https://github.com/rhgndf/rx888_stream) · [Galaxy S24 USB port](https://cablebabe.com/devices/samsung-galaxy-s24-2024/) · [kiwiclient](https://github.com/jks-prv/kiwiclient) · [OpenWebRX](https://github.com/luarvique/openwebrx) · [OpenWebRX connection handling](https://deepwiki.com/jketterl/openwebrx/3.1-connection-handling) · [sdrstream](https://github.com/Chaim12345/sdrstream) · [liquid-dsp](https://github.com/jgaeddert/liquid-dsp) · [csdr](https://github.com/ha7ilm/csdr) · [jketterl/csdr](https://github.com/jketterl/csdr) · [N6JET on open and closed digital voice](https://www.n6jet.com/open-closed-dv-software.html) · [M17 spec](https://spec.m17project.org/files/M17_spec.pdf)

Speech-to-text: [whisper.cpp](https://github.com/ggml-org/whisper.cpp) · [Vosk API](https://github.com/alphacep/vosk-api) · [Vosk models](https://alphacephei.com/vosk/models) · [Vosk Android](https://alphacephei.com/vosk/android) · [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) · [Small local speech-to-text on real HF radio (Nov 2026)](http://www.hamskey.com/2026/11/preliminary-test-small-local-speech-to.html)

Regulation: [47 CFR Part 97 (eCFR)](https://www.ecfr.gov/current/title-47/part-97)
