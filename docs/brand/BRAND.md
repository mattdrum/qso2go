# QSO2Go brand

Original artwork, GPL-3.0-or-later like the rest of the repo. No third-party logos or icons are used.
Everything here is regenerated from one script: `python docs/brand/tools/make_brand.py <repo root>`
(needs cairosvg, fonttools, numpy, pillow).

## 1. Audience

Hams who operate **away from the shack**: POTA and SOTA activators and hunters, Field Day, vehicle-mobile
operators, people listening from a campsite or a picnic table with a phone and a rig or a SDR. They are
outdoors, in sun or at night, often with gloves, a headlamp and a weak signal, and they judge a tool by whether
it works at a glance. They already know WSJT-X, JS8Call and fldigi, so the app should look like it belongs to the
same world (waterfalls, grids, tones) without copying desktop chrome.

## 2. Brand attributes

| Attribute | What it means in the artwork |
|---|---|
| **Field-ready** | Heavy, condensed, high-contrast letterforms; reads in direct sun and at 48 px. |
| **Technical, not toy** | Instrument vocabulary: a waterfall's scan rows, a Maidenhead grid. No cartoon radios. |
| **Calm and listening-first** | Warm amber on near-black, like a rig dial at night. No alarm colors. |
| **Open and friendly** | Round-ended rows, soft corners, plain-English tagline. |

Voice: short and practical. "All-modes ham radio toolbox for Android."

## 3. Concept directions

Mockups: `docs/brand/concepts/` (sheet: `concept-sheet.png`; each concept also has icon at 512 px and 48 px,
a splash on a phone frame, and a wordmark, as SVG and PNG).

![concept sheet](concepts/concept-sheet.png)

**A. Scan-Two (waterfall-sliced "2").** The numeral 2 from "2Go" is built from horizontal scan rows, like a
waterfall display: newest rows at the top in hot amber, older rows cooling to deep amber. Behind it sits a faint
Maidenhead grid. The "2" is also the one glyph in the wordmark that gets this treatment.

**B. Grid Hop (a contact between two grid cells).** A 4x4 Maidenhead-style grid with a solid amber cell, a
hollow cell, and a dotted path between them: a QSO drawn as a hop from one locator square to another.

**C. Slot Pair (two FSK tone ladders).** Two stepped traces, one amber and one ivory, climbing and falling
through each other like the alternating even/odd transmit slots of FT8: the two halves of a QSO.

### Critique against the brief

| | A. Scan-Two | B. Grid Hop | C. Slot Pair |
|---|---|---|---|
| Distinct from generic app icons | **Strong.** A numeral built from scan rows is unusual and ownable. | Medium. A grid with a diagonal line reads like a maps or tic-tac-toe icon. | Medium. Reads as an abstract X or a staircase. |
| Legible at 48 px | **Good.** One big shape, 10 rows; the gaps survive at 48 px. | Weak. The grid lines turn to mush and the cells shrink to specks. | Weak. Thin crossing strokes lose the idea. |
| Ham relevance | Good: waterfall rows are what every digital-mode operator stares at; "2" ties to the name. | **Strong** for those who know Maidenhead; invisible to others. | Strong for FT8 users only; needs explanation. |
| Fit with the app UI | **Strong.** Same amber and the same row-based waterfall the app draws. | Good: matches the Map tab. | Medium: needs a second accent color the UI doesn't use. |
| Wordmark synergy | **Strong.** The "2" can be the same sliced glyph. | OK: boxed 2, which looks like a keycap. | Weak: plain amber 2. |

**Pick: A.** It is the only concept that stays clear at launcher size, it ties the logo directly to the
product name ("2Go"), and it uses the app's own visual language (the waterfall). The Maidenhead idea from B
survives as the quiet grid in the icon background, and the FT8 idea from C informs the stepped, top-to-bottom
"scan in" of the splash animation. The cell/tick locator marks I first tried around the "2" collided with it or fell
outside the adaptive-icon safe zone, so they were dropped.

Honest weak spots: the sliced "2" can read as a stack of dashes at very small sizes (below about 32 px) and the
cooler lower rows have less contrast than the top. The darkest row is still 5.2:1 on the splash background.

## 4. Wordmark

