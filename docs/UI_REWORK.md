# QRG listen-surface rework

## Direction: compact radio console

QRG has passed its initial proof phase: mic, SDR, GPS, live bridge decodes, the waterfall, foreground receive, and local history have all been exercised on the S24. The normal surface must now privilege operating over test controls.

The target is a compact, utilitarian radio console—not a tabbed social app and not a WSJT-X clone.

## Information hierarchy

The main screen is an operational console. Dense lists are opened in windows and must be independently scrollable and searchable: Heard history, receiver selection, and the ADIF log.

1. **Receive bar** — callsign, listener state, input/source, UTC, and the active dial. It remains visible before the waterfall.
2. **Frequency control** — separate `Band`, `Mode`, and `Dial` choices. A mode does not imply a single dial: after selecting a band and decoder mode, the picker must show all valid dial frequencies when more than one exists. The dial field remains independently editable. The banner explains the calling-frequency match without repeating status paragraphs.
3. **Waterfall** — the primary visual object. Retain the 0–3000 Hz shared strip and its WSJT-X-compatible 2.9 Hz bins.
4. **Action rail** — receive/stop and compact source selection. Receiver choices open a searchable, scrollable window. Only receivers with a currently open public API slot are shown. US receivers group as Northwest USA / Northeast USA / Southwest USA / Southeast USA / Central USA; receivers elsewhere group by country. Speaker and fixture are diagnostic actions; they must leave the ordinary operating path.
5. **Heard table** — UTC, callsign, grid, report, and original message. Tap chooses a decode; selection is visually distinct.
6. **Manual log rail** — selected decode, an explicit reminder that a decode is not proof of a QSO, and `Log QSO`. It never auto-logs.

## Interaction rules

- Selecting an open receiver starts it immediately and is the source-selection action.
- A dial/band/mode change retunes the active SDR.
- The receiver browser is a compact, temporary panel. It closes after a choice.
- The Heard table is local history, not an ADIF log.
- ADIF is opt-in: an operator taps a real decode, confirms the contact is completed, then taps `Log QSO`.
- The debug fixture remains available only until the shipped decoder replaces the bridge, but it should be demoted behind a small tools affordance in the next visual pass.

## Follow-up implementation slices

1. Apply the compact header and action rail; move test-only Speaker/Fixture controls out of the normal flow.
2. Put receiver choices in a bottom sheet / dialog with a fixed header and scrollable compact rows.
3. Add a real local ADIF log view and Android document export. Never export automatically.
4. Add the map and full-band reference as separately opened views, not a bottom tab bar.
