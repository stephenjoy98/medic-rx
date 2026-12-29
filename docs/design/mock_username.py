"""Draws docs/design/username-mockup.png: one username for all the apps, and sharing anonymously or with it.

    python3 docs/design/mock_username.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/username-mockup.png
"""
import os

from mock import CSS, GREEN, PEPCID, bar, btn, camera, field, go, group, head, ic, row, switch, tiles, upc

SHARED = "MedicRx list"


def person(name, sub):
    return f'''<div style="text-align:center;padding:14px 0 22px"><div style="width:76px;height:76px;border-radius:38px;background:var(--sel);display:grid;place-items:center;margin:0 auto 12px">{ic("person", 40, "var(--ink)")}</div>
<div style="font-size:25px;font-weight:500">{name}</div><div class="s">{sub}</div></div>'''


rest = '<div style="height:12px"></div>' + tiles([go("backup", "Backup", "Last backup: 09:03")]) + '<div style="height:12px"></div>' + tiles([row(ic("logout"), "Sign out", "Your medicines stay on this phone")])
before = bar() + person("Your name", "you@gmail.com") + tiles([go("alternate_email", "Create a username", "One name for all apps by @stephenjoy98")], 0) + rest

ok = f'<div class="s" style="display:flex;align-items:center;gap:6px;padding:0 16px;margin-top:-4px;color:{GREEN}">{ic("check_circle", 18, GREEN)}Nobody has this one</div>'
create = bar("Create a username", "close", btn("Create", "small")) + field("Username", "maplefox", "", "alternate_email") + ok + \
    '<div class="s" style="padding:10px 16px 4px">3 to 20 letters, digits or _. Capitals make no difference.</div>' + head("Good to know") + tiles([
        row(ic("apps"), "The same in every app", "Sign in with this Google account in another of the apps, and it's there"),
        row(ic("visibility"), "Others only ever see @maplefox", "Not your real name, your email or your picture. Better not to use your own name here."),
        row(ic("visibility_off"), "Shown only where you say so", "Having one changes nothing about what you share")])

mine = bar() + '<h1 class="sub1" style="margin-bottom:4px">@maplefox</h1><div class="s in" style="margin-bottom:14px">Your username in all the apps</div>' + head("When you share something") + \
    f'<div class="card"><div class="b" style="margin-bottom:10px">Share as</div>{group(["Anonymous", "@maplefox"], 0)}<div class="s" style="margin-top:10px">What MedicRx starts with. You can choose each time.</div></div>' + tiles([
        go("list_alt", "Shared as @maplefox", "3 products. Take your name off any of them.")]) + '<div style="height:12px"></div>' + tiles([
        go("edit", "Change it", "Also on what you've shared already"),
        row(ic("delete"), "Delete it", "What you shared stays, as anonymous")])


def share(on, text):
    return f'''<div class="tiles"><div class="tile hi" style="display:block;padding:16px 18px"><div style="display:flex;align-items:center;gap:16px">{ic("group")}<div class="grow"><div class="b">Help others who scan this</div><div class="s">Shares the name, ingredient, strength, size and DIN. Never the date or the count.</div></div>{switch()}</div>
<div style="margin-top:14px">{group(["Anonymous", "@maplefox"], on)}</div><div class="s" style="margin-top:10px">{text}</div></div></div>'''


def form(on, text):
    return bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", SHARED)}</div></div>
{field("Expiry date", "30 September 2028", "Read from the box: 2028 SE", "event", end=ic("edit", 20))}
<div class="two f">{field("In the package", "80", SHARED)}{field("Unit", "tablets", "", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "80")}{field("Low at", "10", "Tells you at 10 left")}</div>
{field("DIN", "02273357", SHARED, "tag")}''' + share(on, text)


scan = camera(f'<div class="boxback">{upc()}</div>', "left:52px;top:236px;width:308px;height:168px", "Point at the barcode on the box",
    f'<div class="found">{PEPCID(60)}<div class="grow"><div class="b" style="font-weight:600">Maximum Strength Pepcid AC</div><div class="s">Famotidine 20 mg · 80 tablets</div></div>{ic("check_circle", 26, GREEN)}</div>'
    f'<div class="note1">From the MedicRx list. 4 people checked it against their box, @maplefox among them.</div>{btn("Next: the rest of the box", "wide")}'
    f'<div class="two">{btn("Type it in", "soft", "edit_note")}{btn("Scan again", "soft", "refresh")}</div>', "1 of 2 · Barcode")

PAGES = [
    ("1  Settings › Account", "A new tile, in every app with sign-in", before),
    ("2  Create a username", "Says at once whether it's free", create),
    ("3  Your username", "Change or delete it whenever you like", mine),
    ("4  Sharing anonymously", "What it starts with", form(0, "Nobody sees that it was you.")),
    ("5  Sharing with your name", "Says what it gives away first", form(1, "Everyone who scans it can see that @maplefox has had this medicine.")),
    ("6  What others see", "Only names of people who chose that", scan),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = '<div class="top"><div><h2>One username for all the apps</h2><p>Shown in MedicRx. Pages 1 to 3 would be the same in every app. The name and the numbers are made up.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + "<style>.hi{outline:2px solid var(--line2);outline-offset:-2px}</style>" + top + '<div class="sheet">' + body + "</div>")
