"""Draws history-mockup.png: a page with everything that was used, and the question when it's sooner than the box says.

    python3 docs/design/mock_history.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/history-mockup.png
"""
import os

from mock import *
from mock_groups import CSS2 as GROUPS, PENS
from mock_swipe import EXTRA
from mock_stats import CSS4, POD

RED = lambda s=44: pack("#B3261E", "#F6D5D2", "box", s)
BLUE = lambda s=44: pack("#1F4E9E", "#CFDDF5", "box", s)
AMBER = "#F2B84B"

dock = '<div class="dockrow"><div class="dock d4">' + "".join(f'<div class="{"on" if i == 1 else ""}">{ic(n, 26 if i == 1 else 24, "var(--ink)" if i == 1 else "var(--dim)")}</div>' for i, n in enumerate(["medication", "history", "insights", "settings"])) + f'</div><div class="dockbtn">{ic("qr_code_scanner", 26, "var(--ink)")}</div></div>'
title = lambda on: '<h1 style="padding-top:26px;margin-bottom:12px">History</h1><div class="chips" style="margin:0 0 6px">' + "".join(f'<div class="chip {"on" if i == on else ""}">{t}</div>' for i, t in enumerate(["All", "Pain Relief", "Night Cold", "Pods"])) + "</div>"
day = lambda t: f'<div class="day">{t}</div>'
one = lambda pic, name, what, time, tag="": f'<div class="row">{pic}<div class="grow"><div class="b">{name}</div><div class="s">{what}</div>{tag}</div><div class="tm">{time}</div></div>'
early = f'<div class="early">{ic("schedule", 15, AMBER)}2 h sooner than 6 hours</div>'

page = lambda on=0: title(on) + day("Today · 3") + tiles([one(RED(), "Pain Relief 500 mg", "2 tablets", "09:10"), one(POD(44), "Example Pod", "1 pod", "08:05"), one(RED(), "Pain Relief 500 mg", "2 tablets", "02:40")]) + \
    day("Yesterday · 3") + tiles([one(BLUE(), "Night Cold", "30 mL", "22:15"), one(RED(), "Pain Relief 500 mg", "1 tablet", "17:30", early), one(RED(), "Pain Relief 500 mg", "2 tablets", "13:30")]) + \
    day("2026-12-31 · 1") + tiles([one(PENS(44), "Example Pen", "1 pen", "07:45")])
s1 = page() + dock

entry = tiles([row(ic("schedule"), "Correct the time", "Today, 09:10"), row(ic("inventory_2"), "From the box that expires 2028-03-31", "Lot K2207"), row(ic("undo"), "Take it back", "It wasn't used: the 2 tablets go back to the count")]).replace('"tiles"', '"tiles up"')
s2 = page() + f'<div class="dim"></div><div class="sheet0" style="background:#242424;z-index:6"><div class="grab"></div><div class="found" style="margin-bottom:14px">{RED(56)}<div class="grow"><div class="b" style="font-weight:600">Pain Relief 500 mg</div><div class="s">2 tablets used</div></div></div>{entry}</div>'

s3 = f'''<div class="cam"><div class="lab"><b>Directions</b><br>Adults: take 1 to 2 tablets<br><mark>every 4 to 6 hours</mark> as needed.<br>Do not take more than<br><mark>8 tablets in 24 hours.</mark></div></div>
<div class="sheet0" style="background:#1F1F1F"><div class="found" style="align-items:flex-start;margin-bottom:12px">{ic("help_outline", 26, AMBER)}<div class="grow"><div class="b" style="font-weight:600;font-size:18px">How far apart?</div><div class="s">The box says “every 4 to 6 hours”. MedicRx asks you when one is sooner than the time you pick.</div></div></div>
<div class="three"><div class="pk">4 hours</div><div class="pk on">{ic("check", 18, "currentColor")}6 hours</div><div class="pk">Other</div></div>
<div class="keep" style="margin:10px 0 14px">{ic("calendar_month", 24)}<div class="grow"><div class="b">8 tablets in 24 hours</div><div class="s">Also read from the box</div></div>{switch()}</div>
<div class="two">{btn("Don't ask me", "soft")}{btn("That's right")}</div></div>'''

