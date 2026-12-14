#!/usr/bin/env python3
"""QSO2Go brand asset generator. Original artwork. Text is converted to outlines from
Barlow Semi Condensed (SIL Open Font License 1.1), so no font is embedded or needed to view assets.
Usage: python make_brand.py <repo-root>
Needs: cairosvg, fonttools, numpy, pillow."""
import os, sys, io, math, random
import numpy as np, cairosvg
from PIL import Image, ImageDraw, ImageFont
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
BRAND = os.path.join(ROOT, "docs/brand"); CON = os.path.join(BRAND, "concepts")
RES = os.path.join(ROOT, "app/src/main/res")
FONTDIR = "/usr/share/fonts/truetype/sand-box/google/Barlow Semi Condensed/"
for d in (BRAND, CON): os.makedirs(d, exist_ok=True)

BG="#0E1114"; SURF="#232A31"; SLATE="#46525E"; MUTE="#9AA6AE"; IVORY="#E8EEF2"
AMBER="#E0A100"; HOT="#FFC933"; DEEP="#B27C00"

def lerp(c1, c2, t):
    a=[int(c1[i:i+2],16) for i in (1,3,5)]; b=[int(c2[i:i+2],16) for i in (1,3,5)]
    return "#%02X%02X%02X" % tuple(round(a[i]+(b[i]-a[i])*t) for i in range(3))

def png(svg, path, w=None, h=None):
    cairosvg.svg2png(bytestring=svg.encode(), write_to=path, output_width=w, output_height=h)

def pngimg(svg, w, h=None):
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=w, output_height=h))).convert("RGBA")

# ---------- text to outlines ----------
class Face:
    def __init__(s, name):
        s.f = TTFont(FONTDIR + name); s.gs = s.f.getGlyphSet(); s.cmap = s.f.getBestCmap()
        s.upm = s.f["head"].unitsPerEm; s.cap = s.f["OS/2"].sCapHeight
    def path(s, text, size, x, y, track=0.0):
        k = size / s.upm; d = []; cx = x
        for ch in text:
            g = s.cmap[ord(ch)]; pen = SVGPathPen(s.gs)
            s.gs[g].draw(TransformPen(pen, (k, 0, 0, -k, cx, y)))
            d.append(pen.getCommands()); cx += s.gs[g].width * k + track * size
        return " ".join(d), cx - x
    def width(s, text, size, track=0.0):
        return sum(s.gs[s.cmap[ord(c)]].width for c in text) * size / s.upm + track * size * len(text)
BOLD = Face("BarlowSemiCondensed-Bold.ttf"); XBOLD = Face("BarlowSemiCondensed-ExtraBold.ttf")
MED = Face("BarlowSemiCondensed-Medium.ttf"); REG = Face("BarlowSemiCondensed-Regular.ttf")

# ---------- scan-line slicing ("waterfall rows") ----------
def slice_rows(shape_svg, box, pitch, h, y_off=0.0):
    x0, y0, w, hh = box; S = 12
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x0} {y0} {w} {hh}" width="{w*S}" height="{hh*S}">{shape_svg}</svg>'
    im = np.array(Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode()))).convert("RGBA"))[:, :, 3]
    rows = []; yc = y0 + h/2 + y_off
    while yc + h/2 <= y0 + hh + 1e-6:
        py = min(int((yc - y0) * S), im.shape[0]-1); line = im[py] > 127; runs = []; i = 0
        while i < len(line):
            if line[i]:
                j = i
                while j < len(line) and line[j]: j += 1
                runs.append((x0 + i / S, x0 + j / S)); i = j
            else: i += 1
        runs = [(a, b) for a, b in runs if b - a > h * 1.6]
        if runs: rows.append((yc, runs))
        yc += pitch
    return rows

def pill(x0, x1, yc, h):
    r = min(h/2, (x1-x0)/2); y0 = yc - h/2; y1 = yc + h/2
    return f"M{x0+r:.2f},{y0:.2f}H{x1-r:.2f}A{r:.2f},{r:.2f} 0 0 1 {x1-r:.2f},{y1:.2f}H{x0+r:.2f}A{r:.2f},{r:.2f} 0 0 1 {x0+r:.2f},{y0:.2f}Z"

