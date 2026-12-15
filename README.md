<p align="center"><img src="docs/banner.png" alt="QSO2Go: all-modes ham radio toolbox for Android" width="800"></p>

# QSO2Go

**A full ham shack for your pocket.** QSO2Go aims to replace the shack on Android: receive and transmit across the digital and keyboard modes, rig control, SDR inputs, logging and maps, all in one free app. Today it decodes FT8, FT4, JS8, CW and PSK31 from your phone, shows the waterfall, keeps a QSO log, and plots who you've heard on a Maidenhead grid map.

QSO2Go is free software, licensed under the [GNU GPL v3 or later](LICENSE).

**Easy and open** is the guiding principle: simple enough for a new ham to use on a phone, with a clean screen and the advanced controls tucked away, and fully open source.

> **Status:** 0.9.5 is an early debug test build. **Transmit and rig control are not implemented yet in the current builds**; today the app receives and decodes only. It has been exercised by automated tests on a Linux host, but it has not yet had a full on-phone test pass. Expect rough edges and please report them.

## Features

- **Digital mode receive:** FT8, FT4, JS8 (Slow, Normal, Fast, Turbo and Ultra decoded simultaneously by default), CW, and PSK31 (BPSK31, QPSK31 and BPSK63). Other modes listed in the picker say *decoder unavailable* rather than pretending to decode.
- **Transmit and rig control are coming.** They are not in this build yet. When they arrive, transmit will be off until you switch it on, with the same safeguards as the desktop apps (Enable Tx, Halt Tx, watchdog), and nothing the app decodes will key a radio by itself.
- **Waterfall** of the live input with a frequency scale. In CW and PSK31, tap the waterfall to tune the decoder carrier, and use AFC, squelch and ±10 Hz nudges.
- **History** of heard decodes:
  - Compact rows (the default) show a slim header line with the UTC time, callsign, SNR and band/mode, then the **full message** in monospace, wrapped and never cut off. Tap a row to see dB, DT, Hz, grid and dial details.
  - JS8 filters hide heartbeats, auto-replies and fragments by default, with a count of hidden frames and a Show button.
  - Group by callsign, with JS8 directed conversations stitched into one thread.
  - Search by call, grid, band, mode or dial.
- **"To me":** messages addressed to your callsign are highlighted, WSJT-X style. A **To me** chip in History and on the Receive tab shows only messages to you plus your own replies in the same exchange. Optional sound and vibration alerts for messages to you are off by default.
- **QSO log** of operator-confirmed contacts, with **Share ADIF** and **Export ADIF**.
- **Map tab** with Maidenhead grid squares on a Natural Earth basemap. Grid labels are off by default and can be toggled. Tap a grid to list its stations.
- **Night theme** (red on black) for operating in the dark.
- **Accessibility:** TalkBack descriptions on controls, decode rows and the map; large touch targets; alerts when a receiver connection drops.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/main.png" alt="Main: station setup" width="240"></td>
    <td><img src="docs/screenshots/receive-ft8.png" alt="FT8 receive with waterfall and decode list" width="240"></td>
    <td><img src="docs/screenshots/history-js8.png" alt="History: JS8 grouped by callsign, full messages" width="240"></td>
  </tr>
  <tr>
    <td align="center">Main</td>
    <td align="center">FT8 receive</td>
    <td align="center">History (JS8, grouped)</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/history-tome.png" alt="History with the To me filter on" width="240"></td>
    <td><img src="docs/screenshots/receive-cw.png" alt="CW receive" width="240"></td>
    <td><img src="docs/screenshots/receive-psk31.png" alt="PSK31 receive" width="240"></td>
  </tr>
  <tr>
    <td align="center">"To me" filter</td>
    <td align="center">CW receive</td>
    <td align="center">PSK31 receive</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/log.png" alt="QSO log with Share and Export ADIF" width="240"></td>
    <td><img src="docs/screenshots/map.png" alt="Map tab with Maidenhead grids" width="240"></td>
    <td><img src="docs/screenshots/settings.png" alt="Settings" width="240"></td>
  </tr>
  <tr>
    <td align="center">QSO log</td>
    <td align="center">Map</td>
    <td align="center">Settings</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/history-before.png" alt="History before 0.9.1: single-line rows cut off the message" width="240"></td>
    <td><img src="docs/screenshots/history-ft8-detail.png" alt="History after 0.9.1: full messages, tap a row for details" width="240"></td>
    <td><img src="docs/screenshots/splash.png" alt="Splash screen artwork" width="240"></td>
  </tr>
  <tr>
    <td align="center">History before 0.9.1</td>
    <td align="center">History in 0.9.1, row tapped for details</td>
    <td align="center">Splash screen (artwork)</td>
  </tr>
</table>

## Install

