"""Draws the page of swipe-scan-discard-mockup.png (what the scanner looks for, lot check, fields to fill in, swipe to use, discard).

    python3 docs/design/mock_swipe.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/swipe-scan-discard-mockup.png
"""
import os

from mock import *

wait = lambda: f'<div class="wait"></div>'
done = lambda: ic("check_circle", 22, GREEN)
ask = lambda: ic("help", 22, "var(--amber)")
FRAME = "left:44px;top:206px;width:324px;height:228px"
STEP = "2 of 2 · The rest of the box"


def flap(*lines):
    body = "".join(f'<div class="{"boxed" if on else "plain"}">{t}</div>' for t, on in lines)
    return f'<div class="flap"><div class="tiny">FILM-COATED TABLETS · COMPRIMÉS PELLICULÉS</div><div class="stamp">{body}</div></div>'


def found(expiry=None, count=None, din=None, lot=None):
    """The list of what the camera looks for; what it hasn't read yet says where to point."""
    kinds = [("event", "Expiry date", "Next to EXP, often on the end flap", expiry), ("inventory_2", "How many are in it", "On the front, like “80 tablets”", count),
             ("health_and_safety", "DIN", "8 digits, on the front", din), ("tag", "Lot", "Next to LOT, L or BATCH", lot)]
    return tiles([row(ic(i), v[0], v[1], v[2]) if v else row(ic(i, 24, "var(--line2)"), f'<span class="dimb">{t}</span>', w, wait()) for i, t, w, v in kinds]).replace('class="tiles"', 'class="tiles up"')


D = ("DIN 02273357", "Found at Health Canada", done())
E = ("30 September 2028", "Printed as “2028 SE”", done())
L = ("Lot 7K2041", "You said it's right", done())
buttons = lambda a: f'<div class="two" style="margin-top:14px">{btn(a, "soft")}{btn("Check it")}</div>'

s1 = camera(flap(("DIN 02273357", 0), ("LOT 7K2041", 0), ("EXP 2028 SE", 0)), FRAME, "Point at any of these, in any order",
            '<div class="ct">Looking for 4 things</div>' + found() + buttons("Pick the date"), STEP)
s2 = camera(flap(("(L) 7K2041", 1), ("EXP 2028 SE", 1)), FRAME, "Hold on, one question",
            f'''<div class="ct">Is this the lot number?</div><div class="s">The box says “(L) 7K2041”. LOT, L and BATCH can all mean the lot.</div>
<div class="lotno">7K2041</div><div class="two">{btn("No, it isn't", "soft")}{btn("Yes, that's it", "", "check")}</div>
<div class="s mid">Ticked off so far: expiry date, DIN</div>''', STEP)
s3 = camera(flap(("DIN 02273357", 1), ("(L) 7K2041", 1), ("EXP 2028 SE", 1)), FRAME, "Now the side that says how many",
            '<div class="ct">1 thing left</div>' + found(E, None, D, L) + buttons("Type it in"), STEP)

need = lambda label, value, note, icon="", end="": field(label, value, note, icon, "amber", end=end)
s4 = bar("New package", "close", btn("Save", "small off")) + f'''<div class="card tip need">{ic("rule", 24, "var(--amber)")}<div><div class="b">3 boxes need a look</div><div class="s">They're in yellow. The rest came from the box.</div></div></div>
<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", "From the barcode")}</div></div>
<div class="two f">{field("Ingredient", "Famotidine", "Health Canada")}{field("Strength", "20 mg", "Health Canada")}</div>
{need("Expiry date", "~Pick the date on the box", "Needed to save", "event")}
<div class="two f">{need("In the package", "~How many", "Needed to save")}{field("Unit", "tablets", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "~Same as above")}{field("Low at", "10", "Tells you at 10 left")}</div>
<div class="two f">{field("DIN", "02273357", "Read from the box")}{need("Lot", "7K2041", "Printed as (L): is it right?")}</div>
{field("Notes", "~Where it's kept, who it's for…")}'''


def swiped(card, icon, text, tone, side=""):
    """A card held partly open: swiped to the right, or to the left with [side] "l"."""
    return f'<div class="swipe {tone} {side}"><div class="act">{ic(icon, 26, "currentColor")}<span>{text}</span></div><div class="slid">{card}</div></div>'


syrup = med(pack("#8C2F4B", "#F0C9D5", "bottle"), "Cough Syrup DM", "Dextromethorphan 15 mg/5 mL", 160, 250, "mL", date("Aug 2027"))
base = [MEDS[0], MEDS[1], syrup] + MEDS[3:]
s5 = library([base[0], base[1], swiped(syrup, "medication", "Use", "use")] + base[3:], 6)
s6 = library(base, 6) + f'''<div class="scrim up3"></div><div class="sheet0 up3"><div class="grab"></div><div class="ct">How much did you use?</div><div class="s">Cough Syrup DM · 160 mL left</div>
<div class="stepper"><div class="round">{ic("remove", 28, "var(--ink)")}</div><div class="num">10<span>mL</span></div><div class="round">{ic("add", 28, "var(--ink)")}</div></div>
{field("When", "Today, 12:30", "", "schedule", end=ic("expand_more", 22))}
<div class="card tip" style="margin:14px 0;background:var(--high)">{ic("inventory_2", 24)}<div><div class="b">150 mL left after this</div><div class="s">Low at 50</div></div></div>
<div class="two">{btn("Cancel", "soft")}{btn("Save")}</div></div>'''