def row_paths(rows, h, c_top=HOT, c_bot=DEEP):
    out = []; ys = [r[0] for r in rows]; lo, hi = min(ys), max(ys)
    for i, (yc, runs) in enumerate(rows):
        t = (yc - lo) / (hi - lo) if hi > lo else 0
        out.append((lerp(c_top, c_bot, t), "".join(pill(a, b, yc, h) for a, b in runs)))
    return out

# ---------- the geometric "2" used in the icon ----------
TWO_D = "M38.5,43C38.5,35 45,32.2 54,32.2C63,32.2 69.5,36 69.5,43.5C69.5,51 63,56 56,63L38.5,76.55H71"
def two_shape(sw=10.4, color="#fff"):
    return f'<path d="{TWO_D}" fill="none" stroke="{color}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round"/>'

# ---------- Concept A: Scan-Two (waterfall-sliced 2 + locator ticks) ----------
RH = 3.9; RP = 5.2
A_ROWS = slice_rows(two_shape(), (20, 20, 68, 68), RP, RH, y_off=-0.2)
A_PATHS = row_paths(A_ROWS, RH)
TICKS = ""
def A_mark(mono=False):
    s = ""
    for i, (c, d) in enumerate(A_PATHS):
        s += f'<path d="{d}" fill="{"#fff" if mono else c}"/>'
    return s
def A_bg():
    g = "".join(f'<path d="M{p},0V108M0,{p}H108"/>' for p in (18, 36, 54, 72, 90))
    return f'<rect width="108" height="108" fill="{BG}"/><g stroke="#171D22" stroke-width="1" fill="none">{g}</g>'

# ---------- Concept B: Grid Hop (a contact drawn between two Maidenhead cells) ----------
def B_mark(mono=False):
    L = 30; c = 12; g = ""
    for i in range(5): g += f'M{L+c*i},{L}V{L+4*c}M{L},{L+c*i}H{L+4*c}'
    s = f'<path d="{g}" stroke="{"#fff" if mono else SLATE}" stroke-width="1.8" fill="none" stroke-linecap="round"/>'
    s += f'<rect x="{L+1}" y="{L+3*c+1}" width="{c-2}" height="{c-2}" rx="2" fill="{AMBER}"/>'
    s += f'<rect x="{L+3*c+2.2}" y="{L+2.2}" width="{c-4.4}" height="{c-4.4}" rx="2" fill="none" stroke="{HOT}" stroke-width="3"/>'
    s += f'<path d="M{L+c/2},{L+3.5*c}L{L+3.5*c},{L+c/2}" stroke="{HOT}" stroke-width="2.6" stroke-dasharray="1 5.2" stroke-linecap="round" fill="none"/>'
    return s
def B_bg(): return f'<rect width="108" height="108" fill="{BG}"/>'

# ---------- Concept C: Slot Pair (two interleaved FSK tone ladders) ----------
def C_mark(mono=False):
    def stairs(x0, y0, dx, dy, n):
        d = f"M{x0},{y0}"
        for i in range(n): d += f"H{x0+dx*(i+1)}V{y0+dy*(i+1)}"
        return d
    a = stairs(30, 78, 8, -8, 6).replace("H78V30", "H78V30")
    b = stairs(30, 34, 8, 8, 6)
    s = f'<path d="{b}" fill="none" stroke="{"#fff" if mono else IVORY}" stroke-width="4.6" stroke-linejoin="round" stroke-linecap="round" opacity="0.92"/>'
    s += f'<path d="{a}" fill="none" stroke="{AMBER}" stroke-width="4.6" stroke-linejoin="round" stroke-linecap="round"/>'
    return s
def C_bg(): return f'<rect width="108" height="108" fill="{BG}"/>'

# ---------- wordmarks ----------
def two_glyph_rows(face, size, x, y, h, pitch):
    g = face.cmap[ord("2")]; pen = SVGPathPen(face.gs); k = size / face.upm
    face.gs[g].draw(TransformPen(pen, (k, 0, 0, -k, x, y)))
    shape = f'<path d="{pen.getCommands()}" fill="#fff"/>'
    top = y - face.cap * k
    wd = face.gs[g].width * k
    rows = slice_rows(shape, (x - 2, top - 2, wd + 4, face.cap * k + 4), pitch, h, y_off=0)
    return rows, wd

