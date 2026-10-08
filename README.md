# QRG

Digital HF companion for Android. Operator callsign defaults to K4MBD. This repo is local-only. GPL-3.0-or-later.

## This build

Mic and speaker, not at the same time. Listen opens the phone mic and draws a level trace. Speaker plays a one-second 1 kHz tone, and only when the mic is closed. Grid is typed, or filled from one GPS fix.

## Verified on device

2026-10-08, S24 Ultra `SM_S928U1` at `192.168.50.67:41239` over the van VPN. Matthew confirmed mic, speaker, and one-shot GPS all work. Mic and speaker were not run at the same time.

## Later, not this phase

Band chart: a separate page, not the strip under the waterfall. FCC privilege by license class, ARRL plan sections (CW, data, phone), and the mode spots. Zoom and scroll. License class is still unknown, so the edges are not in the app.

## Decode

The shipped decoder is WSJT-X 3.0.2, not a reimplementation. `third_party/wsjtx-3.0.2/COPYING` is GPL-3, checked against tag `v3.0.2`. The phone does not decode yet. On this machine, the official `jt9` decoded `fixtures/ft8-k1abc-w9xyz.wav` to `K1ABC W9XYZ EN37`. A public KiwiSDR that had opened its API (DAB956, Cottbus, 40 m, 7.074 USB) produced 34 FT8 decodes in one slot through that same `jt9`. That is the live path until a radio is on the bench. USB audio stays in the design.

## Build

```bash
export JAVA_HOME=$HOME/android-toolchain/jdk-17.0.20.1+1
export PATH="$JAVA_HOME/bin:$HOME/android-toolchain/android-sdk/platform-tools:$PATH"
cd ~/projects/qrg
$HOME/android-toolchain/gradle-8.7/bin/gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

Install when the S24 is on adb. The old wireless address in the Skyfall notes may be stale. Do not hardcode it.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.drummonds.qrg/.MainActivity
```
