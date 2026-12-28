"""Draws docs/design/suggest-and-codes-mockup.png: scanning every code on a new product, ingredients as a list, suggesting a change.

    python3 docs/design/mock_suggest.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/suggest-and-codes-mockup.png
"""
import os

from mock import CSS, GREEN, bar, btn, camera, field, go, head, ic, pack, row, switch, tiles, upc

EXAMPLE = "036000291452"  # The number textbooks use for UPC-A.
COLD = lambda s=52: pack("#1B4E9B", "#F2C230", "box", s)
OLD = lambda s=52: pack("#E77722", "#F6C9A0", "box", s)
NEW = lambda s=52: pack("#5B2D8E", "#CDB8E6", "box", s)
ok = ic("check_circle", 22, GREEN)
up = lambda rows: tiles(rows).replace('class="tiles"', 'class="tiles up"')

first = camera(f'<div class="boxback" style="top:140px">{upc(EXAMPLE)}</div>', "left:52px;top:196px;width:308px;height:168px", "Point at the barcode on the box",
    f'<div class="found">{COLD(60)}<div class="grow"><div class="b" style="font-weight:600">Cold and sinus caplets</div><div class="s">From UPCitemdb · 40 tablets</div></div>{ic("check_circle", 26, GREEN)}</div>'
    f'<div class="note1"><b style="color:var(--ink)">You’re the first to scan this one.</b><br>The other codes on the box can hold the expiry date, the lot and more. Scan them all and there’s less to type, for you and the next person.</div>'
    f'{btn("Scan the other codes", "wide", "qr_code_scanner")}<div class="two">{btn("Type it in", "soft", "edit_note")}{btn("Skip to the date", "soft")}</div>', "1 of 2 · Barcode")

codes = camera(f'<div class="boxback" style="top:100px">{upc(EXAMPLE, h=74)}</div>', "left:52px;top:168px;width:308px;height:144px", "Turn the box: show every side",
    '<div class="ct">4 codes found</div>' + up([
        row(ic("qr_code_scanner"), "Barcode 0 36000 29145 2", "Which product it is", ok),
        row(ic("qr_code_scanner"), "Data Matrix", "Expiry 30 September 2028 · Lot K23A17", ok),
        row(ic("inventory_2"), "Carton barcode", "The same product, so it’s found by this one too", ok),
        row(ic("language"), "QR code: a website", "example.ca · not opened, nothing to use in it")])
    + f'<div class="two" style="margin-top:14px">{btn("Type it in", "soft", "edit_note")}{btn("Done")}</div>', "All the codes")

ing = lambda n, s, src: row(ic("science"), n, src, f'<span class="val">{s}</span><span style="margin-left:-4px">{ic("close", 20)}</span>')
many = bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{COLD(74)}<div class="grow">{field("Name", "Cold and sinus caplets", "From the barcode")}</div></div>
<div class="head" style="margin-top:4px">Ingredients · 2</div>''' + tiles([
    ing("Ibuprofen", "200 mg", "Health Canada"), ing("Pseudoephedrine hydrochloride", "30 mg", "Health Canada"),
    row(ic("add"), "Add an ingredient", "None for things like needles or test strips")]) + '<div style="height:20px"></div>' + f'''
{field("Expiry date", "30 September 2028", "From the Data Matrix code", "event", end=ic("edit", 20))}
<div class="two f">{field("In the package", "40", "From the barcode")}{field("Unit", "tablets", "", end=ic("expand_more", 22))}</div>
<div class="two f">{field("Left now", "40")}{field("Low at", "10", "Tells you at 10 left")}</div>
{field("DIN", "~8 digits, on the box", "Fills in all the ingredients", "tag")}'''

kinds = bar() + f'''<h1 class="sub1" style="margin-bottom:14px">Suggest a change</h1><div class="card hero" style="gap:14px">{OLD(56)}<div><div class="b">BD Nano Pro 4 mm</div><div class="s">Pen needles · 100 pieces</div></div></div>''' + head("What changed?") + tiles([
    go("edit", "It has a new name", "The company or the brand changed"),
    go("add_photo_alternate", "It looks different", "A new box or label: add a picture"),
    go("autorenew", "There’s a new version", "Replaced by another product, with its own barcode"),
    go("rule", "A detail is wrong", "Ingredients, strength, size or DIN")]) + '''<div class="s" style="margin:14px 18px">Suggestions show as “suggested” until a second person with the same product agrees. Your name isn’t shown.</div>'''

rename = bar("New name", "close", btn("Send", "small")) + f'''<div class="head" style="margin-top:8px">Now in the list</div>''' + tiles([row(OLD(52), "BD Nano Pro 4 mm", "UPC on file")]) + head("What your box says") + f'''
<div class="hrow" style="margin-top:4px">{NEW(74)}<div class="grow">{field("New name", "Embecta Nano Pro 4 mm", "Read from the box, or type it")}</div></div>
<div class="two" style="margin:0 0 14px">{btn("Take a picture", "soft", "photo_camera")}{btn("Pick one", "soft", "add_photo_alternate")}</div>
<div class="card tip">{ic("lock", 24, "var(--ink)")}<div><div class="b">Only the box, please</div><div class="s">Others can see this picture. No pharmacy label, name or address in it.</div></div></div>''' + tiles([
    row(ic("qr_code_scanner"), "The barcode is the same", "Off: scan the new one, and both find this product", switch()),
    row(ic("medication"), "Change my package too", "Its count and history stay", switch())])

told = bar() + f'''<div class="apphead">{OLD(64)}<div><div class="t">BD Nano Pro 4 mm</div><div class="s">Pen needles</div></div></div>
<div class="card" style="outline:2px solid var(--line2);outline-offset:-2px"><div style="display:flex;gap:14px;align-items:center">{NEW(56)}<div class="grow"><div class="b" style="font-weight:600">Now called Embecta Nano Pro 4 mm</div><div class="s">New name and box · 3 people agree</div></div></div>
<div class="two" style="margin-top:14px">{btn("Keep the old one", "soft")}{btn("Use the new one")}</div></div>
<div class="card hero"><div class="ring" style="background:conic-gradient(var(--ink) 62%,var(--track) 0)"><div><b>62</b><span>of 100 left</span></div></div><div class="grow"><div class="b">38 pieces used</div><div class="s" style="margin-bottom:12px">Since 3 November</div>{btn("I used some", "", "remove")}</div></div>''' + tiles([
    row(ic("event"), "Expires 31 May 2029", "In 2 years"),
    go("edit_note", "Suggest a change", "New name, picture or version")]) + '<div class="s" style="margin:14px 18px">Search finds it by either name.</div>'

PAGES = [
    ("1  Nobody has scanned this before", "Only when the list doesn’t have the barcode", first),
    ("2  Every code on the box", "Says what each one held; links are never opened", codes),
    ("3  Ingredients are a list", "One, several or none, each with its strength", many),
    ("4  Suggest a change", "From the package’s page or its menu", kinds),
    ("5  A new name and picture", "Your pen needles as the example", rename),
    ("6  What others with the old one see", "Nothing changes on their phone until they say so", told),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    top = '<div class="top"><div><h2>MedicRx: more codes, more ingredients, and suggesting a change</h2><p>Boxes are drawn stand-ins; codes, dates and counts are made up.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + top + '<div class="sheet">' + body + "</div>")
