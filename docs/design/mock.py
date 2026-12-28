"""Draws the mockup of the medicine app (docs/design/medication-1.0-mockup.png) as HTML in Chromium.

Needs Playwright and the Material Round icons (npm pack @material-design-icons/svg, unpacked). From the repo root:

    python3 docs/design/mock.py <package/round> && node docs/design/mock.js build/mock.html docs/design/medication-1.0-mockup.png

Colours, tiles and the dock follow app-common (AppTheme, SettingsGroup, AppDock); the drawing helpers come from Pulse's mock.py.
The Pepcid's name, UPC, DIN and strength are real (Health Canada, DIN 02273357); every other detail is made up.
"""
import os
import re
import sys

ICONS = sys.argv[1]
RED, AMBER, BLUE, GREEN = "#FF8A80", "#FFC46B", "#8AB8FF", "#7FD18B"  # On the dark theme; the light one overrides them in CSS.


def ic(name, size=24, color="var(--dim)"):
    svg = open(f"{ICONS}/{name}.svg").read()
    body = re.sub(r"^.*?<svg[^>]*>|</svg>.*$", "", svg, flags=re.S)
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24" style="flex:none;fill:{color}">{body}</svg>'


CHEVRON = ic("chevron_right", 22, "var(--line2)")
GAP = '<div style="height:14px"></div>'


def tiles(rows, hi=None):
    return '<div class="tiles">' + "".join(f'<div class="tile {"hi" if i == hi else ""}">{r}</div>' for i, r in enumerate(rows)) + "</div>"


def row(icon, title, sub="", end=""):
    return f'<div class="row">{icon}<div class="grow"><div class="b">{title}</div>' + (f'<div class="s">{sub}</div>' if sub else "") + f"</div>{end}</div>"


def go(icon, title, sub=""):
    return row(ic(icon), title, sub, CHEVRON)


def head(t):
    return f'<div class="head">{t}</div>'


def group(labels, on):
    return '<div class="group">' + "".join(f'<div class="{"on" if i == on else ""}">{l}</div>' for i, l in enumerate(labels)) + "</div>"


def switch(on=True):
    return f'<div class="switch {"on" if on else ""}"><i></i></div>'


def dock(on):
    tabs = "".join(f'<div class="{"on" if i == on else ""}">{ic(n, 26 if i == on else 24, "var(--ink)" if i == on else "var(--dim)")}</div>' for i, n in enumerate(["medication", "settings"]))
    return f'<div class="dockrow"><div class="dock">{tabs}</div><div class="dockbtn">{ic("qr_code_scanner", 26, "var(--ink)")}</div></div>'


def bar(title="", left="arrow_back", end=""):
    return f'<div class="bar">{ic(left, 24, "var(--ink)")}<div class="grow bt">{title}</div>{end}</div>'


def field(label, value, note="", icon="", tone="", w="", end=""):
    n = f'<div class="fn {tone}">{note}</div>' if note else ""
    return f'<div class="fw" style="{w}"><div class="field {tone}"><span>{label}</span>{ic(icon, 22) if icon else ""}<div class="grow {"" if value[:1] != "~" else "ph0"}">{value.lstrip("~")}</div>{end}</div>{n}</div>'


def btn(text, cls="", icon=""):
    return f'<div class="btn {cls}">{ic(icon, 20, "currentColor") if icon else ""}{text}</div>'


