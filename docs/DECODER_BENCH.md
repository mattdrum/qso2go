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
