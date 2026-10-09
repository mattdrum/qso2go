# QRG tabbed operating surface

## Current direction

Main is the starting tab: input/source, compact selected SDR and a temporary searchable receiver popup, separate Band / Mode / Dial pickers, manual dial, grid and Start / Stop. Band or mode changes select the main listed dial (`tuneFor`, first matching table row) and retune the existing SDR socket; no new frequencies are invented. Alternate dial selection and manual entry remain until the next band/mode change. If the pair has no listed dial, clear the dial and stop stale receive rather than choosing an unrelated mode. Receiver choices close immediately. Mic remains available; USB is explicitly unavailable, not an alias for the mic. Diagnostics are collapsed.

The fixed header and bottom navigation stay outside each tab's scrolling content. Receive is not stopped on tab change. Stop is available in the header while receiving. Each workspace owns its search and scroll state across tab switches.

- **Receive:** real-input waterfall and immediately adjacent frequency reference on the same 0–3000 Hz axis. FT8 and JS8 have searchable active-context decode lists. FT8 uses the temporary `ft8_lib` bridge. JS8 tries Normal, Fast, Turbo, Slow and Ultra concurrently with independent capture periods; it uses a separate JS8 unpacker, not relabeled FT8. There is no receive speed selection; transmit is not implemented. Other modes show an explicit decoder-unavailable surface. Only the public SDR path currently feeds either decoder. Mic is waterfall-only. Neither bridge is the upstream reference decoder, and clock offset has not been measured.
- **History:** local persisted decodes scoped to the current band and mode, across all dials for that pair. Title and counts identify that scope; search applies only within it. Other bands/modes and legacy unknown band/mode entries are excluded without destroying them or inventing context. Readable multiline rows instead of clipped tiny columns; no five-row limit. No unsolicited All toggle.
- **Log:** independently searchable/scrollable raw saved ADIF records. This is not a heard list. Legacy records may have unverified defaults. Import/export/editing are not implemented.

## Honesty and logging

A message report belongs to the on-air message, not our receiver SNR, and is not automatically copied to RST_RCVD. No invented receiver SNR, DT, offset or confidence percentage.

Logging requires a selected decode with saved band/mode/dial, an explicit completed-QSO confirmation and a manually supplied valid UTC date. History does not currently store the decode date, so today's date must not be silently substituted. No fallback to current tuning for old rows. No auto-log, no manufactured sent report. Confirmation displays the saved time/context for operator review. Cancel must leave the log unchanged. Full ADIF parsing, operator report editing and timestamp/history migration remain follow-ups.

## Receive integrity

Unsupported modes bypass FT8 slot collection/decoding. Tuning changes invalidate an in-flight slot; saved context comes from slot capture, not completion. Late results after Stop, receiver switch or retune are discarded. Tab clicks change only the workspace, not the audio path. Existing persisted history is loaded without destructive migration.

## Verification

Run `python -m unittest discover -s tests -p test_tabbed_ui.py` for host UI wiring contracts and Gradle `:app:testDebugUnitTest :app:assembleDebug`. Source contracts are not Compose interaction tests; real S24 UIAutomator checks are required. Device observations and independent review are recorded in `docs/UI_QA.md`.

Portrait remains the existing Android activity orientation. Full landscape/tablet adaptation, USB audio, additional decoders, map, band-plan chart, measured clock and a service-owned capture lifecycle are not added by this redesign.