def pack(colour, stripe, form="box", size=52):
    """A stand-in for the medicine's picture: a drawn box, bottle or pharmacy vial."""
    shapes = {
        "box": f'<rect x="7" y="13" width="38" height="28" rx="3" fill="{colour}"/><path d="M7 16l5-6h28l5 6z" fill="{stripe}"/><rect x="12" y="22" width="20" height="4" rx="2" fill="#fff"/><rect x="12" y="29" width="13" height="3" rx="1.5" fill="#fff" opacity=".7"/><circle cx="38" cy="33" r="4" fill="#fff" opacity=".85"/>',
        "bottle": f'<rect x="19" y="6" width="14" height="8" rx="2" fill="{stripe}"/><path d="M15 19q0-5 5-5h12q5 0 5 5v23q0 4-4 4H19q-4 0-4-4z" fill="{colour}"/><rect x="15" y="23" width="22" height="14" fill="#fff" opacity=".92"/><rect x="18" y="26" width="13" height="3" rx="1.5" fill="{colour}"/><rect x="18" y="31" width="9" height="2.5" rx="1.2" fill="{colour}" opacity=".6"/>',
        "vial": '<rect x="14" y="6" width="24" height="9" rx="2.5" fill="#F4F4F4"/><rect x="16" y="15" width="20" height="31" rx="4" fill="#E0812E"/><rect x="16" y="21" width="20" height="17" fill="#fff"/><path d="M19 25h12M19 29h14M19 33h8" stroke="#8A8A8A" stroke-width="1.8"/>',
    }
    return f'<div class="pic" style="width:{size}px;height:{size}px"><svg width="{size}" height="{size}" viewBox="0 0 52 52">{shapes[form]}</svg></div>'


PEPCID = lambda s=52: pack("#1F4FA3", "#E4B93B", "box", s)
IBU = lambda s=52: pack("#B3261E", "#F2F2F2", "bottle", s)


def tag(icon, text, tone):
    return f'<div class="tag {tone}">{ic(icon, 16, "currentColor")}{text}</div>'


def med(pic, name, sub, left, size, unit, state):
    share = left / size * 100
    tone = "blue" if "Low" in state else ""
    return (f'<div class="med">{pic}<div class="grow"><div class="b">{name}</div><div class="s">{sub}</div>'
            f'<div class="meter {tone}"><i style="width:{max(share, 3):.0f}%"></i></div><div class="ml"><span class="s"><b>{left}</b> of {size} {unit}</span>{state}</div></div></div>')


