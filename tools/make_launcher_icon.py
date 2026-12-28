"""Draws the launcher icon: a capsule in the corners of the scanner's frame, which the owner picked (2026-12-28) over their own
picture (docs/design/logo-source.png, redrawn here with a score line on both round pills and the pills bigger) and a barcode
capsule.

    pip install shapely cairosvg pillow
    python3 tools/make_launcher_icon.py

Writes drawable/ic_launcher_{foreground,monochrome}.xml, docs/design/icon-256.png (for the apps list in app-common) and
docs/design/icon-options.png (all of them side by side).
"""
import io
import math
import pathlib

import cairosvg
import shapely
from PIL import Image, ImageDraw, ImageFont
from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
BG, RED, CREAM, EDGE, SCORE = "#0F1420", "#FF4747", "#FFF9EC", "#DBD2C2", "#CFC5B4"

# Shapes are in the picture's pixels (its tile is 1058 wide, shown at 72 dp), then moved to the middle of 108 x 108 dp.
SCALE = 72 / 1058


def capsule(cx, cy, r, half, tilt, gap):
    """(the red end, the cream end), a capsule leaning right by [tilt] degrees."""
    whole = LineString([(cx, cy - half), (cx, cy + half)]).buffer(r, quad_segs=32)
    big = 4 * half
    ends = whole.intersection(box(cx - big, cy - big, cx + big, cy - gap / 2)), whole.intersection(box(cx - big, cy + gap / 2, cx + big, cy + big))
    return [affinity.rotate(e, tilt, origin=(cx, cy)) for e in ends]


def tablet(cx, cy, s, tilt, line):
    """(side, face, score line) of a round tablet seen from a little above."""
    def oval(x, y):
        return affinity.rotate(affinity.scale(Point(x, y).buffer(1, quad_segs=32), 118 * s, 96 * s), tilt)
    face = oval(cx, cy)
    side = face.union(oval(cx - 14 * s, cy + 32 * s)).convex_hull
    a = math.radians(line)
    reach = 200 * s
    score = LineString([(cx - reach * math.cos(a), cy - reach * math.sin(a)), (cx + reach * math.cos(a), cy + reach * math.sin(a))]).buffer(8 * s, cap_style="flat")
    return side, face, score.intersection(face)


def owners():
    """The owner's picture redrawn: [(shape, colour, alpha)], back to front."""
    red, cream = capsule(570, 601, 145, 193, 30, 39)
    back = tablet(905, 610, 1.17, -8, 43)
    front = tablet(958, 777, 1.17, 14, 43)
    layers = [(red, RED, 1), (cream, CREAM, 1)]
    for t in (back, front):
        if t is front:
            layers.append((front[0].buffer(12).intersection(back[0]), "#000000", 0.16))
        layers += [(t[0], EDGE, 1), (t[1], CREAM, 1), (t[2], SCORE, 1)]
    return layers


def owners_mono():
    """The owner's picture in one colour: the score lines and a gap round the front pill are cut out."""
    red, cream = capsule(570, 601, 145, 193, 30, 39)
    back = tablet(905, 610, 1.17, -8, 43)
    front = tablet(958, 777, 1.17, 14, 43)
    cut = front[0].buffer(16)
    out = [(red, "#FFFFFF", 1), (cream, "#FFFFFF", 0.6)]
    for t, minus in ((back, cut), (front, Polygon())):
        face = t[1].difference(t[2].buffer(5))
        out += [(face.difference(minus), "#FFFFFF", 1), (t[0].difference(t[1]).difference(minus), "#FFFFFF", 0.45)]
    return out


def barcode_capsule(cx=570, cy=601, k=1.0):
    """Suggestion A: one capsule whose cream half is a barcode: medicine and scanning in one shape."""
    red, cream = capsule(cx, cy, 175 * k, 215 * k, 30, 40 * k)
    out = [(red, RED, 1), (cream, CREAM, 1)]
    x = -122
    for w in (20, 38, 16, 28, 44, 18):
        bar = box(cx + x * k, cy + 72 * k, cx + (x + w) * k, cy + 262 * k)
        out.append((affinity.rotate(bar, 30, origin=(cx, cy)).intersection(cream), BG, 1))
        x += w + 16
    return out


def framed(cream_alpha=1.0, one=None):
    """The icon in use (the owner's pick, 2026-12-28): the capsule in the corners of the scanner's frame."""
    red, cream = capsule(570, 601, 112, 142, 30, 32)
    frame = box(570 - 285, 601 - 285, 570 + 285, 601 + 285).buffer(40, quad_segs=16).exterior.buffer(21)
    keep = box(0, 0, 0, 0)
    for sx in (-1, 1):
        for sy in (-1, 1):
            keep = keep.union(box(min(570 + sx * 170, 570 + sx * 400), min(601 + sy * 170, 601 + sy * 400), max(570 + sx * 170, 570 + sx * 400), max(601 + sy * 170, 601 + sy * 400)))
    return [(frame.intersection(keep), one or CREAM, 1), (red, one or RED, 1), (cream, one or CREAM, cream_alpha)]


