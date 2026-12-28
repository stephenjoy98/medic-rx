"""Draws docs/design/expiry-picker-mockup.png: picking an expiry date year first, then the month, then the day or none.

    python3 docs/design/mock_expiry.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/expiry-picker-mockup.png
"""
import os

from mock import CSS, PEPCID, bar, btn, field, head, ic, row, tiles

DIN = '<div class="mini">Look up</div>'
MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split()


def page(expiry):
    return bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", "Health Canada")}</div></div>
{head("Ingredients · 1")}''' + tiles([row(ic("science"), "Famotidine", "Health Canada", f'<span class="val">20 mg</span>{ic("close", 20)}'), row(ic("add"), "Add an ingredient")]) + f'''<div style="height:18px"></div>
{expiry}<div class="two f">{field("In the package", "80")}{field("Unit", "tablets", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "80")}{field("Low at", "10", "Tells you at 10 left")}</div>
{field("DIN", "02273357", "Health Canada’s number: fills in all the ingredients", "tag", end=DIN)}'''


NEEDED = field("Expiry date", "~Pick the date on the box", "Needed to save. It’s never filled in with a guess.", "event", "amber", end=ic("edit", 20))


def steps(year, month, day, on):
    """What's picked so far; a tap on a part goes back to it."""
    return '<div class="steps">' + "".join(f'<div class="{"on" if i == on else "got" if v[:1] != "~" else ""}"><small>{l}</small>{v.lstrip("~")}</div>' for i, (l, v) in enumerate([("Year", year), ("Month", month), ("Day", day)])) + "</div>"


def grid(items, cols, picked=None, faint=()):
    return f'<div class="g g{cols}">' + "".join(f'<div class="{"pick" if x == picked else ""} {"faint" if x in faint else ""}">{x}</div>' for x in items) + "</div>"


def dialog(top, body, foot):
    return f'<div class="scrim"></div><div class="dlg"><div class="dt">Expiry date</div>{top}{body}<div class="foot">{foot}</div></div>'


def foot(ok=None):
    return '<div class="txt">Cancel</div>' + ("" if ok is None else f'<div class="txt {"" if ok else "off"}">OK</div>')


year = dialog(steps("~–", "~–", "~–", 0), grid(range(2026, 2038), 3), foot())
month = dialog(steps("2028", "~–", "~–", 1), grid(MONTHS, 3), foot())
WEEK = '<div class="g g7 wk">' + "".join(f"<div>{d}</div>" for d in "SMTWTFS") + "</div>"
# 1 September 2028 is a Friday.
days = WEEK + grid([" "] * 5 + list(range(1, 31)), 7)
NO_DAY = f'<div class="noday">{ic("event_busy", 20, "currentColor")}No day on the box</div>'
day = dialog(steps("2028", "Sep", "~–", 2), days + NO_DAY, foot(False))
DONE = field("Expiry date", "September 2028", "No day on the box, so it’s good to the end of the month", "event", end=ic("edit", 20))


def clock():
    import math
    n = ""
    for ring, r in ((range(0, 12), 98), (range(12, 24), 66)):
        for i, h in enumerate(ring):
            a = math.radians(i * 30 - 90)
            n += f'<text x="{128 + r * math.cos(a):.1f}" y="{128 + r * math.sin(a) + 5:.1f}" class="{"sel" if h == 9 else ""}">{h}</text>'
    return f'<div class="tm"><b class="on">09</b><i>:</i><b>00</b></div><svg class="clk" viewBox="0 0 256 256" width="256" height="256"><circle cx="128" cy="128" r="128" class="face"/><line x1="128" y1="128" x2="30" y2="128"/><circle cx="128" cy="128" r="4" class="ink"/><circle cx="30" cy="128" r="23" class="ink"/>{n}</svg>'


STYLE = '''<style>
.ph{position:relative;overflow:hidden}.scrim{border-radius:inherit}
.dlg{position:absolute;z-index:3;left:14px;right:14px;top:150px;background:var(--card);border-radius:28px;padding:22px 20px 14px}
.ph.dark .dlg,.ph:not(.light) .dlg{background:#2a2a2c}
.dt{font-size:22px;font-weight:600;color:var(--ink);margin-bottom:14px}
.steps{display:flex;gap:3px;margin-bottom:14px}.steps div{flex:1;text-align:center;background:var(--bg);color:var(--dim);border-radius:6px;padding:7px 0 8px;font-size:18px;font-weight:600}
.steps div:first-child{border-radius:18px 6px 6px 18px}.steps div:last-child{border-radius:6px 18px 18px 6px}.steps small{display:block;font-size:11px;font-weight:500;opacity:.8}
.steps .got{color:var(--ink)}.steps .on{background:var(--ink);color:var(--card)}.ph:not(.light) .steps .on{color:#1c1c1e}
.g{display:grid;gap:6px}.g3{grid-template-columns:repeat(3,1fr)}.g7{grid-template-columns:repeat(7,1fr);gap:0}
.g div{color:var(--ink);text-align:center;font-size:16px;height:48px;line-height:48px;border-radius:16px}.g3 div{background:var(--bg)}
.g7 div{height:40px;line-height:40px}.wk div{color:var(--dim);font-size:12px;height:26px;line-height:26px}
.noday{margin-top:10px;height:50px;border-radius:25px;background:var(--ink);color:var(--card);display:flex;align-items:center;justify-content:center;gap:9px;font-size:15px;font-weight:600}.ph:not(.light) .noday{color:#1c1c1e}
.foot{display:flex;justify-content:flex-end;gap:26px;padding:16px 8px 8px}.txt{color:var(--ink);font-weight:600;font-size:14px}.txt.off{opacity:.35}
.tm{display:flex;justify-content:center;align-items:center;gap:9px;margin-bottom:22px}.tm b{font-weight:400;font-size:52px;color:var(--ink);background:#3a3a3c;border-radius:14px;width:96px;text-align:center;line-height:78px}.tm .on{background:#e4e4e6;color:#111}.tm i{font-style:normal;font-size:48px;color:var(--ink)}
.clk{display:block;margin:0 auto}.clk .face{fill:#3a3a3c}.clk line{stroke:var(--ink);stroke-width:2}.clk .ink{fill:var(--ink)}.clk text{fill:var(--ink);font-size:15px;text-anchor:middle}.clk .sel{fill:#111}
</style>'''
UNDER = page(NEEDED)
PAGES = [
    ("1  Year", "Years ahead first; scroll up for past ones", "light", UNDER + year),
    ("2  Month", "Tap a part at the top to change it", "light", UNDER + month),
    ("3  Day, or no day", "The button is for boxes with only a month", "light", UNDER + day),
    ("After “No day on the box”", "Shown as printed; reminders use the last day", "light", page(DONE)),
    ("The day, dark", "", "", UNDER + day),
    ("Time of day, centred", "", "", bar("Reminders") + tiles([row(ic("event_busy"), "Before it expires"), row(ic("schedule"), "Time of day: 09:00")]) + dialog("", clock(), foot(True)).replace("Expiry date", "Time of day").replace(">OK<", ">Save<")),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s or "&nbsp;"}</div><div class="ph {c}">{status}{p}</div></div>' for t, s, c, p in PAGES)
    top = '<div class="top"><div><h2>MedicRx: the expiry date, year first</h2><p>Each tap goes to the next step. Nothing is chosen for you.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + STYLE + top + '<div class="sheet">' + body + "</div>")