s4 = f'''<div class="bar">{ic("arrow_back", 26, "var(--ink)")}</div><div class="found" style="margin:14px 8px 16px">{RED(60)}<div class="grow"><div style="font-size:22px;font-weight:600">Pain Relief 500 mg</div><div class="s">Acetaminophen 500 mg</div></div></div>''' + \
    tiles([row(ic("event"), "Expires 2028-03-31", "In 15 months"), row(ic("inventory_2"), "Low at 10 tablets", "Tells you once, when it gets there"), row(ic("timer"), "At least 6 hours apart", "From the box, checked by you · tap to change"), row(ic("calendar_month"), "At most 8 tablets in 24 hours", "7 in the last 24 hours")]) + \
    f'<div class="day">History</div>' + tiles([one(ic("remove_circle"), "Used 2", "Today", "09:10"), one(ic("remove_circle"), "Used 2", "Today", "02:40"), row(ic("history"), "Show all in History", "31 times")])


def ask(icon, head, text, facts, keep="Cancel", go="Use anyway"):
    return f'<div class="dim"></div>{page()}<div class="dlg" style="top:150px"><div style="text-align:center">{ic(icon, 30, AMBER)}</div><div class="ct" style="text-align:center;margin:10px 0 12px">{head}</div><div class="b">{text}</div>{facts}<div class="two" style="margin-top:18px">{btn(keep)}{btn(go, "soft")}</div></div>'


line = lambda a, b: f'<div class="ln"><span>{a}</span><b>{b}</b></div>'
s5 = ask("schedule", "Only 4 hours since the last one", "The box says at least 6 hours apart, as you checked when you added it.", '<div class="keep" style="display:block">' + line("Last used", "2 tablets, 09:10") + line("Now", "13:10") + line("6 hours apart from", "15:10") + "</div>")
s6 = ask("error", "This also has acetaminophen", "You used another medicine with the same ingredient 2 hours ago. Together they count towards the same limit: ask a pharmacist if you're not sure.", '<div class="keep" style="display:block">' + line("Night Cold", "30 mL, 11:10") + line("Pain Relief 500 mg", "now, 13:10") + "</div>")

PAGES = [("1  History", "Everything you used, newest first. Pick one medicine with the chips", s1), ("2  Tap one", "Correct the time, or take it back", s2), ("3  Read from the box", "You pick. Nothing is set unless you say so", s3),
         ("4  On the medicine's page", "Change it or turn it off any time", s4), ("5  Too soon", "Cancel notes nothing. Use anyway notes it, marked in History", s5), ("6  Same ingredient", "My addition: another box with the same thing in it", s6)]
CSS5 = '''<style>.day{font-size:14px;color:var(--dim);font-weight:600;margin:16px 8px 8px}.tm{font-size:15px;font-weight:600}.early{display:flex;align-items:center;gap:5px;font-size:12.5px;color:#F2B84B;margin-top:3px}.dock.d4>div{width:60px}
.cam{position:absolute;inset:0;background:#33373b;padding:130px 34px}.lab{background:#f6f4ee;color:#222;border-radius:10px;padding:20px 18px;font-size:17px;line-height:1.5}.lab mark{background:#bfe8c6;color:#111;border-radius:4px;outline:2px solid #2faa4f}
.three{display:grid;grid-template-columns:1fr 1fr 1fr;gap:4px}.pk{background:#383838;border-radius:10px;padding:13px 0;text-align:center;font-size:15px;font-weight:600;display:flex;justify-content:center;gap:5px;align-items:center}.pk.on{background:#e3e3e3;color:#1b1b1b;border-radius:24px}
.ln{display:flex;justify-content:space-between;font-size:15px;padding:5px 0}.ln span{color:var(--dim)}.bar{padding:26px 8px 0}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: History, and a question when it\'s too soon</h2><p>Made-up medicines and numbers.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + GROUPS + CSS4 + CSS5 + top + '<div class="sheet">' + body + "</div>")
