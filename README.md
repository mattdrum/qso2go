# QRG

Receive-first digital HF companion for Android. Operator callsign defaults to K4MBD. GPL-3.0-or-later, local-only repository; no remotes or publishing.

## Current build: 0.6.12 / 44

- **Main** starts the app: source/setup, compact selected public SDR, searchable receiver popup, separate Band / Mode / Dial selectors, manual dial, grid and Start / Stop. Band/mode changes automatically choose the main existing table dial and retune the active SDR socket. Manual or alternate dial choices remain until the next band/mode change.
- **Receive** shows the real-input waterfall with the frequency reference on the same 0–3000 Hz axis. The public SDR path decodes FT8 with the MIT-licensed ft8mon decoder in `third_party/ft8mon`. The shipped JS8 decoder is the JS8Call decoder in `third_party/js8call-improved`, GPL-3, notices kept. It is the phone decoder. The simplified `js8_decode.c` file is not the project decoder.
- **History** is persisted, searchable and scrollable, scoped to the current band and mode across that pair's dials. Other context and unknown legacy metadata are excluded from the view, not erased. Receive's decode list is scoped more narrowly to the exact dial.
- **Log** separately displays searchable, scrollable saved ADIF. A heard decode is not a QSO. Logging requires completed-contact confirmation and an operator-entered actual UTC date; no default to today's date or current tuning. Decoded message reports are not receiver SNR and are not copied into RST_RCVD. Legacy log records are preserved and labeled potentially unverified.

Switching tabs does not stop receive. Stop stays available in the fixed header. Mic capture and the speaker diagnostic are never active together. Grid is typed or filled from a one-shot GPS fix. Speaker/fixture tests are collapsed under Diagnostics; fixtures are not inserted as live traffic.

## Limits, not shipped claims

Only the FT8 bridge and JS8 unpacker are connected to live SDR. On JS8, receive tries Normal, Fast, Turbo, Slow, and Ultra at the same time. The JS8 capture path now uses two-period overlapping PCM windows, advancing one period at a time, so every full frame after stream warmup fits a window regardless of fixed transport delay. It does not measure latency or determine the transmitter's precise UTC slot. Each speed keeps its own symbol length and Costas sync. There is no receive speed picker. Speed selection is transmit-only, and transmit is not implemented. WSJT-X is the intended FT8 decoder target, **not the implementation in this APK**. JS8 is not claimed to match JS8Call. Ultra is defined by the pinned source and is rarely used on the air. Mic decoding, USB input routing, other decoders, measured clock offset, map, full-band chart and ADIF import/export/editing are not implemented. Current activity is portrait-only. Audio objects still belong to the Activity with a foreground keepalive service: tab switches were observed with receiving still active, but Home/process death/activity recreation is not fully verified and is not a fully service-owned receive lifecycle.

This is not a transmitter: no CAT, PTT, auto-log, LoTW or invented SNR/DT/frequency offsets. Missing history dates prevent automatic QSO dating; the confirmation flow requires the actual date. Existing ADIF is shown raw rather than pretending a full parser/editor exists.

## Verification

See [UI rework](docs/UI_REWORK.md) and [device/review evidence](docs/UI_QA.md). Prior audio confirmation: 2026-10-08, Matthew confirmed mic, speaker (separately) and one-shot GPS on S24 Ultra SM-S928U1. Current test/device observations are kept separate from that user confirmation.

```bash
export JAVA_HOME=$HOME/android-toolchain/jdk-17.0.20.1+1
export PATH="$JAVA_HOME/bin:$HOME/android-toolchain/android-sdk/platform-tools:$PATH"
cd ~/projects/qrg
python -m unittest discover -s tests -p test_tabbed_ui.py
$HOME/android-toolchain/gradle-8.7/bin/gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Host UI tests enforce source wiring; they are not a substitute for on-device interactions.

Discover the current wireless adb target; do not assume an old port remains valid. Upgrade with `adb -s <device> install -r app/build/outputs/apk/debug/app-debug.apk` and launch `adb -s <device> shell am start -n com.drummonds.qrg/.MainActivity`. Never install an APK from a Gradle invocation whose unit tests failed.