def wordmark(concept, size=100, pad=10):
    """returns (svg_inner, width, height); baseline at y = pad + cap"""
    cap = BOLD.cap * size / BOLD.upm; base = pad + cap + 2; tr = 0.0
    x = pad; inner = ""
    d, w = XBOLD.path("QSO", size, x, base, tr); inner += f'<path d="{d}" fill="{IVORY}"/>'; x += w + size*0.02
    if concept == "A":
        rh = size*0.056; rp = size*0.074
        rows, wd = two_glyph_rows(XBOLD, size, x, base, rh, rp)
        for c, dd in row_paths(rows, rh): inner += f'<path d="{dd}" fill="{c}"/>'
        x += wd + size*0.02
    elif concept == "B":
        wd = XBOLD.width("2", size); cs = cap*1.0
        inner += f'<rect x="{x+size*0.02}" y="{base-cs}" width="{wd+size*0.1}" height="{cs}" rx="{size*0.05}" fill="{AMBER}"/>'
        d, w2 = XBOLD.path("2", size, x+size*0.07, base); inner += f'<path d="{d}" fill="{BG}"/>'; x += wd + size*0.16
    else:
        d, w2 = XBOLD.path("2", size, x, base); inner += f'<path d="{d}" fill="{AMBER}"/>'; x += w2 + size*0.02
    d, w = MED.path("Go", size, x, base, tr); inner += f'<path d="{d}" fill="{IVORY}" opacity="0.88"/>'; x += w
    return inner, x + pad, base + size*0.22 + pad

MARKS = {"A": (A_mark, A_bg, "Scan-Two"), "B": (B_mark, B_bg, "Grid Hop"), "C": (C_mark, C_bg, "Slot Pair")}

def icon_svg(c, size, rounded=True, mono=False):
    mk, bg, _ = MARKS[c]
    rx = 22 if rounded else 0
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{size}" height="{size}">'
            f'<defs><clipPath id="m"><rect width="108" height="108" rx="{rx*108/72 if rounded else 0}"/></clipPath></defs>'
            f'<g clip-path="url(#m)">{bg()}{mk()}</g></svg>')

def phone_svg(c, branding=True):
    mk, bg, _ = MARKS[c]
    s = 300/108  # splash icon: 288dp class, scaled for mockup
    inner, ww, wh = wordmark(c, 60, 4)
    bw = 150; bs = bw / ww
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="400" height="820" viewBox="0 0 400 820">'
            f'<rect x="4" y="4" width="392" height="812" rx="52" fill="#05070a" stroke="{SLATE}" stroke-width="3"/>'
            f'<rect x="16" y="16" width="368" height="788" rx="40" fill="{BG}"/>'
            f'<g transform="translate({200-54*s*0.9:.1f},{400-54*s*0.9-20:.1f}) scale({s*0.9:.3f})">{mk()}</g>'
            + (f'<g transform="translate({200-bw/2:.1f},{730}) scale({bs:.3f})">{inner}</g>' if branding else "") +
            f'<rect x="170" y="26" width="60" height="16" rx="8" fill="#05070a"/></svg>')

def wordmark_svg(c, size=100):
    inner, w, h = wordmark(c, size, 14)
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w:.0f}" height="{h:.0f}" viewBox="0 0 {w:.1f} {h:.1f}"><rect width="100%" height="100%" fill="{BG}"/>{inner}</svg>', w, h

