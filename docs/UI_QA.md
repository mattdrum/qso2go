# Tabbed UI verification

## Current status (0.6.5 / 37)

Build 0.6.5 adds a terminal SDR callback: refusal, socket close/failure, or invalid audio rate releases the listener and returns the UI to Idle so Start can retry. S24 build 0.6.4/36 exposed the pre-fix failure: after `SDR refused the connection`, the header remained `LISTENING` and later band/mode taps updated the primary dial correctly but logged `SDR tuning failed: connection is closed`. On the S24 with 0.6.5/37, a receiver refusal returned to `IDLE`, Start was enabled again, and a subsequent connection supplied 12 kHz audio. While that Montana receiver was active, UIAutomator confirmed FT8→JS8 selected 20m 14.078 MHz, 40m JS8 selected 7.078 MHz, and returning to 20m restored 14.078 MHz. Logcat recorded queued WebSocket SET commands for 14078.000 and 7078.000 kHz. This is command-queue evidence, **not receiver acknowledgement or measured RF**. Receive showed JS8 all-speed UI, History was scoped to 20m JS8, Log remained separate, and the `LISTENING` header survived tabs. Home retained the foreground service and QRG notification; explicit Stop returned `IDLE` and cleared the foreground service. Evidence: scratch `qrg-qa/qa37-terminal-result.json`, `qa36-result.json` (harness name retained from earlier run), `qa36-retune-log.txt`, `qa37-home-result.json`, corresponding XML and dumpsys text. The first controlled UI pass had not yet observed a live JS8 decode.

The final post-review synchronization/status-guard adjustment was rebuilt and installed under the same versionCode 37; on-device `base.apk` SHA-256 matched the rebuilt local APK (`1c0a06f9d5f3661ba94bb6e8aa175c46a27a7ce1e7724c0d8de060209e9c3fb1`). On that exact APK, S24 logcat reported `JS8 all-speeds fixture PASS` for Normal, Fast, Turbo, Slow and Ultra (plus Normal `HELLO WORLD`). The PCM-vs-terminal race itself has not been stress-reproduced on device, and this fixture is not a live on-air decode.

## Subsequent live JS8 evidence and missed signals

While QRG 0.6.5/37 listened to a public SDR at 40m JS8 7.078 MHz, on-device logcat recorded a live `JS8 Normal bridge: VE7NHW: HB CN89` and later Normal `WD5EED: HB EM44`, `KC0CYR: CQ CQ CQ AP90`, `KM4PVB: HB EM65`, and `KI5ZLP: HB EM52`. The app's private persisted history contains these as 40m / JS8 / 7.078 / Normal rows. They are distinct from the asset fixture log. This verifies the live path for **some Normal-speed transmissions**, not parity or guaranteed reception of all visible traces and not live evidence for Fast/Turbo/Slow/Ultra.

Many other live slots logged `no decode`. A saved 15-second 12-kHz Normal WAV had a valid 180,000-sample file, nonzero audio (peak 13,165; RMS about 3,331), and a zoomed spectrum with no unambiguous JS8 tone sequence. The screenshot’s prominent trace near 350–400 Hz is above the decoder’s 200-Hz lower bound, but a waterfall trace does not prove the waveform is JS8 or decodable. A low-RTT host-to-S24 wall-clock probe measured the phone about 39 ms ahead of this host (host NTP synchronized; phone automatic time enabled), so a multi-second phone-clock error is not indicated; network audio latency and sample/slot boundary placement remain unmeasured. The Receive search placeholder still says “FT8” even when JS8 is selected, and the match count is persisted rows, not proof of current traffic. Capture a failing slot with known JS8 reference or compare against JS8Call before attributing every missed signal to the decoder.

Build 0.6.4 preserves resampling phase across Kiwi audio packet boundaries and bounds accepted receiver audio rates and SND packet sizes. Host tests and APK assembly passed; it was subsequently installed on the S24, where UI tuning and the dead-socket failure above were observed, but live on-air decoding was not proven. The parser bound applies after a WebSocket frame is received; it does not bound the network frame before reception. This file's detailed UI acceptance observations below are for **0.6.0 / 32**, not current device acceptance. Subsequent builds integrated JS8 Normal and then all five receive speeds. The 0.6.3 APK was installed on an S24 and its on-device all-speed *fixture* passed for Normal, Fast, Turbo, Slow and Ultra; `HELLO WORLD` passed for Normal. Earlier host `:app:testDebugUnitTest :app:assembleDebug`, JS8 host fixture tests, and ten Python UI source-contract tests passed. These checks do **not** establish live on-air decode or correct slot timing. The original device QA script under scratch expects `JS8 decoder unavailable` and is obsolete; use the current `qrg_live_qa36.py` as the evidence harness and adapt its version checks for 0.6.5.

## Historical 0.6.0 artifact and automated checks

