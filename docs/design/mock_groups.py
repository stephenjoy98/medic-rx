"""Draws groups-and-scan-to-use-mockup.png: packages of one product on one card, and using some by scanning the box.

    python3 docs/design/mock_groups.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/groups-and-scan-to-use-mockup.png
"""
import os

from mock import *
from mock_swipe import EXTRA

OLD = '<div class="line in"><span class="s">Soonest expiry first</span></div>'
VIAL = lambda s=52: pack("#5B2C83", "#D9C2EE", "bottle", s)
PENS = lambda s=52: pack("#0F6E84", "#BFE6EE", "box", s)


def group_card(pic, name, sub, left, size, unit, state, n, opened=False):
    badge = f'<div class="more">{n} packages{ic("expand_less" if opened else "expand_more", 18, "currentColor")}</div>'
    return med(pic, name, f'<div class="nm"><span>{sub}</span>{badge}</div>', left, size, unit, state)


def child(left, size, unit, exp, lot, note="", on=False):
    pill = f'<span class="next">{note}</span>' if note else ""
    return f'<div class="child"><div class="grow"><div class="b">{left} of {size} {unit}{pill}</div><div class="s">Expires {exp} · Lot {lot}</div></div>{(ic("check_circle", 24, "var(--ink)") if on else ic("radio_button_unchecked", 24)) if on is not None else CHEVRON}</div>'


def page(cards, n):
    p = library(cards, n)
    assert OLD in p
    return p.replace(OLD, f'<div class="sortby">{ic("sort", 20, "var(--ink)")}<span>Name, A to Z</span>{ic("expand_more", 20)}</div>').replace('<div class="chip">' + ic("error", 17, "var(--red)") + "Expired · 1</div>", "").replace('<div class="chip">' + ic("event_busy", 17, "var(--amber)") + "Soon · 1</div>", "").replace("Low · 1", "Low · 1")