def build_concepts():
    sheet_items = {}
    for c, (mk, bg, name) in MARKS.items():
        base = f"{CON}/{c.lower()}-{name.lower().replace(' ','-')}"
        open(base + "-icon.svg", "w").write(icon_svg(c, 512))
        png(icon_svg(c, 512), base + "-icon-512.png"); png(icon_svg(c, 48), base + "-icon-48.png")
        # 48 px as actual rendered launcher-like circle
        png(phone_svg(c), base + "-splash.png", 400, 820); open(base + "-splash.svg", "w").write(phone_svg(c))
        ws, w, h = wordmark_svg(c); open(base + "-wordmark.svg", "w").write(ws); png(ws, base + "-wordmark.png", 1000)
        sheet_items[c] = base
    # contact sheet
    W, H = 1800, 1290; im = Image.new("RGB", (W, H), "#0A0D10"); dr = ImageDraw.Draw(im)
    ft = ImageFont.truetype(FONTDIR + "BarlowSemiCondensed-Bold.ttf", 34); fs = ImageFont.truetype(FONTDIR + "BarlowSemiCondensed-Regular.ttf", 22)
    cap = {"A": "A  Scan-Two: waterfall-sliced 2", "B": "B  Grid Hop: contact across grid cells", "C": "C  Slot Pair: two FSK tone ladders"}
    for i, c in enumerate("ABC"):
        x = 30 + i * 590; b = sheet_items[c]
        dr.text((x, 20), cap[c], font=ft, fill=IVORY)
        ic = Image.open(b + "-icon-512.png").convert("RGBA").resize((300, 300), Image.LANCZOS); im.paste(ic, (x, 80), ic)
        s48 = Image.open(b + "-icon-48.png").convert("RGBA"); im.paste(s48, (x + 330, 90), s48)
        dr.text((x + 330, 145), "48 px", font=fs, fill=MUTE)
        s96 = Image.open(b + "-icon-48.png").convert("RGBA").resize((96, 96), Image.NEAREST); 
        dr.text((x + 330, 190), "48 px, 2x zoom", font=fs, fill=MUTE); im.paste(s96, (x + 330, 220), s96)
        wm = Image.open(b + "-wordmark.png").convert("RGBA"); r = 560 / wm.width; wm = wm.resize((560, int(wm.height * r)), Image.LANCZOS); im.paste(wm, (x, 410))
        ph = Image.open(b + "-splash.png").convert("RGBA"); ph = ph.resize((300, int(ph.height * 300/400)), Image.LANCZOS); im.paste(ph, (x + 130, 640), ph)
    im = im.crop((0, 0, W, 1290)); im.save(CON + "/concept-sheet.png")

# ---------- production ----------
def vd_path(d, fill, name=None, alpha=None):
    n = f'\n        android:name="{name}"' if name else ""
    return f'    <path{n}\n        android:fillColor="{fill}"\n        android:pathData="{d}" />\n'

def vd(name_paths, w=108, mono=False):
    body = ""
    for i, (c, d) in enumerate(A_PATHS): body += vd_path(d, "#FFFFFFFF" if mono else c.replace("#", "#FF"), f"row{i}")
    return body

