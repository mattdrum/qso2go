# ft8mon

QSO2Go vendors the FT8 decoder by Robert Morris (AB1HL) from
[rtmrtmrtmrtm/ft8mon](https://github.com/rtmrtmrtmrtm/ft8mon) at revision
`1b36a13`, via the QSO2Go host bridge prototype. The unchanged MIT license in
[LICENSE.txt](LICENSE.txt) is compatible with QSO2Go's GPL-3.0-or-later license.

- Only the decoder sources and headers are included. QSO2Go provides the WAV
  bridge and build configuration.
- `util.cc` and `util.h` retain the prototype's removal of the libsndfile helpers
  and its use of a monotonic clock for decode deadlines.
- `unpack.cc` and `unpack.h` retain the prototype's synchronized callsign hash
  reset between slots and the explicit standard string include.
- `fft.cc` and `fft.h` replace FFTW and its planner, lock file, and diagnostics
  with double-precision pocketfft. The FFT API retains its transform sizes,
  padding and scaling, including the original 1/sqrt(N) factors on the
  real-to-full-complex forward and complex inverse transforms. Transform
  storage is per call and pocketfft caches plans under a mutex. QSO2Go uses
  single-threaded transforms inside ft8mon's decoder workers. The analytic
  signal helper uses `size_t` for sample counts and indices.
- `ft8.cc` drops the FFTW include and planner setting. `ft8.cc` and `osd.cc`
  declare the CRC and LDPC symbols with C linkage so `libldpc.c` builds as C.
  The unused local declaration of `ldpc_decode_log` was removed.
- QSO2Go bounds the strength-ordered candidate search in each pass. Each
  frequency worker stops after its share of the consecutive-miss allowance.
  A single worker gets half the allowance because it runs wide-band
  refinement and subtraction across the full search range.
  A newly accepted message resets the streak. Duplicates and rejected
  candidates count as misses, and skipped seeds do not count as attempts.
  Adjacent time or frequency seeds are skipped when the second-stage search
  covers nearly the same region. A pass without a cancellation ends that
  worker's search. Workers may cancel a message already reported by another
  worker, since each slice has its own residual. The final pass skips signal
  subtraction.
- The slot-wide monotonic deadline caps every worker, with checks between
  coarse grids, candidates, and decode attempts. A pass that cancels a
  signal reserves time for subsequent subtraction passes. The former
  final-pass deadline extension is gone. The existing entry-point signature
  is retained for callers using the C ABI.
- Coarse Costas search reuses FFT magnitudes. The second-stage default
  Costas metric evaluates only the required DFT coefficient for each symbol.
  Candidate downsampling shifts and filters only the bins used by its
  inverse FFT, and decoded-signal refinement reuses the current pass FFT.
  A configurable count of strongest-tone Costas matches gates the soft
  decoders. Triple-symbol soft decoding reduces over tones before computing
  bit maxima. The 20 Hz overlap on each side of internal slice boundaries
  is retained.
- Signal subtraction fits the decoded tones directly at their refined
  frequency in the residual using a two-quadrature least-squares fit.
  It retains the symbol transitions and applies the correction in place
  without the full-slot Hilbert transforms.
- `libldpc.c` initializes only the parity graph's used edges. Forward and
  reverse products compute all of a check's outgoing probabilities in
  linear time. The iteration limit and CRC checks are retained.

The Android bridge reads these environment variables once per decode.

| Variable | Default | Meaning |
| --- | ---: | --- |
| `QSO2GO_FT8MON_THREADS` | 4 | Frequency workers |
| `QSO2GO_FT8MON_PASSES` | 4 | Maximum passes per worker |
| `QSO2GO_FT8MON_BUDGET` | 9 | Slot-wide wall-clock cap in seconds |
| `QSO2GO_FT8MON_MISS` | 580 | Consecutive candidate misses per pass, divided by the worker count (minimum divisor 2), rounded up |
| `QSO2GO_FT8MON_MIN_SYNC` | 7 | Minimum strongest-tone matches among the 21 Costas symbols. Set to 0 to disable the gate. |