1. Open the [Releases page](https://github.com/mattdrum/qso2go/releases) and download the latest `qso2go-*-debug.apk`.
2. These are **debug test builds**, signed with the Android debug key, for sideloading. They are not on Google Play.
3. On the phone, allow installs from the browser or file manager you used to download it (*Install unknown apps*), then open the APK and tap **Install**.
4. Requires **Android 8.0 (API 26) or newer**, on an **arm64** phone.

With adb: `adb install -r qso2go-0.9.5-debug.apk`.

Each release lists the APK's SHA-256 so you can check your download.

## Inputs

| Input | Status |
|---|---|
| Public web SDRs (KiwiSDR) | **Supported.** Pick a receiver, band, mode and dial. FT8, FT4, JS8, CW and PSK31 decode from it. |
| Phone microphone | **Supported.** Decodes FT8, FT4, JS8 (all speeds), CW and PSK31. |
| USB audio from a rig | Listed but **unavailable** in this build. |
| Rig CAT (USB or Bluetooth) | Planned. |
| USB SDRs over USB OTG: RTL-SDR (V3/V4 and other RTL2832U sticks) | **New, experimental.** Plug in with an OTG adapter, pick USB SDR. Gain, PPM, bias-T, direct sampling (V3 HF) and an upconverter offset with a Ham It Up preset. First on-phone hardware test pending. |
| SDRplay RSPs (via libmirisdr-6) | **New, experimental.** Plug in with an OTG adapter, pick USB SDR. Grant USB permission again if the receiver restarts after loading firmware. Gain, bias-T and antenna port selection on supported boards. First on-phone hardware test pending. |
| Airspy, HackRF, RX888 | Planned. |
| Other network SDRs (OpenWebRX, rtl_tcp, SpyServer) | Planned. |

## Building from source

Requirements:

- JDK 17
- Android SDK with compileSdk 34, plus NDK 26.3.11579264 and CMake 3.22.1 for the native decoders
- Gradle 8.7 (there is no Gradle wrapper in the repo)

Create `local.properties` with `sdk.dir=/path/to/android-sdk` (it is gitignored), then:

```bash
gradle --no-daemon :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/qso2go-debug.apk`.

### Tests

```bash
gradle --no-daemon :app:testDebugUnitTest          # JVM and Robolectric unit tests
python3 -m unittest discover -s tests -p 'test_*.py' # Python contract tests
python3 tests/regression/test_decoders.py            # host decoder regression on recorded and synthetic audio
```

The regression suite needs GCC, g++ (C++20) and the FFTW single-precision headers (`libfftw3-dev`). See [tests/regression/README.md](tests/regression/README.md).

## Roadmap

See [docs/ROADMAP.md](docs/ROADMAP.md) for the full plan: more decoders, USB audio, CAT and SDR inputs, then transmit.

**Later:** Windows and Linux desktop versions. They would use Compose Multiplatform for the UI, the same shared C/C++ decoders, and PortAudio, SoapySDR and Hamlib for audio, SDR and rig hardware. To keep that possible, decoder and protocol code stays platform-neutral; see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Brand

The logo, splash and banner are original artwork. Design notes, concepts, palette and the generator script are in [docs/brand/BRAND.md](docs/brand/BRAND.md).

## Credits and licenses

QSO2Go is licensed under the GNU General Public License, version 3 or later. See [LICENSE](LICENSE).

| Component | Used for | License |
|---|---|---|
| [fldigi](https://github.com/w1hkj/fldigi) | CW and PSK receive | GPL-3.0 |
| [ft8_lib](https://github.com/kgoba/ft8_lib) | FT4 decoder, earlier FT8 bridge and test audio | MIT |
| [ft8mon](https://github.com/rtmrtmrtmrtm/ft8mon) by Robert Morris, AB1HL | FT8 decoder | MIT |
| [JS8Call](https://github.com/jcodec/js8call) / JS8Call-improved | JS8 decoder | GPL-3.0 |
| [FFTW](https://www.fftw.org/) | JS8 FFT | GPL-2.0 or later |
| [pocketfft](https://github.com/mreineck/pocketfft) | FFT | BSD-3-Clause |
| [Natural Earth](https://www.naturalearthdata.com/) | Map basemap | Public domain |
| [cty.dat](https://www.country-files.com/) by Jim Reisert, AD1C | DXCC prefix data | MIT |
| [Barlow Semi Condensed](https://fonts.google.com/specimen/Barlow+Semi+Condensed) | Wordmark outlines in the logo and banner (no font is bundled) | SIL OFL 1.1 |
| [GridTracker2](https://gitlab.com/gridtracker.org/gridtracker2) | Map status colour palette (no code) | BSD-3-Clause |
| [Robot36](https://github.com/xdsopl/robot36) by Ahmet Inan (xdsopl) | SSTV decoder design: FM demodulation, sync and VIS detection, mode tables | 0BSD |

Boost and Eigen headers vendored with JS8Call-improved keep their own licenses. See `third_party/` and [app/src/main/assets/map/NOTICE.txt](app/src/main/assets/map/NOTICE.txt).

## Author

Matthew Drummonds, **K4MBD**.