def placed(layers):
    """Scaled to dp and moved so the drawing sits in the middle; the safe zone is a circle 66 dp wide."""
    allof = layers[0][0]
    for s, _, _ in layers[1:]:
        allof = allof.union(s)
    x0, y0, x1, y1 = allof.bounds
    # The middle of its box, nudged towards the middle of its smallest circle, which alone would leave it looking high.
    c = shapely.minimum_bounding_circle(allof).centroid
    cx, cy = (x0 + x1) / 2 * 0.7 + c.x * 0.3, (y0 + y1) / 2 * 0.7 + c.y * 0.3
    r = max(math.dist((x, y), (cx, cy)) for x, y in allof.convex_hull.exterior.coords) * SCALE
    assert r <= 33, f"outside the safe zone: {r:.1f} dp"
    dx, dy = 54 - cx * SCALE, 54 - cy * SCALE
    return [(affinity.affine_transform(s, [SCALE, 0, 0, SCALE, dx, dy]), col, a) for s, col, a in layers if not s.is_empty]


def path(shape):
    parts = getattr(shape, "geoms", [shape])
    rings = [r for p in parts if isinstance(p, Polygon) and p.area > 0.02 for r in [p.exterior, *p.interiors]]
    return "".join("M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in r.simplify(0.01).coords[:-1]) + "Z" for r in rings)


def vector(layers, note):
    body = "".join(
        f'\n    <path android:fillColor="{col}"' + (f' android:fillAlpha="{a}"' if a != 1 else "") + f' android:fillType="evenOdd"\n        android:pathData="{path(s)}" />'
        for s, col, a in placed(layers))
    return (f'<?xml version="1.0" encoding="utf-8"?>\n<!-- {note} Drawn by tools/make_launcher_icon.py. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp"\n'
            f'    android:viewportWidth="108" android:viewportHeight="108">{body}\n</vector>\n')


def picture(layers, size, radius=0.0, bg=BG, tint=None):
    paths = "".join(f'<path fill="{tint or col}" fill-opacity="{a}" fill-rule="evenodd" d="{path(s)}"/>' for s, col, a in placed(layers))
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="{size}" height="{size}"><rect x="18" y="18" width="72" height="72" rx="{radius}" fill="{bg}"/>{paths}</svg>'
    return Image.open(io.BytesIO(cairosvg.svg2png(svg.encode()))).convert("RGBA")


def sheet():
    W, H = 1520, 620
    out = Image.new("RGBA", (W, H), "#F3F3F5")
    d = ImageDraw.Draw(out)
    bold = lambda s: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", s)
    font = lambda s: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", s)
    src = Image.open(ROOT / "docs/design/logo-source.png").convert("RGBA").crop((98, 91, 1156, 1144)).resize((300, 300), Image.LANCZOS)
    mask = Image.new("L", (1200, 1200), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 1199, 1199), 300, fill=255)
    src.putalpha(mask.resize((300, 300), Image.LANCZOS))
    columns = [
        ("Your picture", "as you sent it", src, None),
        ("Yours, redrawn", "both scored, 17% bigger", picture(owners(), 300, 18), owners()),
        ("Suggestion A", "the white half is a barcode", picture(barcode_capsule(), 300, 18), barcode_capsule()),
        ("In the app (B)", "a capsule being scanned", picture(framed(), 300, 18), framed()),
    ]
    for i, (name, sub, img, layers) in enumerate(columns):
        x = 40 + i * 370
        out.alpha_composite(img, (x, 40))
        d.text((x, 356), name, "#1B1B1F", bold(24))
        d.text((x, 390), sub, "#5B5B63", font(18))
        if layers:
            out.alpha_composite(picture(layers, 96, 36), (x, 450))
            out.alpha_composite(picture(layers, 48, 36), (x + 116, 474))
        if layers and name == "Yours, redrawn":
            out.alpha_composite(picture(owners_mono(), 96, 36, "#D7E3FF", "#1D3B74"), (x + 184, 450))
            d.text((x + 184, 556), "themed", "#5B5B63", font(16))
            d.text((x, 556), "on the phone", "#5B5B63", font(16))
    out.convert("RGB").save(ROOT / "docs/design/icon-options.png", optimize=True)


(RES / "drawable").mkdir(parents=True, exist_ok=True)
(RES / "drawable/ic_launcher_foreground.xml").write_text(vector(framed(), "The launcher icon's picture."))
(RES / "drawable/ic_launcher_monochrome.xml").write_text(vector(framed(0.6, "#FFFFFF"), "The launcher icon in one colour, for themed icons."))
picture(framed(), 256).convert("RGB").save(ROOT / "docs/design/icon-256.png")
sheet()
