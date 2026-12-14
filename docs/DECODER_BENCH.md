# Decoder benchmark (fix/decoders, 0.7.0)

Method: real audio recorded from a public KiwiSDR (Westerville OH, USB 0-3000 Hz, compression off) with kiwiclient, 2026-12-14 ~03:03-03:50 UTC.
Corpus: FT8 40 m 7.074 MHz (27 slots), FT8 80 m 3.573 MHz (20 slots), JS8 Normal 40 m 7.078 MHz (~9.5 min, 37 periods). Host builds (x86-64, g++ -O3) of the exact app C/C++ sources
(tests/ft8/build_host.py mirrors CMakeLists.txt). Reference: WSJT-X 2.7.0 `jt9 -8 -d 3` (FT8), JS8Call 2.2.0 (JS8). "New (18 s)" is the app's real input: overlapping 18 s windows
(1 s lead + 17 s), with "+3.0 s" meaning the window was shifted to simulate 3 s of extra SDR delay. Counts are unique messages summed over slots.

## FT8

| Dataset | jt9 | Previous ft8_lib decoder (15 s, 512 B JNI buffer) | New (ft8mon, 18 s) | New, +3.0 s delay | New in jt9 (0 s) |
|---|---:|---:|---:|---:|---:|
| 40 m, 27 slots | 609 | 357 (59%) | 626 (103%) | 638 | 580 |
| 80 m, 20 slots | 561 | 367 (65%) | 563 (100%) | 554 (99%) | 544 |

The previous ft8_lib decoder under delay (earlier lab sweep, 40 m): 369 at 0 s, 358 at +2.0 s, 250 at +2.5 s, 22 at +3.0 s.
Messages the new decoder found that jt9 did not: 46 of 626 (40 m); ~half are valid-looking weak decodes or other-slot repeats, the rest are filtered garbage that slipped through. The plausibility filter rejected 0 of 1,599 jt9 messages.

CPU per slot (all threads, x86-64 Xeon VM): ft8_lib 0.02 s; ft8mon untuned 20 s (4 threads x 5 s cap); **final ft8mon 3.7 s median / 4.9 s max** (1 thread: 3.1-3.3 s median), wall ~1.6 s with 4 threads.
Emulating a 3x slower core by cutting the wall-clock cap to 3 s gave the same totals. Phone time is NOT measured; a mid-range arm64 core is plausibly 2-4x slower than this Xeon core, i.e. roughly 8-15 s CPU per slot spread over 4 threads (2-5 s wall on 4 big/mid cores, longer if throttled). Must be checked on the S24.

## JS8 Normal (unchanged decoder: JS8Call-improved port)

| Window | JS8Call 2.2.0 | 0.6.5 bridge (js8_decode.c) | 0.6.12 port |
|---|---:|---:|---:|
| 40 m A, 37 periods | 14 frames | 1 | 14 |
| 40 m B (manual gain), 35 periods | 12 | 1 | 12-14 |

## Regression suite
python3 tests/regression/test_decoders.py (about 55 s) on fixtures/regression (3.6 MB). See tests/regression/README.md.

## CW and PSK31 (added in 0.8.0)

Decoder: receive paths adapted from fldigi 4.1.23 (third_party/fldigi). Reference: the real fldigi 4.2.06 binary (Debian), run headless with the WAV played into it in real time over PulseAudio, AFC on, squelch off, CW speed tracking 5–40 WPM (CWSPEED 22, CWRANGE 18). Both decoders get the same carrier. CER = Levenshtein distance / reference length after normalising (CW upper-case, whitespace collapsed). Against fldigi, CER uses fldigi's text as the reference, so it measures disagreement, not who is right. For the ARRL clips the known text covers the whole practice session and the clip covers the start, so those rows use a semi-global alignment. CPU = host (x86, one core) CPU seconds per second of audio, measured by the CLI streaming in 20 ms chunks.

Measured 2026-12-14 on this branch. Harness lives outside the repo (fldigi runs in real time); the in-repo gate is tests/regression (CW/PSK class).

### CW, ARRL W1AW code-practice files (real audio, known text; first 120–240 s of each)

