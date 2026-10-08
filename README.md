# QRG

Digital HF companion for Android. Operator callsign defaults to K4MBD. This repo is local-only. GPL-3.0-or-later.

## This build

Mic and speaker, not at the same time. Listen opens the phone mic and draws a level trace. Speaker plays a one-second 1 kHz tone, and only when the mic is closed. Grid is typed, or filled from one GPS fix.

## Verified on device

2026-10-08, S24 Ultra `SM_S928U1` at `192.168.50.67:41239` over the van VPN. Matthew confirmed mic, speaker, and one-shot GPS all work. Mic and speaker were not run at the same time.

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
