# Host decoder regression tests

The WAVs in `fixtures/regression/` contain real on-air amateur radio audio
recorded from a public KiwiSDR in Westerville, Ohio, on 2026-12-14 at about
03:03–03:40 UTC. They are 12 kHz mono USB captures. The FT8 fixtures include
six 15-second slots on 40 m and 80 m and two 18-second windows of the same
busy 40 m slot, with 0 and 3 seconds of added delay. The two JS8 captures are
15-second Normal-mode slots on 40 m.

## Running the suite

From the repository root, run either Python command:

```sh
python3 -m unittest discover -s tests/regression -p 'test_decoders.py'
python3 tests/regression/test_decoders.py
```

The Linux host builds need Python 3.9 or later, GCC, and a C++20-capable g++.
The JS8 build also needs single-precision FFTW development files
(`libfftw3-dev` on Debian and Ubuntu). The JS8 test reports a skip if g++
or the FFTW header is missing. The FT8 host build itself requires g++.
The builds write to `qso2go-ft8-host` and `qso2go-js8-host` under `${TMPDIR:-/tmp}`.
The stored references are sufficient for a test run.

With Gradle available, run `gradle :app:hostDecoderRegression` from the
repository root to invoke the same Python suite. This is a standalone
verification task. `testDebugUnitTest` runs independently.

## Rebuilding the references

The FT8 entries in `ground_truth.json` were generated with WSJT-X 2.7.0
`jt9` in FT8 mode at depth 3. Run this from the repo root with jt9 installed:

```sh
scratch=$(mktemp -d)
for wav in "$PWD"/fixtures/regression/ft8_*.wav; do
    case "$wav" in *_18s_*) continue ;; esac
    printf '\n%s\n' "${wav##*/}"
    (cd "$scratch" && jt9 -8 -d 3 -a "$scratch" -t "$scratch" "$wav")
done
```

For each 15-second WAV, take the message text after the `~` separator in
the decode rows. Collapse whitespace, remove trailing AP markers `a1`
through `a9` and `?`, canonicalize unresolved hashes such as `<...22>` to
`<...>`, and deduplicate the messages for the file's `jt9` array. Preserve
resolved callsigns. Copy the `ft8_40m_030945.wav` reference list to both
18-second entries. The windows carry the same transmissions, and
`added_delay_s` records the timing offset for each.

The JS8 references are the exact presented messages from this tree's
JS8Call-improved decoder. Desktop JS8Call 2.2.0 supplied the frame counts.

## What the checks measure

- The app's default FT8 configuration must return unique messages totaling
  at least 90% of the reference count for each 15-second slot and 85% for
  each 18-second window, rounded up. At least 85% of each file's reference
  messages must match exactly after normalization.
- Messages absent from the reference are limited to 12% of the returned
  set, with an allowance of at least three. The six 15-second slots
  together must reach 95% of their combined reference count. The decoder
  has a wall-clock budget, so these checks allow some run-to-run variation
  while exercising the production message filter.
- The 18-second median DT must be within 0.6 seconds of the baseline
  0.23 seconds plus the added delay. The busiest reference slot also
  exercises the 16,384-byte output buffer, sized for at least 100 messages.
  The native bridge must report zero and `no decode` for one second of
  silence, and return -1 for a missing WAV.
- Each stored JS8 Normal message must appear verbatim in its fixture's
  output, with no WAV error.
