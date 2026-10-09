# Tabbed UI verification

## Current status (0.6.4 / 36)

Build 0.6.4 preserves resampling phase across Kiwi audio packet boundaries and bounds accepted receiver audio rates and SND packet sizes. Host tests and APK assembly passed; this build has **not** been installed on the S24 because adb is disconnected. The parser bound applies after a WebSocket frame is received; it does not bound the network frame before reception. This file's detailed UI acceptance observations below are for **0.6.0 / 32**, not current device acceptance. Subsequent builds integrated JS8 Normal and then all five receive speeds. The 0.6.3 APK was installed on an S24 and its on-device all-speed *fixture* passed for Normal, Fast, Turbo, Slow and Ultra; `HELLO WORLD` passed for Normal. Host `:app:testDebugUnitTest :app:assembleDebug`, JS8 host fixture tests, and ten Python UI source-contract tests passed. These checks do **not** establish live on-air decode, slot timing under live SDR, automatic primary-dial retune, History/Log interaction, Home/notification retention or Stop cleanup in 0.6.3. The older failed FT8→JS8 controlled assertion remains open. On the next attempted acceptance run the wireless adb target was absent (`adb devices` empty; the former `192.168.50.67:45267` endpoint refused connection), so no new S24 UI evidence was gathered. Reconnect/pair the phone and obtain a quiet window before claiming current-build acceptance. The original device QA script under scratch expects `JS8 decoder unavailable` and is obsolete; update it before running it against 0.6.3.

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
