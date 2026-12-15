# Host decoder regression tests

The FT8 and JS8 WAVs in `fixtures/regression/` contain real on-air amateur radio audio
recorded from a public KiwiSDR in Westerville, Ohio, on 2026-12-14 at about
03:03–03:40 UTC. They are 12 kHz mono USB captures. The FT8 fixtures include
six 15-second slots on 40 m and 80 m and two 18-second windows of the same
busy 40 m slot, with 0 and 3 seconds of added delay. The two JS8 captures are
15-second Normal-mode slots on 40 m.

The six synthetic WAVs in `fixtures/regression/cwpsk/` are 8 kHz mono
captures of CW at 8, 20, and 35 WPM and of BPSK31, QPSK31, and BPSK63.
The 35 WPM fixture includes hand-keying jitter, carrier drift, and fading.
The generator uses fixed seeds for repeatable waveforms.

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
The CW/PSK class also reports a skip if g++ is missing.
The builds write to `qso2go-ft8-host`, `qso2go-js8-host`, and
`qso2go-cwpsk-host` under `${TMPDIR:-/tmp}`.
The stored references are sufficient for a test run.

With Gradle available, run `gradle :app:hostDecoderRegression` from the
repository root to invoke the same Python suite. This is a standalone
verification task. `testDebugUnitTest` runs independently.

## Real-capture regression

The two 40 m KiwiSDR CW excerpts in `fixtures/regression/cwreal/` cover a
strong fading station at KB5AVY and intermittent signals alongside a steady
carrier at M9PSY. `ground_truth.json` stores signal pitches and reference
decodes, which can include noise. `CAPTURES.md` lists the full recordings
and their checksums. Run the standalone skimmer test from the repository root.

```sh
mkdir -p /tmp/skim-test
TMPDIR=/tmp/skim-test python3 tests/skimmer/test_real.py
```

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

Run the CW/PSK fixture generator from the repository root with NumPy
installed.

```sh
python3 tests/cwpsk/make_fixtures.py
```

The script rewrites the WAVs and prints the synthesis metadata. The
checked-in `fixtures/regression/cwpsk/ground_truth.json` also records the
known sent text, fldigi 4.2.06 output, and fldigi's character error rate
(CER) against the sent text. The fldigi reference was captured by feeding
each WAV in real time via PulseAudio to a headless fldigi with AFC on,
squelch off, and CW tracking set to 5–40 WPM. If the waveform changes,
repeat that capture and update the stored metadata, decoded text, and CER.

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
- For CW/PSK, the suite collapses whitespace and uppercases CW before
  computing CER against the sent text. CER must be at most 0.05 for
  each fixture except `cw_35wpm_3dB_hand`, which allows 0.12. These limits
  apply at the stored carrier, with a +60 Hz CW or +15 Hz PSK offset,
  and with auto carrier selection. At the stored carrier, CER must also
  be within 0.03 of the fldigi CER or better.
- The C ABI must produce the same text as the WAV helper with 160- and
  37-sample streaming chunks for one CW and one BPSK31 fixture. Running
  those decoders in parallel threads must reproduce the individual
  results. A missing path must return -1 with a `wav error` message, and
  a 16-byte output buffer must stay in bounds and end in NUL.
- CW speed must track 20 WPM within 15% and 8 WPM within 20%. The sum
  of process CPU time for the tuned WAV decodes, divided by their
  total audio duration, must be less than 0.02 CPU seconds per audio
  second.