date = lambda t: f'<span class="s">{t}</span>'
MEDS = [
    med(pack("", "", "vial"), "Amoxicillin", "500 mg capsules", 4, 21, "capsules", tag("error", "Expired 30 Nov", "red")),
    med(pack("#2E7D5B", "#BFE3CF"), "Cetirizine", "10 mg tablets", 18, 30, "tablets", tag("event_busy", "31 Jan · 34 days", "amber")),
    med(IBU(), "Ibuprofen", "200 mg tablets", 8, 100, "tablets", '<div class="tags"><span class="s">Aug 2027</span>' + tag("inventory_2", "Low", "blue") + "</div>"),
    med(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg", 62, 80, "tablets", date("Mar 2028")),
    med(pack("#D98A1F", "#F8E3BF", "bottle"), "Vitamin D", "1000 IU tablets", 144, 180, "tablets", date("Oct 2028")),
    med(pack("#7B4FB0", "#E7DAF7", "bottle"), "Children's acetaminophen", "32 mg/mL liquid", 70, 100, "mL", date("Nov 2028")),
]
PEP2 = med(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg · unopened", 80, 80, "tablets", date("Sep 2028"))


def library(meds, n):
    return f'''<h1>Medicines</h1><div class="search">{ic("search")}<span>Search name, ingredient or DIN</span></div>
<div class="chips"><div class="chip on">All · {n}</div><div class="chip">{ic("error", 17, "var(--red)")}Expired · 1</div><div class="chip">{ic("event_busy", 17, "var(--amber)")}Soon · 1</div><div class="chip">{ic("inventory_2", 17, "var(--blue)")}Low · 1</div></div>
<div class="line in"><span class="s">Soonest expiry first</span></div>''' + tiles(meds) + dock(0)


def upc(code="062600388926", w=250, h=96):
    """The real UPC-A bars of [code]."""
    left = ["0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"]
    flip = str.maketrans("01", "10")
    bits = "101" + "".join(left[int(c)] for c in code[:6]) + "01010" + "".join(left[int(c)].translate(flip) for c in code[6:]) + "101"
    rects = "".join(f'<rect x="{i}" y="0" width="1.03" height="40"/>' for i, b in enumerate(bits) if b == "1")
    return f'<div class="upc"><svg width="{w}" height="{h}" viewBox="0 0 95 40" preserveAspectRatio="none" fill="#111">{rects}</svg><div>{code[0]}&nbsp; {code[1:6]} &nbsp;{code[6:11]}&nbsp; {code[11]}</div></div>'


def camera(content, frame, hint, sheet, step):
    return f'''<div class="cam"><div class="surface">{content}</div><div class="shade" style="{frame}"><i></i><i></i><i></i><i></i></div>
<div class="camtop">{ic("close", 24, "#fff")}<div class="step">{step}</div>{ic("flashlight_on", 24, "#fff")}</div><div class="hint">{hint}</div></div><div class="sheet0"><div class="grab"></div>{sheet}</div>'''


scan = camera(f'<div class="boxback">{upc()}</div>', "left:52px;top:236px;width:308px;height:168px", "Point at the barcode on the box",
    f'<div class="found">{PEPCID(60)}<div class="grow"><div class="b" style="font-weight:600">Maximum Strength Pepcid AC</div><div class="s">80 tablets · UPC 062600388926</div></div>{ic("check_circle", 26, GREEN)}</div>'
    f'<div class="note1">You have one of these already. This is saved as a second package, with its own expiry date.</div>{btn("Next: the expiry date", "wide", "")}'
    f'<div class="two">{btn("Type it in", "soft", "edit_note")}{btn("Type a DIN", "soft", "tag")}</div>', "1 of 2 · Barcode")

label = '''<div class="flap"><div class="tiny">FILM-COATED TABLETS · COMPRIMÉS PELLICULÉS</div><div class="boxed din">DIN 02273357</div><div class="stamp"><div class="boxed">LOT 7K2041</div><div class="boxed">EXP 2028 SE</div></div></div>'''
text = camera(label, "left:44px;top:206px;width:324px;height:228px", "Now the side with the expiry date",
    '<div class="ct">Read from the box</div>' + tiles([
        row(ic("event"), "30 September 2028", "“EXP 2028 SE”: last day of the month", ic("check_circle", 22, GREEN)),
        row(ic("tag"), "Lot 7K2041", "", ic("check_circle", 22, GREEN)),
        row(ic("health_and_safety"), "DIN 02273357", "Found at Health Canada", ic("check_circle", 22, GREEN))]).replace('class="tiles"', 'class="tiles up"')
    + f'<div class="two" style="margin-top:14px">{btn("Pick the date", "soft")}{btn("Check it")}</div>', "2 of 2 · Expiry date")

save = btn("Save", "small")
check = bar("New package", "close", save) + f'''<div class="card tip">{ic("rule", 24, "var(--ink)")}<div><div class="b">Check it against the box</div><div class="s">Nothing is saved until you tap Save</div></div></div>
<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", "From the barcode")}</div></div>
<div class="two f">{field("Ingredient", "Famotidine", "Health Canada")}{field("Strength", "20 mg", "Health Canada")}</div>
{field("Expiry date", "30 September 2028", "Read from the box: EXP 2028 SE", "event", end=ic("edit", 20))}
<div class="two f">{field("In the package", "80", "From the barcode")}{field("Unit", "tablets", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "80")}{field("Low at", "10", "Tells you at 10 left")}</div>
<div class="two f">{field("DIN", "02273357")}{field("Lot", "7K2041")}</div>
{field("Notes", "~Where it's kept, who it's for…")}'''

rx = camera('<div class="boxback rx"><div class="rxl"><b>YOUR PHARMACY</b><u style="width:70%"></u><u style="width:88%"></u><u style="width:52%"></u></div>' + upc("123456789012", 190, 54).replace("1&nbsp; 23456 &nbsp;78901&nbsp; 2", "Rx") + "</div>",
    "left:44px;top:216px;width:324px;height:206px", "Point at the barcode on the box",
    f'<div class="ct">This is a pharmacy label</div><div class="s" style="margin-bottom:14px">Its barcode is private to you and your pharmacy, so it wasn\'t looked up, saved or sent. The DIN on the same label says what the medicine is.</div>'
    + field("DIN, 8 digits", "0227▏", "", "tag") + f'<div class="two" style="margin-top:14px">{btn("Type it all in", "soft")}{btn("Read the DIN", "", "document_scanner")}</div>', "1 of 2 · Barcode")

manual = bar("New package", "close", btn("Save", "small off")) + f'''<div class="hrow"><div class="addpic">{ic("add_photo_alternate", 28)}</div><div class="grow">{field("Name", "Cough syrup")}</div></div>
<div class="two f">{field("Ingredient", "~Optional")}{field("Strength", "~Optional")}</div>
{field("Expiry date", "~Pick the date on the box", "Needed to save. It's never filled in with a guess.", "event", "amber")}
<div class="two f">{field("In the package", "250")}{field("Unit", "mL", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "250")}{field("Low at", "50")}</div>
{field("DIN", "~8 digits, on the front of the box", "Fills in the name and strength", "tag", end='<div class="mini">Look up</div>')}
<div class="two f">{field("UPC", "~Optional")}{field("Lot", "~Optional")}</div>
{field("Notes", "~Where it's kept, who it's for…")}'''

ring = lambda pct, n, sub: f'<div class="ring" style="background:conic-gradient(var(--ink) {pct}%,var(--track) 0)"><div><b>{n}</b><span>{sub}</span></div></div>'
one = bar("", "arrow_back", ic("edit", 24, "var(--ink)") + '<div style="width:22px"></div>' + ic("more_vert", 24, "var(--ink)")) + f'''<div class="apphead">{PEPCID(64)}<div><div class="t">Maximum Strength Pepcid AC</div><div class="s">Famotidine 20 mg</div></div></div>
<div class="card hero">{ring(77.5, 62, "of 80 left")}<div class="grow"><div class="b">18 tablets used</div><div class="s" style="margin-bottom:14px">Since 2 November</div>{btn("I used some", "", "remove")}<div style="height:8px"></div>{btn("Correct count", "soft")}</div></div>''' + tiles([
    row(ic("event"), "Expires 31 March 2028", "In 15 months"), row(ic("inventory_2"), "Low at 10 tablets", "Tells you once, when it gets there"),
    row(ic("tag"), "DIN 02273357 · Lot 7H1187", "UPC 062600388926")]) + head("Your other package") + tiles([
    row(ic("medication"), "80 of 80 tablets", "Expires 30 September 2028", CHEVRON)]) + head("History") + tiles([
    row(ic("remove_circle"), "Used 2", "Saturday, 26 December"), row(ic("remove_circle"), "Used 1", "Sunday, 20 December")])

under = bar("", "arrow_back", ic("edit", 24, "var(--ink)")) + f'''<div class="apphead">{IBU(64)}<div><div class="t">Ibuprofen</div><div class="s">200 mg tablets</div></div></div>
<div class="card hero">{ring(12, 12, "of 100 left")}<div class="grow"><div class="b">88 tablets used</div><div class="s" style="margin-bottom:14px">Since 3 March</div>{btn("I used some", "", "remove")}</div></div>'''
used = under + f'''<div class="scrim"></div><div class="sheet0 tall0"><div class="grab"></div><div class="ct">How many did you use?</div><div class="s">Ibuprofen · 12 left</div>
<div class="stepper"><div class="round">{ic("remove", 28, "var(--ink)")}</div><div class="num">4<span>tablets</span></div><div class="round">{ic("add", 28, "var(--ink)")}</div></div>
{field("When", "Today, 12:30", "", "schedule", end=ic("expand_more", 22))}
<div class="card tip" style="margin:14px 0 14px;background:var(--high)">{ic("inventory_2", 24, "var(--blue)")}<div><div class="b">8 left after this</div><div class="s">Under your level of 10, so it's marked Low</div></div></div>
<div class="two">{btn("Cancel", "soft")}{btn("Save")}</div></div>'''


def note(icon, title, body, acts, when):
    a = "".join(f"<span>{x}</span>" for x in acts)
    return f'<div class="noti"><div class="nh"><div class="ni">{ic("medication", 15, "#1B1B1B")}</div><span>Medication · {when}</span></div><div class="b" style="font-weight:600">{title}</div><div class="s">{body}</div><div class="na">{a}</div></div>'


noti = '<div class="clock">12:30</div><div class="day">Monday, 28 December</div>' + note("", "Ibuprofen is running low", "8 of 100 tablets left. Time to think about a refill.", ["I have more", "Remind me in a week"], "now") + note(
    "", "Cetirizine expires in 34 days", "31 January 2027 · 18 tablets left", ["Open", "Remind me in a week"], "09:00") + note(
    "", "Amoxicillin has expired", "On 30 November 2026 · 4 capsules left. Pharmacies take back old medicine.", ["It's gone", "Open"], "30 Nov")

settings = "<h1>Settings</h1>" + tiles([go("palette", "Look and feel", "Theme, colours, winter")]) + GAP + tiles([
    go("notifications", "Reminders", "Expiry 60 days before, low stock"), go("qr_code_scanner", "Scanning and lookup", "Barcodes, Health Canada, what's sent")]) + GAP + tiles([
    go("lock", "Permissions", "2 allowed"), go("storage", "Your data", "7 packages, only on this phone")]) + GAP + tiles([
    go("system_update", "Updates", "Version 1.0.0 · up to date"), go("info", "About Medication", "Features, changelog, more apps")]) + dock(1)

remind = bar() + '<h1 class="sub1">Reminders</h1>' + head("Expiry") + tiles([
    row(ic("event_busy"), "Before it expires", "Also marks it Soon in the list", switch()),
    '<div style="padding:14px 16px 16px"><div class="b" style="margin-bottom:12px">How long before</div>' + group(["30 days", "60 days", "90 days"], 1) + "</div>",
    row(ic("error"), "On the day it expires", "", switch())]) + head("Refill") + tiles([
    row(ic("inventory_2"), "When it's running low", "At the level you set on each package", switch()),
    row(ic("tune"), "Usual low level", "For new packages", '<b class="val">10</b>')]) + head("When") + tiles([
    row(ic("schedule"), "Time of day", "Low stock is told as soon as you save", '<b class="val">09:00</b>'),
    row(ic("notifications"), "Sound and pop-ups", "Android's notification settings", ic("open_in_new", 20)),
    row(ic("lock"), "Hide names on the lock screen", "Says only “1 medicine needs a look”", switch())])

PAGES = [("1  Medicines", "Soonest expiry first; expired, soon and low stand out", library(MEDS, 6), ""),
         ("2  Scan the box", "The round button in the dock opens the camera", scan, ""),
         ("3  Read the date", "A UPC doesn't hold the expiry, so the camera reads it", text, ""),
         ("4  Check, then save", "Each field says where it came from", check, ""),
         ("5  Pharmacy label", "Never looked up or sent; asks for the DIN", rx, ""),
         ("6  Type it in", "The expiry stays empty until you pick it", manual, ""),
         ("7  One package", "What's left, what you've used, when it expires", one, ""),
         ("8  I used some", "Counts down, and says when it gets low", used, ""),
         ("9  Notifications", "Pulled down on an unlocked phone", noti, "lock"),
         ("10  Settings", "The same tree as your other apps", settings, ""),
         ("11  Settings › Reminders", "60 days to start with, as in the brief", remind, ""),
         ("12  Light theme", "After saving: the second Pepcid is its own package", library(MEDS[:4] + [PEP2] + MEDS[4:], 7), "light")]

CSS = '''<!doctype html><meta charset="utf-8"><style>
*{box-sizing:border-box}body{margin:0;background:#FAFAFA;font-family:Inter;color:#1C1C1E;width:1420px;padding:44px}
.top{display:flex;gap:18px;align-items:center;margin-bottom:34px}.logo{width:64px;height:64px;border-radius:16px;background:#1C1C1C;display:grid;place-items:center}.top h2{margin:0;font-size:30px}.top p{margin:4px 0 0;color:#6B6B70;font-size:16px}
.sheet{display:grid;grid-template-columns:repeat(3,412px);gap:44px 48px}.cap{font-size:20px;font-weight:600}.sub{color:#6B6B70;font-size:15px;margin:4px 0 14px}
.ph{--bg:#121212;--card:#1E1F20;--high:#282A2C;--sel:#474747;--ink:#E3E3E3;--on:#1B1B1B;--dim:#C4C7C5;--line:#444746;--line2:#8E918F;--track:#333537;--red:#FF8A80;--amber:#FFC46B;--blue:#8AB8FF;--redbg:#4A2320;--amberbg:#43331A;--bluebg:#20344F;--dock:#282A2C;
position:relative;width:412px;height:892px;border-radius:44px;background:var(--bg);color:var(--ink);overflow:hidden;padding:0 12px;font-size:16px}
.light{--bg:#EDEDEF;--card:#fff;--high:#fff;--sel:#E2E2E6;--ink:#1C1C1E;--on:#fff;--dim:#535357;--line:#BBBBBF;--line2:#8A8A8F;--track:#E1E1E5;--red:#B3261E;--amber:#8A5300;--blue:#1F5FBF;--redbg:#FBE3E1;--amberbg:#FCEBCF;--bluebg:#E0EBFB;--dock:#F4F4F6}
.lock{background:linear-gradient(160deg,#25303b,#14181d 60%,#1d1a22)}
.status{position:relative;z-index:3;display:flex;justify-content:space-between;padding:16px 20px 0;font-size:15px;font-weight:500;height:46px}.status span{display:flex;gap:6px}
h1{font-size:34px;font-weight:500;margin:34px 12px 18px}h1.sub1{margin-top:8px;margin-bottom:4px}.grow{flex:1;min-width:0}.bar{display:flex;align-items:center;padding:8px 12px;height:60px}.bt{font-size:22px;font-weight:500;padding-left:18px}
.card{background:var(--card);border-radius:24px;padding:16px 18px;margin-bottom:12px}.hero{display:flex;gap:20px;align-items:center}.tip{display:flex;gap:14px;align-items:center;margin-bottom:18px;padding:13px 18px}
.s{color:var(--dim);font-size:14px;line-height:1.4}.s b{color:var(--ink);font-weight:600}.b{font-size:16px;line-height:1.35}.ct{font-size:21px;font-weight:600;margin-bottom:6px}
.search{display:flex;gap:14px;align-items:center;height:54px;border-radius:27px;background:var(--high);padding:0 18px;color:var(--dim);margin-bottom:12px}
.chips{display:flex;gap:6px;margin-bottom:12px}.chip{display:flex;align-items:center;gap:5px;background:var(--high);border-radius:12px;padding:9px 11px;font-size:14px;font-weight:500;white-space:nowrap}.chip.on{background:var(--sel)}.in{margin:0 14px 8px}
.head{color:var(--dim);font-size:14px;font-weight:600;margin:16px 16px 8px}.tiles{display:flex;flex-direction:column;gap:2px}.tile{background:var(--card);border-radius:4px}.tile:first-child{border-radius:24px 24px 4px 4px}.tile:last-child{border-radius:4px 4px 24px 24px}.tile:only-child{border-radius:24px}.up .tile{background:var(--high)}
.row{display:flex;align-items:center;gap:16px;padding:12px 16px}.val{font-weight:600}.pic{border-radius:14px;background:#ECECEC;flex:none;overflow:hidden}.pic svg{display:block}
.med{display:flex;gap:14px;align-items:center;padding:12px 16px}.ml{display:flex;justify-content:space-between;align-items:center;min-height:26px}.meter{height:5px;border-radius:3px;background:var(--track);margin:8px 0 4px}.meter i{display:block;height:5px;border-radius:3px;background:var(--dim)}.meter.blue i{background:var(--blue)}
.tag{display:flex;align-items:center;gap:5px;font-size:13px;font-weight:600;border-radius:9px;padding:4px 9px 4px 7px}.tag.red{background:var(--redbg);color:var(--red)}.tag.amber{background:var(--amberbg);color:var(--amber)}.tag.blue{background:var(--bluebg);color:var(--blue)}
.dockrow{position:absolute;bottom:22px;left:0;right:0;display:flex;gap:12px;justify-content:center}.dock,.dockbtn{background:var(--dock);height:64px;border-radius:32px;box-shadow:0 6px 18px #0008}.light .dock,.light .dockbtn{box-shadow:0 4px 14px #0003}.dock{display:flex;padding:8px}.dock div{width:80px;margin:0 4px;height:48px;border-radius:24px;display:grid;place-items:center}.dock .on{background:var(--sel)}.dockbtn{width:64px;display:grid;place-items:center}
.group{display:flex;gap:2px}.group div{flex:1;height:44px;background:var(--high);border-radius:8px;display:grid;place-items:center;font-size:15px;font-weight:500}.group div:first-child{border-radius:22px 8px 8px 22px}.group div:last-child{border-radius:8px 22px 22px 8px}.group .on{background:var(--ink);color:var(--on);border-radius:22px!important}
.switch{width:52px;height:32px;border-radius:16px;border:2px solid var(--line2);background:var(--track);position:relative;flex:none}.switch i{position:absolute;left:6px;top:6px;width:16px;height:16px;border-radius:8px;background:var(--line2)}.switch.on{background:var(--ink);border-color:var(--ink)}.switch.on i{left:22px;top:2px;width:24px;height:24px;border-radius:12px;background:var(--on)}
.btn{height:46px;border-radius:23px;padding:0 20px;display:flex;align-items:center;justify-content:center;gap:8px;background:var(--ink);color:var(--on);font-size:15px;font-weight:600;white-space:nowrap}.soft{background:var(--sel);color:var(--ink)}.wide{width:100%;margin-bottom:8px}.small{height:42px;padding:0 24px}.off{background:var(--track);color:var(--line2)}.mini{background:var(--sel);font-size:14px;font-weight:600;border-radius:16px;padding:7px 13px;margin-right:-6px}
.two{display:flex;gap:8px}.two>*{flex:1}.f{gap:12px}.fw{margin-bottom:15px;min-width:0}.field{position:relative;display:flex;align-items:center;gap:12px;height:54px;border:1.3px solid var(--line2);border-radius:14px;padding:0 14px;white-space:nowrap}.field .grow{overflow:hidden;text-overflow:ellipsis}.field>span{position:absolute;top:-9px;left:12px;background:var(--fb,var(--bg));padding:0 5px;font-size:12.5px;color:var(--dim)}.fn{font-size:12.5px;color:var(--dim);margin:4px 14px 0}.ph0{color:var(--line2)}.field.amber{border:2px solid var(--amber)}.field.amber>span,.fn.amber{color:var(--amber)}
.hrow{display:flex;gap:14px;align-items:flex-start;margin-top:10px}.hrow .pic{border-radius:18px}.addpic{width:84px;height:84px;border-radius:18px;border:1.5px dashed var(--line2);display:grid;place-items:center;margin-bottom:14px}
.cam{position:absolute;inset:0 0 auto 0;height:620px;background:#2b2723;overflow:hidden}.surface{position:absolute;inset:0;background:radial-gradient(circle at 40% 30%,#6d5a48,#3b3028 75%)}
.boxback{position:absolute;left:18px;top:180px;width:376px;height:280px;background:linear-gradient(115deg,#24539f,#1b4189);border-radius:8px;transform:rotate(-2deg);display:grid;place-items:center;box-shadow:0 20px 40px #0008}.upc{background:#fff;padding:12px 16px 6px;border-radius:3px;color:#111;font-size:15px;letter-spacing:2.5px;text-align:center}.upc svg{display:block}
.boxback.rx{background:#F6F3EA;align-content:center;gap:14px}.rx .upc{background:none;padding:0}.rxl{width:260px;color:#333;font-size:15px}.rxl u{display:block;height:8px;background:#b9b5aa;border-radius:4px;margin-top:9px}
.flap{position:absolute;left:14px;top:160px;width:384px;height:320px;background:linear-gradient(115deg,#f1f1ee,#d9d8d3);border-radius:8px;transform:rotate(1.2deg);color:#1b1b1b;padding:62px 46px;box-shadow:0 20px 40px #0008}.tiny{font-size:10px;letter-spacing:.4px;margin-bottom:16px;color:#444}.boxed{display:table;border:2.5px solid #2E9E4A;border-radius:7px;padding:4px 10px;margin:0 0 10px 0}.din{font-weight:600;font-size:17px}.stamp{font-family:monospace;font-size:24px;letter-spacing:1px}
.shade{position:absolute;border-radius:26px;box-shadow:0 0 0 900px #0009}.shade i{position:absolute;width:38px;height:38px;border:4px solid #fff}.shade i:nth-child(1){left:-3px;top:-3px;border-right:0;border-bottom:0;border-radius:28px 0 0 0}.shade i:nth-child(2){right:-3px;top:-3px;border-left:0;border-bottom:0;border-radius:0 28px 0 0}.shade i:nth-child(3){left:-3px;bottom:-3px;border-right:0;border-top:0;border-radius:0 0 0 28px}.shade i:nth-child(4){right:-3px;bottom:-3px;border-left:0;border-top:0;border-radius:0 0 28px 0}
.camtop{position:absolute;top:58px;left:24px;right:24px;display:flex;justify-content:space-between;align-items:center;color:#fff}.step{background:#0008;border-radius:16px;padding:7px 14px;font-size:14px;font-weight:500}.hint{position:absolute;top:128px;left:0;right:0;text-align:center;color:#fff;font-size:18px;font-weight:500}
.sheet0{--fb:var(--card);position:absolute;left:0;right:0;bottom:0;background:var(--card);border-radius:36px 36px 0 0;padding:12px 20px 34px;z-index:2}.grab{width:36px;height:4px;border-radius:2px;background:var(--line2);margin:0 auto 18px}.found{display:flex;gap:14px;align-items:center}.note1{background:var(--high);border-radius:16px;padding:12px 16px;font-size:14px;line-height:1.4;color:var(--dim);margin:14px 0}
.scrim{position:absolute;inset:0;background:#000a;z-index:2}.sheet0 .fw{margin:0}.stepper{display:flex;align-items:center;justify-content:space-between;margin:22px 8px 28px}.round{width:64px;height:64px;border-radius:24px;background:var(--sel);display:grid;place-items:center}.num{font-size:64px;font-weight:600;text-align:center;line-height:1}.num span{display:block;font-size:15px;font-weight:400;color:var(--dim);margin-top:6px}
.apphead{display:flex;gap:16px;align-items:center;padding:4px 8px 16px}.t{font-size:23px;font-weight:600;line-height:1.2;margin-bottom:3px}.ring{width:132px;height:132px;border-radius:50%;display:grid;place-items:center;flex:none}.ring>div{width:108px;height:108px;border-radius:50%;background:var(--card);display:flex;flex-direction:column;align-items:center;justify-content:center}.ring b{font-size:36px;font-weight:600;line-height:1.1}.ring span{font-size:13px;color:var(--dim)}
.clock{font-size:46px;font-weight:400;margin:26px 12px 0;line-height:1}.day{margin:8px 14px 28px;color:var(--dim);font-size:16px}.tags{display:flex;gap:9px;align-items:center}.noti{background:#282A2C;border-radius:26px;padding:15px 18px;margin-bottom:8px}.nh{display:flex;align-items:center;gap:9px;font-size:13px;color:var(--dim);margin-bottom:8px}.ni{width:22px;height:22px;border-radius:11px;background:#E3E3E3;display:grid;place-items:center}.na{display:flex;gap:26px;font-size:14px;font-weight:600;margin-top:12px}
</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph {c}">{status}{p}</div></div>' for t, s, p, c in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>Medication 1.0 mockup</h2><p>Name and icon are stand-ins. The Pepcid is your test case; the other medicines, dates and counts are made up.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + top + '<div class="sheet">' + body + "</div>")