def write_android():
    hdr = lambda dp: f'<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="{dp}dp"\n    android:height="{dp}dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
    tick = lambda col: ""
    open(RES + "/drawable/ic_launcher_foreground.xml", "w").write(hdr(108) + vd(None) + tick("#FF46525E") + "</vector>\n")
    open(RES + "/drawable/ic_launcher_monochrome.xml", "w").write(hdr(108) + vd(None, mono=True) + tick("#FFFFFFFF") + "</vector>\n")
    g = "".join(f"M{p},0V108M0,{p}H108" for p in (18, 36, 54, 72, 90))
    open(RES + "/drawable/ic_launcher_background.xml", "w").write(hdr(108) +
        '    <path\n        android:fillColor="#0E1114"\n        android:pathData="M0,0H108V108H0Z" />\n' +
        f'    <path\n        android:pathData="{g}"\n        android:strokeColor="#171D22"\n        android:strokeWidth="1" />\n' +
"</vector>\n")
    # static splash icon (pre-12) : 240dp class drawable, same artwork
    open(RES + "/drawable/ic_splash_logo.xml", "w").write(hdr(240) + vd(None) + tick("#FF46525E") + "</vector>\n")
    # animated splash icon (API 31+): rows scan in top to bottom, < 0.7 s total
    avd_vec = hdr(240)
    for i, (c, d) in enumerate(A_PATHS):
        avd_vec += f'    <path\n        android:name="row{i}"\n        android:fillColor="{c.replace("#","#FF")}"\n        android:fillAlpha="0"\n        android:pathData="{d}" />\n'
    avd_vec += "</vector>\n"
    os.makedirs(RES + "/drawable-v31", exist_ok=True)
    open(RES + "/drawable/ic_splash_logo_vector.xml", "w").write(avd_vec)
    n = len(A_PATHS); step = 40; dur = 160
    tg = ""; anims = ""
    for i in range(n):
        tg += f'    <target\n        android:name="row{i}"\n        android:animation="@animator/splash_row_{i}" />\n'
        os.makedirs(RES + "/animator", exist_ok=True)
        open(RES + f"/animator/splash_row_{i}.xml", "w").write(
            f'<?xml version="1.0" encoding="utf-8"?>\n<objectAnimator xmlns:android="http://schemas.android.com/apk/res/android"\n    android:duration="{dur}"\n    android:interpolator="@android:interpolator/decelerate_quad"\n    android:propertyName="fillAlpha"\n    android:startOffset="{(n-1-i)*0 + i*step}"\n    android:valueFrom="0"\n    android:valueTo="1"\n    android:valueType="floatType" />\n')
    open(RES + "/drawable-v31/ic_splash_logo.xml", "w").write(
        '<?xml version="1.0" encoding="utf-8"?>\n<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:drawable="@drawable/ic_splash_logo_vector">\n' + tg + "</animated-vector>\n")
    # branding image (API 31+ splash footer): wordmark as vector, 200 x 48 dp class
    inner_d = ""; inner, ww, wh = wordmark("A", 100, 0)
    # wordmark rebuilt as flat vector path groups
    parts = []
    cap = BOLD.cap * 100 / BOLD.upm; base = cap + 2; x = 0
    d, w = XBOLD.path("QSO", 100, x, base); parts.append((IVORY, d)); x += w + 2
    rh, rp = 5.6, 7.4
    rows, wd = two_glyph_rows(XBOLD, 100, x, base, rh, rp)
    for c, dd in row_paths(rows, rh): parts.append((c, dd))
    x += wd + 2
    d, w = MED.path("Go", 100, x, base); parts.append(("#CCE8EEF2", d)); x += w
    H = base + 22
    open(RES + "/drawable/ic_splash_branding.xml", "w").write(
        f'<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="{x/100*48:.0f}dp"\n    android:height="{H/100*48:.0f}dp"\n    android:viewportWidth="{x:.1f}"\n    android:viewportHeight="{H:.1f}">\n' +
        "".join(f'    <path\n        android:fillColor="{c.replace("#","#FF") if len(c)==7 else c}"\n        android:pathData="{dd}" />\n' for c, dd in parts) + "</vector>\n")
    return x, H

