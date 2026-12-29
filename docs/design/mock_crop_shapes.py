"""Draws docs/design/crop-shapes-mockup.png: the same picture fitting for a square, a circle and a rectangle.

    python3 docs/design/mock_crop_shapes.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/crop-shapes-mockup.png
"""
import os

from mock import CSS, btn, ic

S = 330
GREEN = "#2FBF4F"
W, H = 470, 400
# A made-up photo of a box, in the middle of its picture.
PHOTO = f'''<svg width="{W}" height="{H}" viewBox="0 0 470 400" style="position:absolute;left:%dpx;top:%dpx"><rect width="470" height="400" fill="#C9B08C"/>
<g stroke="#B79C76" stroke-width="3">{"".join(f'<path d="M0 {y}H470"/>' for y in (62, 131, 204, 270, 338))}</g><rect x="93" y="116" width="296" height="182" rx="8" fill="#0003"/>
<rect x="87" y="109" width="296" height="182" rx="8" fill="#1F4FA3"/><rect x="87" y="238" width="296" height="53" rx="8" fill="#E4B93B"/>
<text x="235" y="172" text-anchor="middle" font-size="37" font-weight="700" fill="#fff">Pepcid AC</text><text x="235" y="207" text-anchor="middle" font-size="18" fill="#fff">Famotidine 20 mg</text>
<text x="235" y="272" text-anchor="middle" font-size="21" font-weight="700" fill="#1F2A44">80 TABLETS</text></svg>'''


def frame(w, h, round_=False, dx=0, dy=0):
    def line(down, at, colour, wide, dash=""):
        a = f'x1="{at}" y1="0" x2="{at}" y2="{h}"' if down else f'x1="0" y1="{at}" x2="{w}" y2="{at}"'
        return f'<line {a} stroke="#000" stroke-opacity=".35" stroke-width="{wide + 1.5}" {dash}/><line {a} stroke="{colour}" stroke-width="{wide}" {dash}/>'
    dash = 'stroke-dasharray="9 7.5"'
    out = "".join(line(True, w * i / 3, "#ffffffe6", 1) + line(False, h * i / 3, "#ffffffe6", 1) for i in (1, 2))
    out += "".join(line(d, at / 2, GREEN if on else "#ffffffe6", 3 if on else 1.5, dash) for d, at, on in ((True, w, dx == 0), (False, h, dy == 0)))
    shade = f'<path fill="#000" fill-opacity=".55" fill-rule="evenodd" d="M0 0H{w}V{h}H0ZM{w / 2} 0A{w / 2} {w / 2} 0 1 0 {w / 2} {w}A{w / 2} {w / 2} 0 1 0 {w / 2} 0Z"/><circle cx="{w / 2}" cy="{w / 2}" r="{w / 2 - 1}" fill="none" stroke="#fff" stroke-width="2"/>' if round_ else ""
    clip = f'<clipPath id="c"><circle cx="{w / 2}" cy="{w / 2}" r="{w / 2}"/></clipPath>' if round_ else ""
    return f'''<div class="crop" style="width:{w}px;height:{h}px">{PHOTO % ((w - W) / 2 + dx, (h - H) / 2 + dy)}<svg width="{w}" height="{h}" style="position:absolute;inset:0">{clip}<g {'clip-path="url(#c)"' if round_ else ""}>{out}</g>{shade}</svg></div>'''


def sheet(crop, what):
    return f'''<div class="scrim"></div><div class="sheet0"><div class="grab"></div><div class="ct">Use this picture?</div><div class="s">Pinch and drag to fit it in the {what}</div>
{crop}<div class="two">{btn("Another one", "soft")}{btn("Use it")}</div></div>'''


PAGES = [
    ("Square", "MedicRx, as in 0.4.1", sheet(frame(S, S, dy=24), "square")),
    ("Circle", "Darker outside the circle", sheet(frame(S, S, True, dy=24), "circle")),
    ("Rectangle", "Any shape, wide or tall. Here 4 by 3", sheet(frame(S, 248), "frame")),
]
EXTRA = '''<style>.ph{height:570px!important;min-height:0!important}.crop{position:relative;margin:16px auto 18px;background:#fff;border-radius:28px;overflow:hidden}.sheet{grid-template-columns:repeat(3,412px)!important;justify-content:start}</style>'''
if __name__ == "__main__":
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{p}</div></div>' for t, s, p in PAGES)
    top = '<div class="top"><div><h2>One picture picker, three shapes</h2><p>The same lines, snapping and haptics in each. The lines are only on the screen.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + top + '<div class="sheet">' + body + "</div>")