pens = med(PENS(), "Example Insulin Pens", "Insulin 100 units/mL", 4, 5, "pens", date("2029-01-31"))
vials = lambda o=False: group_card(VIAL(), "Example Insulin Vials", "Insulin 100 units/mL", 3, 4, "vials", date("from 2028-07-31"), 3, o)
ibu = med(IBU(), "Ibuprofen", "200 mg tablets", 8, 100, "tablets", '<div class="tags"><span class="s">2027-08-31</span>' + tag("inventory_2", "Low", "blue") + "</div>")
pep = group_card(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg", 142, 160, "tablets", date("from 2028-03-31"), 2)
vitd = med(pack("#D98A1F", "#F8E3BF", "bottle"), "Vitamin D", "1000 IU tablets", 144, 180, "tablets", date("2028-10-31"))

s1 = page([pens, vials(), ibu, pep, vitd], 8)
kids = '<div class="kids">' + child(1, 2, "vials", "2028-07-31", "A1204", "Expires first", None) + child(1, 1, "vial", "2029-07-31", "B3318", "", None) + child(1, 1, "vial", "2029-07-31", "B3319", "", None) + "</div>"
s2 = page([pens, vials(True) + kids, ibu, pep, vitd], 8)

MODE = lambda on: f'<div class="mode"><div class="{"on" if on == 0 else ""}">{ic("add", 19, "currentColor")}Add</div><div class="{"on" if on == 1 else ""}">{ic("remove", 19, "currentColor")}Use</div></div>'
CODE = f'<div class="boxback">{upc("099999123456")}</div>'
FR = "left:52px;top:236px;width:308px;height:168px"
# The switch is at the bottom, and goes once a barcode is read.
cam = lambda sheet, hint, on=1, switch=True: camera(CODE, FR, hint, sheet + (MODE(on) if switch else ""), "Use some" if on else "Barcode")

s3 = cam('<div class="ct">Scan what you used</div><div class="s" style="margin-bottom:14px">The barcode finds it in your list. Then you say how many, and nothing changes until you tap Save.</div>' + btn("Pick it from the list", "soft wide", "medication"), "Point at the barcode on the box")

step = lambda n, u: f'<div class="stepper"><div class="round">{ic("remove", 28, "var(--ink)")}</div><div class="num">{n}<span>{u}</span></div><div class="round">{ic("add", 28, "var(--ink)")}</div></div>'
end = f'<div class="two" style="margin-top:14px">{btn("Cancel", "soft")}{btn("Save")}</div>'
when = field("When", "Today, 12:30", "", "schedule", end=ic("expand_more", 22))
found = lambda pic, name, sub: f'<div class="found" style="margin-bottom:4px">{pic}<div class="grow"><div class="b" style="font-weight:600">{name}</div><div class="s">{sub}</div></div>{ic("check_circle", 26, GREEN)}</div>'
s4 = cam(found(PENS(56), "Example Insulin Pens", "4 of 5 pens left · expires 2029-01-31") + step(1, "pen") + when +
         f'<div class="card tip" style="margin:14px 0 0;background:var(--high)">{ic("inventory_2", 24)}<div><div class="b">3 left after this</div><div class="s">Low at 2</div></div></div>' + end, "Found in your list", switch=False)
s5 = cam(found(VIAL(56), "Example Insulin Vials", "3 left in 3 packages") + '<div class="s" style="margin:12px 2px 8px">From which one?</div><div class="kids pick">' +
         child(1, 2, "vials", "2028-07-31", "A1204", "Expires first", True) + child(1, 1, "vial", "2029-07-31", "B3318") + child(1, 1, "vial", "2029-07-31", "B3319") + "</div>" + step(1, "vial") + end, "Found in your list", switch=False)
s6 = cam(f'<div class="found" style="margin-bottom:6px">{ic("help", 30, "var(--amber)")}<div class="grow"><div class="b" style="font-weight:600">This one isn\'t in your list</div><div class="s">UPC 099999123456</div></div></div><div class="s" style="margin:8px 0 14px">Add it first, then you can use some. If you typed yours in without a barcode, pick it from the list: it\'s remembered for next time.</div>' +
         f'<div class="two">{btn("Pick from the list", "soft")}{btn("Add it")}</div>', "Not in your list", switch=False)

PAGES = [("1  One card per product", "All its packages added up, with the soonest expiry", s1), ("2  Tap it to open it", "Each package with its own count, expiry and lot", s2),
         ("3  Scan to use", "Add or Use, at the bottom until a barcode is read", s3), ("4  You have one package", "It opens straight on how many", s4),
         ("5  You have several", "The soonest to expire is picked; tap another", s5), ("6  Not in your list", "Nothing is used; you can add it", s6)]
CSS2 = '''<style>.nm{display:flex;align-items:center;gap:8px}.med .b{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.nm>span{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.more{display:flex;align-items:center;gap:2px;font-size:12px;font-weight:600;color:var(--ink);background:#474747;border-radius:12px;padding:3px 6px 3px 10px;flex:none}
.med .grow{min-width:0}.kids{padding:0 12px 12px 14px;display:flex;flex-direction:column;gap:2px}.child{display:flex;align-items:center;gap:12px;background:var(--high);border-radius:5px;padding:10px 14px}.kids .child:first-child{border-radius:16px 16px 5px 5px}.kids .child:last-child{border-radius:5px 5px 16px 16px}
.kids.pick{padding:0}.next{font-size:11.5px;font-weight:600;color:#111;background:#C7C7C7;border-radius:8px;padding:2px 7px;margin-left:8px}.child .b{font-size:15px}
.sortby{display:inline-flex;align-items:center;gap:8px;font-size:14px;font-weight:600;padding:8px 12px 8px 14px;margin:2px 0 6px}
.mode{display:flex;gap:3px;color:var(--ink);font-size:15.5px;font-weight:600;margin-top:16px}.mode div{flex:1;display:flex;gap:8px;align-items:center;justify-content:center;height:52px;background:var(--high);border-radius:8px}.mode div:first-child{border-radius:26px 8px 8px 26px}.mode div:last-child{border-radius:8px 26px 26px 8px}.mode .on{background:#E3E3E3;color:#111;border-radius:26px!important}
.btn.wide{width:100%;margin:0}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: one card per product, and scan to use</h2><p>Made-up medicines and numbers.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + CSS2 + top + '<div class="sheet">' + body + "</div>")