def write_masters():
    full = icon_svg("A", 1024); open(BRAND + "/icon.svg", "w").write(icon_svg("A", 512))
    open(BRAND + "/icon-foreground.svg", "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="432" height="432">{A_mark()}</svg>')
    open(BRAND + "/icon-monochrome.svg", "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="432" height="432"><rect width="108" height="108" fill="#000"/>{A_mark(True)}</svg>')
    ws, w, h = wordmark_svg("A", 120); open(BRAND + "/wordmark.svg", "w").write(ws)
    png(icon_svg("A", 512), BRAND + "/icon-512.png")
    # docs/screenshots/icon.png : launcher-style render at 432 on circle mask (as on-device)
    circ = (f'<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 108 108"><defs><clipPath id="c"><circle cx="54" cy="54" r="54"/></clipPath></defs>'
            f'<rect width="108" height="108" fill="#0A0D10"/><g clip-path="url(#c)">{A_bg()}{A_mark()}</g></svg>')
    open(BRAND + "/icon-circle-preview.svg", "w").write(circ)
    png(icon_svg("A", 432), ROOT + "/docs/screenshots/icon.png")
    # splash render (accurate: 1080x2340 class phone, icon 288dp-class, branding image)
    W, H = 540, 1170; sc = W / 360
    inner, ww, wh = wordmark("A", 100, 0)
    bw = 48 * 1.0; 
    ph = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><rect width="{W}" height="{H}" fill="{BG}"/>'
          f'<g transform="translate({W/2-144*sc:.1f},{H/2-144*sc:.1f}) scale({288/108*sc:.4f})">{A_mark()}</g>'
          f'<g transform="translate({W/2-ww*0.48/2*sc:.1f},{H-130*sc*0.5-30:.1f}) scale({0.48*sc:.4f})">{inner}</g></svg>')
    open(BRAND + "/splash-preview.svg", "w").write(ph); png(ph, ROOT + "/docs/screenshots/splash.png")
    banners()

def waterfall_bg(W, H, x0, seed=7, alpha=1.0):
    rnd = random.Random(seed); s = ""
    rows = int(H / 6)
    traces = [(rnd.uniform(x0, W-40), rnd.uniform(0, H)) for _ in range(26)]
    for (tx, ty) in traces:
        w = rnd.choice([3, 3, 3, 6, 9]); length = rnd.randint(4, 40)
        for k in range(length):
            y = ty + k * 6
            if y > H: break
            a = max(0.04, 0.55 - k * 0.012) * alpha * (0.4 + 0.6 * (tx - x0) / (W - x0))
            s += f'<rect x="{tx:.0f}" y="{y:.0f}" width="{w*3}" height="3.4" rx="1.7" fill="{AMBER}" opacity="{a:.2f}"/>'
    return s

# Branding art never lists specific modes (more modes keep coming); mode lists live in the README and in-app help.
TAGLINE = "All-modes ham radio, on the go"

def banners():
    # README hero 1280x320
    W, H = 1280, 320
    mk = A_mark(); inner, ww, wh = wordmark("A", 150, 0)
    ws = 0.0
    sub = REG.path("All-modes ham radio toolbox for Android", 34, 0, 0)[0]
    subw = REG.width("All-modes ham radio toolbox for Android", 34)
    modes = MED.path(TAGLINE, 26, 0, 0, 0.06)[0]
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><rect width="{W}" height="{H}" fill="{BG}"/>'
           f'<defs><linearGradient id="f" x1="0" x2="1"><stop offset="0" stop-color="{BG}" stop-opacity="1"/><stop offset="0.5" stop-color="{BG}" stop-opacity="0.75"/><stop offset="1" stop-color="{BG}" stop-opacity="0"/></linearGradient></defs>'
           f'{waterfall_bg(W, H, 700)}<rect x="0" y="0" width="900" height="{H}" fill="url(#f)"/>'
           f'<g transform="translate(56,52) scale(2.0)"><rect width="108" height="108" rx="30" fill="{BG}" stroke="#1C232A" stroke-width="1"/><g transform="translate(0,0)">{A_bg().replace(f"<rect width=\"108\" height=\"108\" fill=\"{BG}\"/>", "")}{mk}</g></g>'
           f'<g transform="translate(300,38) scale(1.1)">{inner}</g>'
           f'<path transform="translate(306,232)" d="{sub}" fill="{MUTE}"/>'
           f'<path transform="translate(306,282)" d="{modes}" fill="{AMBER}"/></svg>')
    open(BRAND + "/banner.svg", "w").write(svg); png(svg, ROOT + "/docs/banner.png", W, H)
    # social preview 1280x640
    W, H = 1280, 640
    inner, ww, wh = wordmark("A", 230, 0)
    sc = 640 / ww
    sub = REG.path("All-modes ham radio toolbox for Android", 44, 0, 0)[0]; subw = REG.width("All-modes ham radio toolbox for Android", 44)
    modes = MED.path(TAGLINE + "   ·   free & open source", 30, 0, 0, 0.05)[0]; modesw = MED.width(TAGLINE + "   ·   free & open source", 30, 0.05)
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}"><rect width="{W}" height="{H}" fill="{BG}"/>'
           f'{waterfall_bg(W, H, 0, seed=11, alpha=0.55)}'
           f'<rect x="0" y="0" width="{W}" height="{H}" fill="{BG}" opacity="0.55"/>'
           f'<g transform="translate({W/2-92},34) scale(1.7)"><rect width="108" height="108" rx="30" fill="{BG}" stroke="#1C232A" stroke-width="1"/>{A_bg().replace(f"<rect width=\"108\" height=\"108\" fill=\"{BG}\"/>", "")}{mk_safe()}</g>'
           f'<g transform="translate({W/2-ww*sc/2:.1f},252) scale({sc:.3f})">{inner}</g>'
           f'<path transform="translate({W/2-subw/2:.1f},{468})" d="{sub}" fill="{MUTE}"/>'
           f'<path transform="translate({W/2-modesw/2:.1f},{536})" d="{modes}" fill="{AMBER}"/></svg>')
    open(BRAND + "/social-preview.svg", "w").write(svg); png(svg, BRAND + "/social-preview.png", W, H)

def mk_safe(): return A_mark()

if __name__ == "__main__":
    build_concepts()
    write_android()
    write_masters()
    print("rows", len(A_PATHS))
