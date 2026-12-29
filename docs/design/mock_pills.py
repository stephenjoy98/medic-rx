"""Draws docs/design/swipe-pills-mockup.png: the swipe with a round button beside the card, and thinner lines for centring a picture.

    python3 docs/design/mock_pills.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/swipe-pills-mockup.png
"""
import os

from mock import *
from mock_center import GREEN, S

GREY = "#8E8E8E"


def pulled(card, by, icon, text, tone, side="l", see=1.0):
    """[card] pulled [by] px to the left, or with [side] "r" to the right: it gets that much narrower and its content moves along. The button grows in with it."""
    size = f"right:{by}px;left:0" if side == "l" else f"left:{by}px;right:0"
    move = f"left:{-by}px" if side == "l" else "left:0"
    at = "right:0" if side == "l" else "left:0"
    act = f'<div class="pact {tone}" style="{at};width:{by}px;opacity:{see}"><div class="pill" style="width:{72 * by / 104:.0f}px;height:{46 * by / 104:.0f}px">{ic(icon, 25 * by // 104, "currentColor")}</div>{f'<span>{text}</span>' if see == 1 else ''}</div>' if see else ""
    return f'<div class="pull"><div class="ghost">{card}</div>{act}<div class="part" style="{size}"><div class="moved" style="{move}">{card}</div></div></div>'


syrup = med(pack("#8C2F4B", "#F0C9D5", "bottle"), "Cough Syrup DM", "Dextromethorphan 15 mg/5 mL", 160, 250, "mL", date("2027-08-31"))
gone = med(pack("", "", "vial"), "Amoxicillin", "500 mg capsules", 4, 21, "capsules", tag("error", "Expired 2026-11-30", "red"))
cet = med(pack("#2E7D5B", "#BFE3CF"), "Cetirizine", "10 mg tablets", 18, 30, "tablets", tag("event_busy", "2027-01-31 · 33 days", "amber"))
pep = med(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg", 62, 80, "tablets", date("2028-09-30"))
rows = lambda a, b, c: library([a, b, c, pep], 4)

# A made-up box on white, like most pictures in a shop: the hardest place for a light line.
W, H = 380, 330
PHOTO = f'''<svg width="{W}" height="{H}" viewBox="0 0 380 330" style="position:absolute;left:%dpx;top:%dpx"><rect width="380" height="330" fill="#fff"/><path d="M52 92l12-38h252l12 38z" fill="#E4E6EA"/>
<rect x="52" y="92" width="276" height="186" fill="#F1F2F5"/><text x="190" y="82" text-anchor="middle" font-size="19" font-weight="700" fill="#1F4FA3">Pain Relief</text><text x="190" y="152" text-anchor="middle" font-size="40" font-weight="700" fill="#1F4FA3">Pain Relief</text>
<text x="190" y="186" text-anchor="middle" font-size="17" fill="#5B6270">Ibuprofen 200 mg</text><rect x="52" y="226" width="276" height="52" fill="#1F4FA3"/><text x="190" y="260" text-anchor="middle" font-size="21" font-weight="700" fill="#fff">100 TABLETS</text></svg>'''


def lines(x_on, y_on):
    """One plain line each. The dashes start in the middle, so the two cross in a plus."""
    out = "".join(f'<path d="M{S * i / 3} 0V{S}M0 {S * i / 3}H{S}" stroke="{GREY}" stroke-width="1"/>' for i in (1, 2))
    dash, gap = 9, 7.5
    for down, on in ((True, x_on), (False, y_on)):
        m = S / 2
        ends = [(m, m, m, 0), (m, m, m, S)] if down else [(m, m, 0, m), (m, m, S, m)]
        out += "".join(f'<line x1="{a}" y1="{b}" x2="{c}" y2="{d}" stroke="{GREEN if on else GREY}" stroke-width="{2 if on else 1.25}" stroke-dasharray="{dash} {gap}" stroke-dashoffset="{dash / 2}"/>' for a, b, c, d in ends)
    return f'<svg width="{S}" height="{S}" style="position:absolute;inset:0">{out}</svg>'


def crop(dx, dy):
    at = lambda size, d: (S - size) / 2 + d
    return f'''<div class="scrim"></div><div class="sheet0"><div class="grab"></div><div class="ct">Use this picture?</div><div class="s">Pinch and drag to fit it in the square</div>
<div class="crop">{PHOTO % (at(W, dx), at(H, dy))}{lines(dx == 0, dy == 0)}</div><div class="two">{btn("Another one", "soft")}{btn("Use it")}</div></div>'''


PAGES = [
    ("1  The swipe begins", "The button grows in as the card gets narrower", rows(gone, cet, pulled(syrup, 46, "medication", "Use", "use", see=.6))),
    ("2  Swiped to the left", "It stops here, and the button has to be tapped", rows(gone, cet, pulled(syrup, 104, "medication", "Use", "use"))),
    ("3  Swiped to the right", "The same button, on the other side", rows(gone, cet, pulled(syrup, 104, "medication", "Use", "use", "r"))),
    ("4  Expired", "Discard, in red. It still asks first", rows(pulled(gone, 104, "delete", "Discard", "bin"), cet, syrup)),
    ("5  Fitting a picture", "Thin plain lines, gray so they show on white too", crop(-31, 22)),
    ("6  Centered both ways", "The dashes start in the middle, so they cross in a plus", crop(0, 0)),
]
EXTRA = '''<style>.sheet{grid-template-columns:repeat(3,412px)!important}.ph{height:760px!important;min-height:0!important}.crop{position:relative;height:330px;width:330px;margin:16px auto 18px;background:#fff;border-radius:28px;overflow:hidden}
.pull{position:relative}.tile:has(.pull){background:none!important;overflow:visible}.ghost{visibility:hidden}.part{position:absolute;top:0;bottom:0;overflow:hidden;border-radius:24px;background:var(--card)}.part .moved{position:absolute;top:0;width:388px}
.pact{position:absolute;top:0;bottom:0;width:104px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:6px;font-size:13px;font-weight:600}.pill{width:72px;height:46px;border-radius:23px;display:flex;align-items:center;justify-content:center}
.use .pill{background:var(--ink);color:var(--on)}.bin .pill{background:#C62828;color:#fff}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>Swiping a card, and centering a picture</h2><p>The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
