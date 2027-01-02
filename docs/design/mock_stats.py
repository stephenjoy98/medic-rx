"""Draws stats-mockup.png: My stats, with an overview, a timeline, how long things last and the lots.

    python3 docs/design/mock_stats.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/stats-mockup.png
"""
import os

from mock import *
from mock_groups import CSS2 as GROUPS, PENS, VIAL
from mock_swipe import EXTRA

# In this order, checked for people who can't tell some colours apart. A product keeps its colour everywhere.
BLUE1, TEAL, GOLD, PINK = "#3987E5", "#199E70", "#C98500", "#D55181"
POD = lambda s=52: pack("#5F6B76", "#E4E9ED", "box", s)
SENSOR = lambda s=52: pack("#2E7D5B", "#BFE3CF", "box", s)

dock3 = '<div class="dockrow"><div class="dock">' + "".join(f'<div class="{"on" if i == 1 else ""}">{ic(n, 26 if i == 1 else 24, "var(--ink)" if i == 1 else "var(--dim)")}</div>' for i, n in enumerate(["medication", "insights", "settings"])) + f'</div><div class="dockbtn">{ic("qr_code_scanner", 26, "var(--ink)")}</div></div>'
TABS = ["Overview", "Timeline", "How long", "Lots"]
title = lambda on: f'<h1 style="padding-top:26px;margin-bottom:12px">My stats</h1><div class="chips" style="margin:0 0 12px">' + "".join(f'<div class="chip {"on" if i == on else ""}">{t}</div>' for i, t in enumerate(TABS)) + "</div>"
dot = lambda c: f'<i class="dot" style="background:{c}"></i>'
box = lambda n, what, sub, c="": f'<div class="st"><div class="n">{n}</div><div class="b">{dot(c) if c else ""}{what}</div><div class="s">{sub}</div></div>'

s1 = title(0) + '<div class="st big"><div class="s">You\'ve counted with MedicRx for</div><div class="n">2 months, 18 days</div><div class="s">Since 2026-10-15</div></div><div class="grid">' + \
    box(22, "pods used", "1 every 3.1 days", BLUE1) + box(7, "sensors used", "1 every 10.5 days", TEAL) + box(6, "vials used", "1 every 13 days", GOLD) + box(9, "pens used", "1 every 8.2 days", PINK) + \
    box(168, "tablets used", "From 3 products") + box(22, "packages added", "From 8 lots") + "</div>" + dock3


def column(x, colour, name, blocks):
    """A product's column; each block is (from, to, label, kind) in days ago, the newest first."""
    out = f'<div class="colh" style="left:{x}px">{dot(colour)}{name}</div>'
    for a, b, text, kind in blocks:
        top, high = 30 + a * 15.4, (b - a) * 15.4 - 2
        style = f"left:{x}px;top:{top:.0f}px;height:{high:.0f}px;"
        out += f'<div class="bl {kind}" style="{style}{"" if kind == "no" else f"background:{colour}"}">{text}</div>'
    return out


def timeline(picked=False):
    marks = "".join(f'<div class="ax" style="top:{30 + d * 15.4:.0f}px"><span>{t}</span></div>' for d, t in [(0, "Now"), (5, "12-27"), (12, "12-20"), (19, "12-13"), (26, "12-06")])
    pods = [(0, 2.1, "Day 3", ""), (2.1, 5.1, "3.0 d", "sel" if picked else ""), (5.1, 8.4, "3.3 d", ""), (8.4, 11.3, "2.9 d", ""), (11.3, 14.9, "3.6 d", ""), (14.9, 20.5, "Nothing<br>noted", "no"), (20.5, 23.7, "3.2 d", ""), (23.7, 26.7, "3.0 d", ""), (26.7, 31, "", "")]
    return marks + column(52, BLUE1, "Pods", pods) + column(133, TEAL, "Sensors", [(0, 4.4, "Day 5<u>in use</u>", ""), (4.4, 14.7, "10.3 d", ""), (14.7, 25.4, "10.7 d", ""), (25.4, 31, "", "")]) + \
        column(214, GOLD, "Vials", [(0, 11.7, "Day 12<u>in use</u>", ""), (11.7, 28.2, "16.5 d", ""), (28.2, 31, "", "")]) + column(295, PINK, "Pens", [(0, 4.8, "Day 5<u>in use</u>", ""), (4.8, 13.5, "8.7 d", ""), (13.5, 19, "Nothing<br>noted", "no"), (19, 27.9, "8.9 d", ""), (27.9, 31, "", "")])


span = f'<div class="spanr"><span class="s">A block is one that you used</span><div class="more" style="font-size:13px;padding:7px 8px 7px 13px;border-radius:16px">Month{ic("expand_more", 18, "currentColor")}</div></div>'
s2 = title(1) + span + f'<div class="tl">{timeline()}</div>' + dock3
facts = row(ic("schedule"), "3.0 days", "2026-12-27, 08:10 to 2026-12-30, 09:05") + "|" + row(ic("tag"), "Lot A1204", "From the box that expires 2028-07-31") + "|" + row(ic("edit"), "Correct the time", "When you started it")
s3 = title(1) + span + f'<div class="tl">{timeline(True)}</div><div class="sheet0" style="background:#242424"><div class="grab"></div><div class="found" style="margin-bottom:14px">{POD(56)}<div class="grow"><div class="b" style="font-weight:600">Example Pod</div><div class="s">1 pod used</div></div></div>{tiles(facts.split("|")).replace(chr(34) + "tiles" + chr(34), chr(34) + "tiles up" + chr(34))}</div>'