s7 = library([swiped(MEDS[0], "delete", "Discard", "bin", "l")] + base[1:], 6)
page = bar("", "arrow_back", ic("edit", 24, "var(--ink)") + '<div style="width:22px"></div>' + ic("more_vert", 24, "var(--ink)")) + f'''<div class="apphead">{pack("", "", "vial", 64)}<div><div class="t">Amoxicillin</div><div class="s">500 mg capsules</div></div></div>
<div class="card tip redcard">{ic("error", 24, "var(--red)")}<div><div class="b">Expired 30 November 2026</div><div class="s">28 days ago</div></div></div>
<div class="card hero">{ring(19, 4, "of 21 left")}<div class="grow"><div class="b">17 capsules used</div><div class="s" style="margin-bottom:14px">Since 2 November</div>{btn("Correct count", "soft")}</div></div>''' + tiles([
    row(ic("tag"), "DIN 00000000 · Lot A1204", "No UPC")]) + head("History") + tiles([
    row(ic("remove_circle"), "Used 1", "Sunday, 8 November"), row(ic("remove_circle"), "Used 2", "Saturday, 7 November")])
s8 = page + f'<div class="foot">{btn("Discard medication", "redbtn wide", "delete")}</div>'
s9 = s8 + f'''<div class="scrim up3"></div><div class="dlg">{ic("delete", 28, "var(--red)")}<div class="ct">Discard this medication?</div>
<div class="s">Amoxicillin, 4 capsules left, expired 30 November 2026. It leaves your list and you get no more reminders about it.</div>
<div class="s" style="margin-top:10px">Pharmacies take back old medicine.</div><div class="two" style="margin-top:22px">{btn("Keep it", "soft")}{btn("Discard", "redbtn")}</div></div>'''

PAGES = [("1  What to point at", "The camera says what it looks for and where to find it", s1, ""),
         ("2  Is this the lot?", "Asked for (L), LOT and BATCH, before it's used", s2, ""),
         ("3  Then the count", "Ticked as they're read; asks for what's left", s3, ""),
         ("4  Boxes that need a look", "Yellow, like the expiry date, until they're filled in", s4, ""),
         ("5  Swipe a card a little", "Right or left: the same Use button on either side", s5, ""),
         ("6  Tap Use", "How much and when, in tablets, mL or anything else", s6, ""),
         ("7  Swipe an expired one", "Discard, also on either side (shown to the left)", s7, ""),
         ("8  Open an expired one", "A red Discard button at the bottom", s8, ""),
         ("9  Are you sure?", "Nothing goes until you confirm", s9, "")]
EXTRA = '''<style>.wait{width:20px;height:20px;border-radius:50%;border:2px dashed var(--line2);flex:none}.dimb{color:var(--dim)}.plain,.stamp .boxed{padding:4px 10px;margin:0 0 10px;border:2.5px solid transparent}.stamp .boxed{border-color:#2E9E4A}
.lotno{font-family:monospace;font-size:32px;letter-spacing:3px;text-align:center;background:var(--high);border-radius:18px;padding:18px;margin:16px 0}.mid{text-align:center;margin-top:14px}
.need{border:2px solid var(--amber)}.redcard{background:var(--redbg);margin-bottom:12px}.up3{z-index:3}
.swipe{position:relative;overflow:hidden;border-radius:inherit}.slid{background:var(--card);border-radius:20px;margin-left:104px;margin-right:-104px;position:relative}.act{position:absolute;left:0;top:0;bottom:0;width:104px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:5px;font-size:14px;font-weight:600}
.l .slid{margin-left:-104px;margin-right:104px}.l .act{left:auto;right:0}.field.amber,.need{background:var(--amberbg)}.field.amber>span{background:linear-gradient(var(--bg) 52%,var(--amberbg) 52%)}.field.amber .ph0{color:var(--dim)}.use{background:var(--ink)}.use .act{color:var(--on)}.bin{background:#C62828}.bin .act{color:#fff}.redbtn{background:#C62828;color:#fff}
.foot{position:absolute;left:0;right:0;bottom:0;padding:14px 16px 26px;background:linear-gradient(transparent,var(--bg) 30%)}.foot .btn{height:54px;border-radius:27px;margin:0}
.dlg{position:absolute;left:16px;right:16px;top:262px;background:var(--high);border-radius:28px;padding:24px;z-index:4}.dlg .ct{margin:12px 0 10px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph {c}">{status}{p}</div></div>' for t, s, p, c in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: scanning, swiping and discarding</h2><p>The medicines, dates and counts are made up, apart from the Pepcid.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + top + '<div class="sheet">' + body + "</div>")
