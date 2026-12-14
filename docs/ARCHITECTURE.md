# Architecture notes

QSO2Go is an Android app today, but it is meant to grow into a full ham shack that can later run on Windows and Linux too (see "Later" in the README). These notes say where code should live so that door stays open. They describe the rule for new code; nothing is being refactored for it yet.

## The rule

**Decoder and protocol logic stays in platform-neutral code.** That means:

- Native decoders (ft8mon, ft8_lib, the JS8Call-improved decoder, the fldigi-derived CW and PSK code, and the bridges in `app/src/main/cpp/`) stay plain C/C++. Only the thin `bridge_jni.c` file knows about JNI. Everything it calls takes plain buffers and returns plain text.
- Kotlin that decides *what to decode and what it means* has **no `android.*` imports**: slot timing and collectors (`Ft8SlotCollector`, `SlotPcmWindow`), resampling, message parsing and unpacking, To-me matching, History grouping and filtering, Maidenhead and map math, ADIF read/write, frequency tables, time formatting, and settings *values* (`AppSettings`). These files should compile and be unit-testable on a plain JVM.
- Protocol and rig logic (CAT, CI-V, PTT, Kiwi/OpenWebRX/rtl_tcp clients, future transmit controllers and watchdogs) is written against small interfaces (an audio source that yields 12 kHz PCM, a rig that reads and sets frequency and mode) so the same code can run behind different hardware.

## The edges

Android-specific code lives at the edges and talks to the core through those interfaces:

- **Audio:** `AudioRecord` / `AudioTrack`, audio source selection, permissions.
- **USB and Bluetooth:** USB host access for audio interfaces, SDRs and serial CAT, Bluetooth CAT.
- **Services and lifecycle:** the foreground listening service, notifications, wake locks.
- **Storage:** SharedPreferences and file pickers (the core sees plain strings and streams).
- **UI:** Jetpack Compose screens, `MainActivity`, themes and resources.

## Where this stands

Not everything follows the rule yet. `MainActivity.kt` still mixes UI, audio and decode scheduling, and several UI files import `android.*`. New logic should go in neutral files, and logic you touch in `MainActivity.kt` should move out when it is practical. When a file has to import `android.*`, keep the import to the smallest possible wrapper.

## Desktop plan (Later)

A Windows and Linux version would use Compose Multiplatform for the UI, the same C/C++ decoders, and PortAudio for audio, SoapySDR for SDRs and Hamlib for rig control. The rule above is what makes that a port of the edges instead of a rewrite. Nothing is scheduled.
