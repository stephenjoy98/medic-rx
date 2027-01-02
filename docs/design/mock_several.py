"""Draws several-boxes-mockup.png: adding several boxes of one product in one go, each with its own expiry date and lot.

    python3 docs/design/mock_several.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/several-boxes-mockup.png
"""
import os

from mock import *
from mock_groups import CODE, CSS2 as GROUPS, FR, MODE, VIAL, cam, child, group_card, ibu, page, pens
from mock_guided import CSS2 as BOXES, G, side, tag as label
from mock_swipe import EXTRA, FRAME, done, wait

NAME = "Example Insulin Vials"
found = lambda sub: f'<div class="found" style="margin-bottom:12px">{VIAL(56)}<div class="grow"><div class="b" style="font-weight:600">{NAME}</div><div class="s">{sub}</div></div>{ic("check_circle", 26, GREEN)}</div>'
small = lambda n: f'<div class="how"><div class="grow"><div class="b">How many boxes?</div><div class="s">All with this barcode</div></div><div class="mini2">{ic("remove", 22, "var(--ink)")}</div><b>{n}</b><div class="mini2">{ic("add", 22, "var(--ink)")}</div></div>'
two = lambda a, b: f'<div class="two" style="margin-top:14px">{btn(a, "soft")}{btn(b)}</div>'


def boxes(at, got, soon=None):
    """The boxes: read, the one in front of the camera, and those to come."""
    rows = []
    for i in range(3):
        n = f'<div class="num0 {"on" if i == at else ""}">{i + 1}</div>'
        if i < len(got):
            mark = '<span class="next" style="background:var(--amber)">Sooner</span>' if i == soon else ""
            rows.append(row(n, f"{got[i][0]}{mark}", f"Lot {got[i][1]}", done()))
        elif i == at:
            rows.append(row(n, "Show its lot and expiry date", "Or its square code, if it has one", wait()))
        else:
            rows.append(f'<div class="later">{row(n, f"Box {i + 1}", "Next" if i == at + 1 else "Last")}</div>')
    return tiles(rows).replace('class="tiles"', 'class="tiles up"')


def shot(box, hint, sheet, tagged=""):
    return camera(box, FRAME, hint, sheet, "Box").replace('<div class="step">Box</div>', '<div class="step">3 boxes</div>') + (f'<div class="tagp">{tagged}</div>' if tagged else "")


A, B, C = ("2029-07-31", "B3318"), ("2029-07-31", "B3318"), ("2028-07-31", "A1204")
s1 = cam(found("UPC 099999123456") + small(3) + f'<div style="margin-top:14px">{btn("Next: the first box", "wide")}</div>' + f'<div class="two" style="margin-top:8px">{btn("Type it in", "soft", "edit_note")}{btn("Scan again", "soft", "refresh")}</div>', "Point at the barcode on the box", 0)
s2 = shot(side(("LOT B3318", G), ("EXP 2029 JL", G)), "Put it aside, take the next one", '<div class="ct">Box 2 of 3</div>' + boxes(1, [A]) + two("Same as box 1", "Type it in"), label(G, "check_circle", "Box 1: 2029-07-31"))
s3 = shot(side(("LOT A1204", G), ("EXP 2028 JL", G)), "That's all of them", '<div class="ct">3 boxes read</div>' + boxes(3, [A, B, C], 2) + f'<div style="margin-top:14px">{btn("Check them", "wide")}</div>', label(G, "check_circle", "Box 3: 2028-07-31"))

ask = lambda icon, tone, title, text, a, b: f'<div class="found" style="margin-bottom:6px;align-items:flex-start">{ic(icon, 30, tone)}<div class="grow"><div class="b" style="font-weight:600">{title}</div><div class="s" style="margin-top:3px">{text}</div></div></div>' + two(a, b)
s4 = shot(side(("LOT B3318", G), ("EXP 2029 JL", G)), "Hold on, one question", ask("help", "var(--amber)", "Is this another box?", "It has the same lot and expiry date as box 1. That can be right, or it's box 1 again.", "It's box 1 again", "Yes, it's box 2") + '<div style="height:10px"></div>' + boxes(1, [A]))

each = lambda n, e, l, soon="": f'<div class="child"><div class="num0">{n}</div><div class="grow"><div class="b">{e}{soon}</div><div class="s">Lot {l} · 1 of 1 vial left</div></div>{ic("edit", 20)}</div>'
s5 = bar("3 new packages", "close", btn("Save all", "small")) + f'''<div class="card tip">{ic("rule", 24, "var(--ink)")}<div><div class="b">Check them against the boxes</div><div class="s">Nothing is saved until you tap Save all</div></div></div>
<div class="hrow">{VIAL(74)}<div class="grow">{field("Name", NAME, "From the barcode")}</div></div>
<div class="two f">{field("In each box", "1", "Read from the box")}{field("Unit", "vials", end=ic("expand_more", 22))}</div>
<div class="two f">{field("DIN", "02273357", "Read from the box")}{field("Low at", "1", "All of them together")}</div>
<div class="head" style="margin:10px 4px 8px">Each box</div><div class="kids pick">{each(1, *A)}{each(2, *B)}{each(3, *C, '<span class="next" style="background:var(--amber)">Sooner</span>')}</div>
<div style="height:12px"></div>{field("Notes", "~Where it's kept, who it's for…")}'''
kids = '<div class="kids">' + child(1, 1, "vial", "2028-07-31", "A1204", "Expires first", None) + child(1, 1, "vial", "2029-07-31", "B3318", "", None) * 2 + "</div>"
s6 = page([pens, group_card(VIAL(), NAME, "Insulin 100 units/mL", 3, 3, "vials", date("from 2028-07-31"), 3, True) + kids, ibu], 5)

PAGES = [("1  Say how many boxes", "It starts at 1, so adding one box stays as it is", s1), ("2  One box after the other", "Only the lot and expiry date are asked again", s2),
         ("3  A different date is marked", "Each box keeps its own date and lot", s3), ("4  The same box twice?", "It asks, so one box isn't counted as two", s4),
         ("5  Check them all at once", "Tap a box to correct its date, lot or count", s5), ("6  One card in the list", "With each box inside", s6)]
CSS3 = '''<style>.how{display:flex;align-items:center;gap:12px;background:var(--high);border-radius:20px;padding:12px 14px 12px 18px}.how>b{font-size:22px;min-width:22px;text-align:center}.mini2{width:44px;height:44px;border-radius:16px;background:#474747;display:flex;align-items:center;justify-content:center}
.num0{width:26px;height:26px;border-radius:13px;background:#474747;color:var(--ink);font-size:14px;font-weight:650;display:flex;align-items:center;justify-content:center;flex:none}.num0.on{background:var(--ink);color:#111}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: several boxes of the same product</h2><p>Made-up medicines and numbers.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + BOXES + GROUPS + CSS3 + top + '<div class="sheet">' + body + "</div>")
