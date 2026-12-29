"""Draws docs/design/center-lines-mockup.png: dashed lines through the middle when a picture is fitted in the square, green once it's centred.

    python3 docs/design/mock_center.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/center-lines-mockup.png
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


def lines(center, x_on, y_on):
    out = ""
    def line(at, down, colour, wide, edge, dash=""):
        a = f'x1="{at}" y1="0" x2="{at}" y2="{S}"' if down else f'x1="0" y1="{at}" x2="{S}" y2="{at}"'
        return f'<line {a} stroke="#000" stroke-opacity="{edge}" stroke-width="{wide + 1.5}" {dash}/><line {a} stroke="{colour}" stroke-width="{wide}" {dash}/>'
    for i in (1, 2):
        out += line(S * i / 3, True, "#ffffffe6", 1, .35) + line(S * i / 3, False, "#ffffffe6", 1, .35)
    if center:
        for down, on in ((True, x_on), (False, y_on)):
            out += line(S / 2, down, GREEN if on else "#ffffffe6", 3 if on else 1.5, .35, 'stroke-dasharray="9 7.5"')
    return f'<svg width="{S}" height="{S}" style="position:absolute;inset:0">{out}</svg>'


def sheet(dx, dy, center=True):
    at = lambda size, d: (S - size) / 2 + d
    crop = f'<div class="crop">{PHOTO % (at(W, dx), at(H, dy))}{lines(center, dx == 0, dy == 0)}</div>'
    return f'''<div class="scrim"></div><div class="sheet0"><div class="grab"></div><div class="ct">Use this picture?</div><div class="s">Pinch and drag to fit it in the square</div>
{crop}<div class="two">{btn("Another one", "soft")}{btn("Use it")}</div></div>'''


PAGES = [
    ("Now", "Only the lines at each third", sheet(-38, 24, False)),
    ("1  Lines through the middle", "Dashed. White while the picture is off center", sheet(-38, 24)),
    ("2  Close to the middle", "It snaps there with a light tick. That line is green", sheet(0, 24)),
    ("3  Centered both ways", "Both lines are green", sheet(0, 0)),
]
EXTRA = '''<style>.ph{height:570px!important;min-height:0!important}.crop{position:relative;height:330px;width:330px;margin:16px auto 18px;background:#fff;border-radius:28px;overflow:hidden}.sheet{grid-template-columns:repeat(2,412px)!important;justify-content:start}body{width:920px}</style>'''
if __name__ == "__main__":
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{p}</div></div>' for t, s, p in PAGES)
    top = '<div class="top"><div><h2>Centering a picture</h2><p>The lines only help on the screen: they aren\'t in the saved picture.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + top + '<div class="sheet">' + body + "</div>")
