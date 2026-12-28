"""Draws docs/design/shared-list-mockup.png: Google sign-in, backup and the shared product list, on top of mock.py's parts.

    python3 docs/design/mock_shared.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/shared-list-mockup.png
"""
import os

from mock import CSS, GREEN, PEPCID, bar, btn, camera, field, go, group, head, ic, row, switch, tiles, upc

scan = camera(f'<div class="boxback">{upc()}</div>', "left:52px;top:236px;width:308px;height:168px", "Point at the barcode on the box",
    f'<div class="found">{PEPCID(60)}<div class="grow"><div class="b" style="font-weight:600">Maximum Strength Pepcid AC</div><div class="s">Famotidine 20 mg · 80 tablets</div></div>{ic("check_circle", 26, GREEN)}</div>'
    f'<div class="note1">From the MedicRx list. 4 people checked it against their box.</div>{btn("Next: the expiry date", "wide")}'
    f'<div class="two">{btn("Type it in", "soft", "edit_note")}{btn("Scan again", "soft", "refresh")}</div>', "1 of 2 · Barcode")

SHARED = "MedicRx list"
check = bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", SHARED)}</div></div>
<div class="two f">{field("Ingredient", "Famotidine", SHARED)}{field("Strength", "20 mg", SHARED)}</div>
{field("Expiry date", "30 September 2028", "Read from the box: 2028 SE", "event", end=ic("edit", 20))}
<div class="two f">{field("In the package", "80", SHARED)}{field("Unit", "tablets", "", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "80")}{field("Low at", "10", "Tells you at 10 left")}</div>
{field("DIN", "02273357", SHARED, "tag")}
<div class="two f">{field("UPC", "062600388926")}{field("Lot", "K23A17")}</div>''' + tiles([
    row(ic("group"), "Help others who scan this", "Shares the name, ingredient, strength, size and DIN. Never the date, the count or who you are.", switch())], 0)

fixing = check.replace(field("Name", "Maximum Strength Pepcid AC", SHARED), field("Name", "Pepcid AC Maximum Strength", "You changed this")).replace(
    "Shares the name, ingredient, strength, size and DIN. Never the date, the count or who you are.",
    "Your change to the name is suggested to others. The list takes it once a second person agrees.")

lookup = bar() + '<h1 class="sub1" style="margin-bottom:18px">Scanning and lookup</h1>' + tiles([
    row(ic("travel_explore"), "Look up what's scanned", "Off: nothing about your medicines uses the internet", switch())]) + head("Shared product list") + tiles([
    row(ic("group"), "Help others who scan the same", "When you save, product details you checked go to the MedicRx list. Pictures only when you suggest one. Needs you to be signed in.", switch()),
    row(ic("lock"), "What the list never has", "Expiry dates, lots, counts, notes, pharmacy labels, or who added a product")]) + head("Asked in this order") + tiles([
    row(ic("medication"), "1. Your own packages", "Without the internet"),
    row(ic("storage"), "2. The MedicRx list", "What others checked against their box"),
    row(ic("qr_code_scanner"), "3. UPCitemdb", "Only when the list doesn't have it"),
    row(ic("health_and_safety"), "Health Canada, by DIN", "Ingredient and strength")])

account = bar() + f'''<div style="text-align:center;padding:14px 0 22px"><div style="width:76px;height:76px;border-radius:38px;background:var(--sel);display:grid;place-items:center;margin:0 auto 12px">{ic("person", 40, "var(--ink)")}</div>
<div style="font-size:25px;font-weight:500">Not signed in</div><div class="s">Everything stays on this phone</div></div>''' + tiles([go("backup", "Backup", "Sign in to back up")]) + '<div style="height:12px"></div>' + tiles([
    row(ic("person"), "Sign in with Google", "To back up your medicines and add to the shared list")])

line = lambda t, s, e: f'<div style="display:flex;align-items:center;gap:14px;padding:7px 0"><div class="grow"><div class="b">{t}</div><div class="s">{s}</div></div>{e}</div>'
rule = '<div style="height:1px;background:var(--line);margin:12px 0"></div>'
dot = lambda c, t, v: f'<div style="display:flex;align-items:center;gap:10px;padding:3px 0;font-size:14.5px"><i style="width:9px;height:9px;border-radius:5px;background:{c}"></i><span class="grow">{t}</span><span class="s">{v}</span></div>'
meter = lambda *p: '<div style="height:9px;border-radius:5px;background:var(--track);display:flex;overflow:hidden;margin:8px 0">' + "".join(f'<i style="width:{w}%;background:{c}"></i>' for w, c in p) + "</div>"
backup = bar() + f'''<h1 class="sub1" style="margin-bottom:10px">Backup</h1><div class="s in">Backing up to you@gmail.com. Only you can see your backup.</div>
<div class="card"><div class="b" style="font-weight:600">Backup</div><div class="s" style="margin-bottom:12px">Last backup: 09:03 · 7 packages</div><div style="display:flex;gap:8px">{btn("Back up now", "small")}{btn("Restore…", "small soft")}</div>{rule}
{line("Back up automatically", "Once a day when online", switch())}<div class="s" style="font-weight:600;margin:8px 0">Frequency</div>{group(["6 hours", "12 hours", "Daily", "Weekly"], 2)}{rule}
{line("Back up pictures", "Pictures of your packages too", switch())}{line("Only on Wi-Fi", "Pictures wait for Wi-Fi", switch())}</div>
<div class="card"><div class="b" style="font-weight:600">Storage</div><div class="s" style="margin-top:6px">In the cloud</div>{meter((2, "#43A047"))}{dot("#43A047", "Backup", "0.9 MB")}<div class="s">Of the free 1 GB.</div></div>'''

PAGES = [
    ("1  Someone scanned it before", "The shared list is asked first, so it's there at once", scan),
    ("2  Still checked before saving", "The new tile at the bottom is a switch, remembered", check),
    ("3  You corrected something", "One person can't change it for everybody", fixing),
    ("4  Settings › Scanning and lookup", "What's shared, what never is, who's asked", lookup),
    ("5  Account, signed out", "The page all your apps share", account),
    ("6  Settings › Account › Backup", "The page all your apps share, with a pictures switch", backup),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = '<div class="top"><div><h2>MedicRx: sign-in, backup and the shared list</h2><p>For 0.2.0 (5 and 6) and 0.3.0 (1 to 4). Counts and dates are made up.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + "<style>.hi{outline:2px solid var(--line2);outline-offset:-2px}</style>" + top + '<div class="sheet">' + body + "</div>")