def lasts(pic, colour, name, avg, unit, days, top):
    bars = "".join(f'<i style="height:{d / top * 58:.0f}px;background:{colour}"></i>' for d in days)
    return f'<div class="la"><div class="found">{pic}<div class="grow"><div class="b">{name}</div><div class="s">Shortest {min(days)}, longest {max(days)} days</div></div><div class="avg"><b>{avg}</b><span class="s">days each</span></div></div><div class="bars">{bars}</div><div class="bx s"><span>First</span><span>Latest</span></div></div>'


s4 = title(2) + '<div class="s" style="margin:0 16px 12px">From starting one to starting the next. The one in use isn\'t counted yet.</div><div class="las">' + \
    lasts(POD(44), BLUE1, "Pods", 3.1, "", [3.4, 3.0, 2.2, 3.3, 2.7, 2.0, 3.0, 3.1, 3.3, 3.0, 3.4, 3.0, 3.2, 3.6, 2.9, 3.3, 3.0], 4) + lasts(SENSOR(44), TEAL, "Sensors", 10.5, "", [10.6, 11.0, 10.2, 10.6, 10.7, 10.3], 12) + \
    lasts(VIAL(44), GOLD, "Vials", 16.0, "", [8.6, 14.6, 27.6, 12.8, 16.5], 30) + "</div>" + dock3

lot = lambda pic, name, n, sub, avg: f'<div class="row">{pic}<div class="grow"><div class="b">Lot {n}</div><div class="s">{name} · {sub}</div></div><div class="avg"><b>{avg}</b><span class="s">days each</span></div></div>'
s5 = title(3) + '<div class="s" style="margin:0 16px 12px">How long one lasted, by the lot it came from.</div>' + tiles([
    lot(POD(44), "Pods", "A1204", "20 used", "3.1"), lot(SENSOR(44), "Sensors", "D7720", "6 used", "10.6"), lot(VIAL(44), "Vials", "B3318", "4 used", "19.2"),
    lot(VIAL(44), "Vials", "B3321", "1 used", "11.7"), lot(PENS(44), "Pens", "C0456", "5 used", "8.7"), lot(PENS(44), "Pens", "C0981", "3 used", "7.1")]) + dock3

s6 = f'''<div class="dim"></div>{title(0)}<div class="dlg"><div style="text-align:center">{ic("delete", 28, "var(--red)")}</div><div class="ct" style="text-align:center;margin:10px 0 12px">Discard this medication?</div>
<div class="b">Ibuprofen, 8 tablets left, expired 2026-11-30. It leaves your list, and you get no more reminders about it.</div>
<div class="keep">{ic("insights", 24)}<div class="grow"><div class="b">Keep it in My stats</div><div class="s">What you used, with its lot. On this phone and in your backup.</div></div>{switch()}</div>
<div class="two" style="margin-top:18px">{btn("Cancel", "soft")}<div class="btn" style="background:#C62828;color:#fff">Discard</div></div></div>'''

PAGES = [("1  Overview", "A new page in the dock, between Medicines and Settings", s1), ("2  Timeline", "Each block lasts until you used the next one", s2), ("3  Tap a block", "Which lot it was, and a way to correct it", s3),
         ("4  How long they last", "Each bar is one pod, sensor or vial", s4), ("5  By lot", "To see if one lot lasts shorter than others", s5), ("6  Discarding keeps the history", "Now it goes with the package; here you choose", s6)]
CSS4 = '''<style>.grid{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:8px 0}.st{background:var(--card);border-radius:20px;padding:14px 16px}.st .n{font-size:30px;font-weight:600;letter-spacing:-.5px}.st.big{border-radius:24px;padding:18px 20px}.st .b{display:flex;align-items:center;gap:7px;font-size:15px}
.dot{width:10px;height:10px;border-radius:5px;display:inline-block;flex:none}.spanr{display:flex;align-items:center;justify-content:space-between;margin:0 4px 10px 8px}
.tl{position:relative;height:520px;overflow:hidden;background:var(--card);border-radius:24px}.colh{position:absolute;top:8px;font-size:12.5px;font-weight:600;display:flex;gap:5px;align-items:center}.ax{position:absolute;left:0;right:0;border-top:1px solid var(--line)}.ax span{position:absolute;left:10px;top:3px;font-size:11px;color:var(--dim)}
.bl{position:absolute;width:77px;border-radius:7px;font-size:12px;font-weight:600;color:#fff;padding:5px 7px;box-sizing:border-box}.bl u{display:block;text-decoration:none;font-weight:400;font-size:11px}.bl.no{background:repeating-linear-gradient(135deg,#2a2a2a 0 5px,#1f1f1f 5px 10px);color:var(--dim);font-weight:400}.bl.sel{outline:3px solid #fff;outline-offset:-1px;z-index:2}
.las{display:flex;flex-direction:column;gap:8px}.la{background:var(--card);border-radius:22px;padding:14px 16px 10px}.avg{text-align:right}.avg b{display:block;font-size:20px}.bars{display:flex;align-items:flex-end;gap:2px;height:60px;margin-top:12px}.bars i{flex:1;max-width:34px;border-radius:4px 4px 0 0}.bx{display:flex;justify-content:space-between;border-top:1px solid var(--line);padding-top:4px;margin-top:0;font-size:12px}
.dim{position:absolute;inset:0;background:rgba(0,0,0,.6);z-index:5}.dlg{position:absolute;left:16px;right:16px;top:190px;z-index:6;background:#2a2a2a;border-radius:28px;padding:24px 22px}.keep{display:flex;align-items:center;gap:14px;background:#383838;border-radius:20px;padding:13px 16px;margin-top:16px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: My stats</h2><p>Made-up medicines and numbers.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + GROUPS + CSS4 + top + '<div class="sheet">' + body + "</div>")