| File | QSO2Go vs text | fldigi vs text | QSO2Go vs fldigi | auto carrier vs fldigi | tracked WPM | CPU s/s |
|---|---|---|---|---|---|---|
| arrl_20.wav | 0.1% | 1.1% | 3.8% | 3.8% | 20.2 | 0.0010 |
| arrl_15.wav | 0.7% | 1.8% | 5.1% | 5.1% | 15.1 | 0.0010 |
| arrl_10.wav | 22.4% | 23.7% | 3.3% | 3.3% | 14.8 | 0.0009 |
| arrl_05.wav | 13.4% | 15.3% | 6.5% | 6.5% | 14.5 | 0.0012 |
| arrl_25.wav | 0.1% | 1.4% | 4.7% | 4.7% | 25.8 | 0.0010 |
| arrl_30.wav | 0.0% | 1.0% | 4.9% | 4.9% | 30.1 | 0.0010 |
| arrl_35.wav | 0.0% | 0.7% | 4.2% | 4.2% | 35.1 | 0.0010 |
| arrl_40.wav | 0.0% | 0.3% | 2.8% | 2.8% | 40.0 | 0.0010 |

### CW, on-air samples (sigidwiki.com, no known text)

| File | QSO2Go vs fldigi | fldigi chars | QSO2Go chars | CPU s/s |
|---|---|---|---|---|
| Cw_morse.wav | 35.9% | 39 | 44 | 0.0015 |
| OverlappingCWmorse.wav | 46.7% | 15 | 17 | 0.0014 |
| 432mhzmorse.wav | 66.7% | 12 | 12 | 0.0013 |
| CW_massive.wav | 43.7% | 238 | 265 | 0.0010 |

### CW, synthetic (tests/cwpsk/synth.py, 700 Hz, ~1 min each, SNR in 2500 Hz)

| File | QSO2Go vs text | fldigi vs text | QSO2Go tuned +80 Hz | QSO2Go auto carrier | CPU s/s |
|---|---|---|---|---|---|
| cw_05wpm_+10dB.wav | 0.0% | 108.3% | 0.0% | 0.0% | 0.0011 |
| cw_05wpm_+0dB.wav | 0.0% | 254.2% | 0.0% | 0.0% | 0.0011 |
| cw_05wpm_-5dB.wav | 4.2% | 95.8% | 4.2% | 4.2% | 0.0011 |
| cw_12wpm_+10dB.wav | 0.0% | 3.3% | 0.0% | 0.0% | 0.0012 |
| cw_12wpm_+0dB.wav | 0.0% | 13.3% | 0.0% | 0.0% | 0.0010 |
| cw_12wpm_-5dB.wav | 0.0% | 70.0% | 0.0% | 0.0% | 0.0010 |
| cw_20wpm_+10dB.wav | 0.0% | 3.0% | 0.0% | 0.0% | 0.0011 |
| cw_20wpm_+0dB.wav | 0.0% | 7.0% | 0.0% | 0.0% | 0.0012 |
| cw_20wpm_-5dB.wav | 9.0% | 55.0% | 9.0% | 9.0% | 0.0011 |
| cw_30wpm_+10dB.wav | 0.0% | 6.7% | 0.0% | 0.0% | 0.0012 |
| cw_30wpm_+0dB.wav | 0.0% | 8.7% | 0.0% | 0.0% | 0.0011 |
| cw_30wpm_-5dB.wav | 26.0% | 44.7% | 26.0% | 26.0% | 0.0011 |
| cw_40wpm_+10dB.wav | 0.0% | 6.0% | 0.0% | 0.0% | 0.0010 |
| cw_40wpm_+0dB.wav | 1.0% | 7.0% | 1.0% | 1.0% | 0.0013 |
| cw_40wpm_-5dB.wav | 58.8% | 50.8% | 58.8% | 58.8% | 0.0011 |
| cw_15wpm_0dB_hand.wav | 13.3% | 30.7% | 13.3% | 13.3% | 0.0011 |
| cw_25wpm_0dB_hand.wav | 29.6% | 24.8% | 29.6% | 29.6% | 0.0013 |

### PSK, on-air / published samples (sigidwiki.com)