UI build: **0.6.0 / versionCode 32**, arm64 debug APK at `app/build/outputs/apk/debug/app-debug.apk` (also preserved as `app/build/outputs/apk/debug/qrg-0.6.0-ui32.apk`).

- Baseline `:app:testDebugUnitTest` passed before edits.
- Final `:app:testDebugUnitTest :app:assembleDebug`: BUILD SUCCESSFUL; XML reports count **32 JVM tests, zero failures/errors/skips**.
- `python -m unittest discover -s tests -p test_tabbed_ui.py`: **8 passed**. These are source-wiring contracts, not Compose interaction tests.
- Red checks were observed for missing tabs, unsupported decoder gating, confirmation/date wiring, output space, auto-primary dial wiring, History scope, tuning command telemetry and late PCM guards. The ADIF report regression failed before its production fix. The new History JVM test failed for its missing band/mode filter before implementation, then passed (subsequently refactored from reflection to direct calls).
- `:app:lintDebug`: **2 errors / 9 warnings**, not clean. A separate unmodified HEAD archive under scratch was built with lint and returned the same **2 errors / 9 warnings**: existing AudioRecord MissingPermission and service NewApi usage. These are baseline issues, not a new clean-lint claim.

## Independent review

Two separate headless reviewer sessions ran. The first reviewed a moving working tree, returned an internally inconsistent `passed` value with observations in blocking lists, and was not accepted as the final gate. Its suggestions led to using slotMode consistently, clearing selection after saving a QSO, and removing the unused date helper. The user's untracked `.hermes-tmp.mzB8ZF` was not removed despite that reviewer's suggestion.

The final reviewer read the frozen production diff and UI tests, returned **passed=true**, empty `security_concerns` and `logic_errors`. It did not claim to run Gradle or adb. Nonblocking suggestions: verify picker retune/settling (source path is `pickBand/pickMode -> applyPrimaryDial -> showTune -> retuneIfListening`), full JVM compile (performed), and stricter cross-thread state visibility. Invalid partial manual dial input deliberately invalidates a slot rather than risking stale attribution.

Review JSON: `/home/mdrummonds/.hermes/profiles/steward/cache/scratch/qrg-final-review.json`.

## Actual S24 observations and unresolved QA

Upgrade installs returned Success. Readback verified **SM-S928U1, Android 16, QRG 0.6.0/code32** at wireless adb `192.168.50.67:45267`. Do not assume that port will remain current.

Observed directly with UIAutomator/text and screenshots:

- Main setup appears on startup, with source, separate tuning controls, manual dial, Start/Stop and grid.
- Navigation reaches Receive, History and Log. Existing stored heard traffic is displayed, not manufactured fixtures; the log was empty. LISTENING/source/context remained displayed while switching those tabs during the earlier build's active SDR receive.
- The initial Receive layout left no usable list space at this phone's font settings. Waterfall was reduced to 110 dp and the legend/status compacted. Latest-device XML shows an actual FT8 decode row below search/counts; the list is no longer a clipped five-row mini-table.
- Latest mode picker is searchable and shows its updated main-dial policy text. Receiver popup showed a loading state and real live directory population in the earlier installed build.

**Do not treat full device acceptance as complete.** Repeated attempts were interrupted by concurrent phone activity (foreground Telegram and X, tab changes and scrolling between XML extraction and taps). In the latest short FT8→JS8 attempt the picker showed JS8, but the post-tap assertion still read `20m · FT8 · 14.074 MHz`. That assertion did **not** pass; there is not enough controlled evidence to attribute it solely to concurrency or claim the actual on-device auto-retune works. The code and tests implement automatic main-dial selection, but the exact user-reported phone regression needs a quiet device-QA window.

No final live `SDR queued: SET ... freq=14078.000` / `7078.000` evidence was obtained. The added telemetry reports WebSocket queue acceptance/failure, not a receiver acknowledgement; don't call a queued command a measured RF result. The script would require both command observations and updated headers, but it never completed. Final History band+mode scope, manual/alternative override behavior, confirmation cancellation, source switching, Home/notification retention and explicit Stop cleanup remain controlled-device acceptance checks to finish. No fabricated QSO was saved for testing.

Raw local XML/screenshots/logs and attempted QA scripts are under `/home/mdrummonds/.hermes/profiles/steward/cache/scratch/qrg-qa/` and `qrg_device_checks.py`. They are not committed; some contain operator context. Automated filter tests prove History includes alternate dials for the selected pair and excludes other bands/modes/unknown legacy context, without changing persisted history.

## Remaining product limits

FT8 SDR bridge only, not WSJT-X parity. Other decoders remain unavailable; separate JS8 work is not integrated into this build. Mic waterfall only, USB routing unavailable, no measured clock offset, no map/full-band chart, portrait activity, no ADIF parser/editor/import/export and no service-owned capture lifecycle migration. Log confirmation requires the actual date because existing history lacks dates; reports are omitted rather than guessed.
