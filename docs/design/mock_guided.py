"""Draws guided-scan-mockup.png: the scanner asks for one thing at a time, with a coloured box around what it's reading.

    python3 docs/design/mock_guided.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/guided-scan-mockup.png
"""
import os

from mock import *
from mock_swipe import EXTRA, FRAME, done, flap, wait

G, Y, R = "#34C759", "#FFC233", "#FF5A4F"


def tag(tone, icon, text):
    return f'<div class="tagc" style="background:{tone}">{ic(icon, 18, "#111")}<span>{text}</span></div>'


def side(*lines, blur=0):
    """The side of the box in view: each line with the colour of its box, or None."""
    body = "".join(f'<div class="line" style="{f"border-color:{c};box-shadow:0 0 0 4px {c}44" if c else ""}"><span style="display:inline-block;filter:blur({blur}px)">{t}</span></div>' for t, c in lines)
    return f'<div class="flap"><div class="tiny">FILM-COATED TABLETS · COMPRIMÉS PELLICULÉS</div><div class="stamp">{body}</div></div>'


def things(at, din=None, lot=None, exp=None, count=None, bad=None):
    kinds = [("health_and_safety", "DIN", "8 digits, on the front", din, 1), ("tag", "Lot", "Next to LOT, L or BATCH", lot, 2),
             ("event", "Expiry date", "Next to EXP, often on the end flap", exp, 2), ("inventory_2", "Quantity", "On the front, like “80 tablets”", count, 3)]
    out = []
    for i, t, w, v, step in kinds:
        if v:
            r = row(ic(i), v[0], v[1], done())
        elif bad == t:
            r = row(ic(i, 24, "var(--red)"), t, "Couldn't read it", ic("error", 22, "var(--red)"))
        elif step == at:
            r = row(ic(i), t, w, wait())
        else:
            r = f'<div class="later">{row(ic(i), t, "Next" if step == at + 1 else "Last", "")}</div>'
        out.append(r)
    return tiles(out).replace('class="tiles"', 'class="tiles up"')


D = ("DIN 02273357", "Found at Health Canada")
L = ("Lot 7K2041", "You said it's right")
E = ("2028-09-30", "Printed as “2028 SE”")
C = ("80 tablets", "In the package")
two = lambda a, b="", i="": f'<div class="two" style="margin-top:14px">{btn(a, "soft")}{btn(b, "", i)}</div>'
one = lambda a: f'<div style="margin-top:14px">{btn(a, "soft wide")}</div>'


def shot(box, title, label, card, step):
    return camera(box, FRAME, title, card, step) + (f'<div class="tagp">{label}</div>' if label else "")


s1 = shot(side(("DIN 02273357", None), ("80 TABLETS", None)), "First, the DIN", "", '<div class="ct">1 of 3 · DIN</div>' + things(1) + two("There's no DIN", "Type it in"), "The rest of the box")
s2 = shot(side(("DIN 02273357", G), ("80 TABLETS", None)), "Got it", tag(G, "check_circle", "DIN 02273357"), '<div class="ct">1 of 3 · DIN</div>' + things(1, D) + one("Next: lot and expiry"), "The rest of the box")
s3 = shot(side(("LOT 7K2041", Y), ("EXP 2028 SE", Y), blur=2.2), "Now the lot and expiry date", tag(Y, "center_focus_weak", "Blurry: hold still"), '<div class="ct">2 of 3 · Lot and expiry</div>' + things(2, D) + two("Skip", "Type it in"), "The rest of the box")
s4 = shot(side(("LOT 7K2041", G), ("EXP 2▒2▒ S▒", R)), "The expiry date can't be read", tag(R, "error", "Couldn't read it"), '<div class="ct">2 of 3 · Lot and expiry</div>' + things(2, D, L, bad="Expiry date") + two("Try again", "Pick the date", "event"), "The rest of the box")
s5 = shot(side(("80 TABLETS", G), ("DIN 02273357", None)), "Last, how many are in it", tag(G, "check_circle", "80 tablets"), '<div class="ct">3 of 3 · Quantity</div>' + things(3, D, L, E, C) + f'<div style="margin-top:14px">{btn("Check it", "wide")}</div>', "The rest of the box")

why = lambda c, i, t, s: f'<div class="card tip" style="background:var(--high);margin-bottom:10px;border:2px solid {c}">{ic(i, 24, c)}<div><div class="b">{t}</div><div class="s">{s}</div></div></div>'
s6 = f'''<div style="padding:70px 16px 0"><div class="ct" style="margin-bottom:16px">What the colours mean</div>
{why(G, "check_circle", "Green: read", "It buzzes, ticks it off and goes to the next one by itself. A lot number is still shown to you first.")}
{why(Y, "center_focus_weak", "Yellow: found, but there's a problem", "It says what to do: “Blurry: hold still”, “Too dark: turn on the light”, “Too small: move closer” or “Tilt it: there's glare”.")}
{why(R, "error", "Red: can't be read", "After about 6 seconds of trying. You can try again, type it in or skip it. It never guesses.")}
<div class="s" style="padding:12px 4px;line-height:1.55">Each colour has its own icon and words, so it also works if you can't tell the colours apart.<br><br>Anything you already have is skipped: if the MedicRx list knows the DIN and quantity, it only asks for the lot and expiry.<br><br>If something for a later step happens to be in view, it's ticked off too, so you don't point at it twice.</div></div>'''

PAGES = [("1  First the DIN", "One thing at a time; the others wait, dimmed", s1), ("2  Green: it's read", "The box sits on the words; the next step comes by itself", s2),
         ("3  Yellow: a problem", "The words are found, and it says what to do", s3), ("4  Red: can't be read", "After about 6 seconds: try again or pick it yourself", s4),
         ("5  Last the quantity", "Then on to checking everything", s5), ("6  How it behaves", "An explanation for you, not a page in the app", s6)]
CSS2 = '''<style>.line{padding:4px 10px;margin:0 0 10px;border:3px solid transparent;border-radius:9px;width:max-content}.later{opacity:.42}
.tagp{position:absolute;left:0;right:0;top:384px;display:flex;justify-content:center;z-index:2}.tagc{display:flex;gap:7px;align-items:center;color:#111;font-weight:650;font-size:15px;border-radius:18px;padding:8px 14px}
.btn.wide{width:100%;margin:0}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: one thing at a time, with coloured boxes</h2><p>After the barcode: DIN, then lot and expiry date, then quantity.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + CSS2 + top + '<div class="sheet">' + body + "</div>")