| File | Mode | Carrier | QSO2Go vs fldigi | auto carrier vs fldigi | CPU s/s |
|---|---|---|---|---|---|
| BPSK31a.wav | BPSK31 | 1492 | 135.3% | 135.3% | 0.0003 |
| QPSK31.wav | QPSK31 | 1497 | 1.9% | 1.9% | 0.0004 |
| BPSK63.wav | BPSK63 | 1498 | 3.7% | 3.7% | 0.0004 |
| Multiple_BPSK-31.wav | BPSK31 | 2870 | 15.6% | 80.5% | 0.0003 |
| Psk-31-fec.wav | BPSK31 | 994 | 0.1% | 0.1% | 0.0002 |
| Psk-31-fec.wav | QPSK31 | 994 | 86.5% | 86.5% | 0.0002 |
| BPSK31a.wav | BPSK31 | 1500 | 0.0% | 0.0% | 0.0003 |

### PSK, synthetic (1000 Hz, 2 Hz drift, SNR in 2500 Hz)

| File | QSO2Go vs text | fldigi vs text | QSO2Go tuned +20 Hz | QSO2Go auto carrier | CPU s/s |
|---|---|---|---|---|---|
| bpsk31_+10dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| bpsk31_+0dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| bpsk31_-5dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| bpsk31_-10dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| qpsk31_+10dB.wav | 0.0% | 0.5% | 0.0% | 0.0% | 0.0003 |
| qpsk31_+0dB.wav | 0.0% | 0.5% | 0.0% | 0.0% | 0.0003 |
| qpsk31_-5dB.wav | 0.0% | 0.5% | 0.0% | 0.0% | 0.0003 |
| bpsk63_+10dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| bpsk63_+0dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |
| bpsk63_-5dB.wav | 0.0% | 0.0% | 0.0% | 0.0% | 0.0003 |

### Reading these tables

- ARRL clips: 15–40 WPM decode at 0–0.7% CER against the printed text (fldigi 0.3–1.8%). The 5 and 10 WPM files are the exception for both decoders (13–24%): the practice files start with a long announcement and speed changes, and both decoders' WPM trackers lock onto the wrong speed (the tracked WPM column shows ~14.5). Not fixed.
- Synthetic CW, +10 and 0 dB: 0–3% for every speed from 5 to 40 WPM, tuned, 80 Hz mistuned and auto carrier. fldigi fails outright on some of these (empty output at 20 and 40 WPM +10 dB with its default settings, wrong speed at 5 WPM).
- Synthetic CW at -5 dB and the hand-sent (jitter, drift, QSB) files are where it is weakest: 40 WPM -5 dB is 58.8% (fldigi 50.8%), 25 WPM hand-sent 29.6% (fldigi 24.8%). Those are not good enough to rely on; they are listed as open.
- On-air CW samples without known text (sigidwiki clips with several overlapping stations) disagree with fldigi by 36–67% — neither decoder is right on them; these rows show disagreement only. Cw_morse.wav is a case where QSO2Go reads "HA8A HA8A TEST …" and fldigi does not.
- PSK: synthetic BPSK31 at -10 dB, QPSK31 and BPSK63 at -5 dB are 0–0.5% CER (same as fldigi). BPSK31a.wav shows 135% at the file's apparent peak (1492 Hz): that is fldigi producing garbage at a 8 Hz mistune, QSO2Go reads "The quick brown fox…" correctly there; at 1500 Hz the two agree exactly (0.0%). Psk-31-fec.wav is BPSK31 with FEC, so the QPSK31 row on it is not meaningful.
- Multiple_BPSK-31.wav (several fading on-air signals): 15.6% against fldigi when tuned to the 2870 Hz signal. Auto carrier picks a different (stronger) station near 1271 Hz, so that row's 80% is a different-signal comparison, not a decode error.
- CPU: CW ≈ 0.001–0.0015 s CPU per second of audio, PSK ≈ 0.0003–0.0004, on this x86 host. Phone time is not measured; even at 5–10x slower that is under 1.5% of one core.
- fldigi reference is the Debian 4.2.06 binary; the decoder source adapted is 4.1.23 (the Debian source tarball was not reachable), so small logic differences between those two versions are possible.