"QSO" in Barlow Semi Condensed ExtraBold, ivory; the **2** is the same glyph cut into scan rows in the amber
gradient; "Go" in Barlow Semi Condensed Medium, ivory at 88%. Heavy condensed capitals feel like gear labelling
and survive a sunlit screen; the lighter "Go" says "mobile, lightweight". Set with no extra letter-spacing.
Minimum width on screen: 96 px; keep clear space equal to the height of the "O" counter around it.

## 5. Palette

| Role | Name | Hex | Notes |
|---|---|---|---|
| Background | Rig black | `#0E1114` | Splash, icon, banner, app background. |
| Grid / hairlines | Grid ink | `#171D22` | Faint Maidenhead lines in the icon background. |
| Panels | Slate | `#232A31` / `#46525E` | Cards; outlines. |
| Text | Ivory | `#E8EEF2` | "QSO" and "Go"; 16.2:1 on rig black. |
| Secondary text | Mist | `#9AA6AE` | Taglines; 7.6:1. |
| Brand | Amber | `#E0A100` | App accent; 8.4:1. |
| Top of the scan | Hot amber | `#FFC933` | Newest row; 12.3:1. |
| Bottom of the scan | Deep amber | `#B27C00` | Oldest row; 5.2:1 (the splash and icon use it only on big shapes). |

Contrast (WCAG ratio) against the dark theme (`#0E1114`), the night theme red-black (`#1C0808`) and the amber-brown
night tint (`#422207`):

| Foreground | dark | night red-black | amber-brown tint |
|---|---|---|---|
| Ivory `#E8EEF2` | 16.2 | 16.5 | 12.3 |
| Mist `#9AA6AE` | 7.6 | 7.8 | 5.8 |
| Hot amber `#FFC933` | 12.3 | 12.6 | 9.3 |
| Amber `#E0A100` | 8.4 | 8.5 | 6.3 |
| Deep amber `#B27C00` | 5.2 | 5.3 | 3.9 (large shapes only) |

The launch splash always uses the dark theme: the system draws it before the app can read its in-app theme
setting, and a dark splash is easiest on night-vision. In the night theme the app itself keeps its red/amber tints.

## 6. Typography and license

**Barlow Semi Condensed** (Jeremy Tribby), released under the **SIL Open Font License 1.1**
(<https://openfontlicense.org>). No font file is embedded in the app or in any asset: the wordmark and taglines are
converted to vector outlines by `make_brand.py`, which is allowed under the OFL. The app UI itself keeps the
system font.

## 7. Icon constraints and how the design meets them

- **Adaptive icon (API 26+, our minSdk):** 108 x 108 dp canvas. All the artwork is inside the central 66 dp
  recommended safe zone (the "2" spans about x 33 to 75 and y 26 to 82 on the 108 grid, within the 72 dp
  circle that the strictest masks leave visible). The background layer is solid rig black plus the faint grid, so
  masks never expose an empty edge. No PNG fallbacks are needed since minSdk is 26.
- **Themed icon (Android 13+):** a separate `ic_launcher_monochrome` layer with the sliced "2" only, one tint, no
  gradient.
- **48 px legibility:** one large shape with 10 rows at roughly 1.8 px pitch; checked at 48 px in the concept sheet.
- **Splash icon (Android 12+):** no icon background, so the 288 dp icon area is masked to a 192 dp circle; the mark
  sits within the central 72 of 108 units, inside that circle. Background `#0E1114`. A small "QSO2Go" branding
  image is shown at the bottom on Android 12+. On Android 8 to 11, core-splashscreen shows the static icon.
- **Animation:** the 10 scan rows fade in top to bottom over about 0.6 s (Android 12+ only). It adds no startup delay;
  the splash closes as soon as the app is ready.

## 8. Files

| File | Purpose |
|---|---|
| `icon.svg`, `icon-512.png` | Master icon (rounded square preview). |
| `icon-foreground.svg`, `icon-monochrome.svg` | Adaptive foreground and the themed-icon layer. |
| `wordmark.svg` | Wordmark on rig black. |
| `banner.svg` | Source of `docs/banner.png` (1280x320). |
| `social-preview.svg/png` | 1280x640 for GitHub's social preview (set by hand in Settings; the API can't do it). |
| `splash-preview.svg` | Source of `docs/screenshots/splash.png`. |
| `concepts/` | The three explored concepts. |
| `tools/make_brand.py` | Regenerates every asset above and the Android drawables. |

## 9. Rule

Branding art never lists specific modes; mode lists live in the README and in-app help.
