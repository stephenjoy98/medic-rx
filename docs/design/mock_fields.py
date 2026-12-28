"""Draws docs/design/filled-fields-mockup.png: the check page's fields now, and with a background, on top of mock.py's parts.

    python3 docs/design/mock_fields.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/filled-fields-mockup.png
"""
import os

from mock import CSS, PEPCID, bar, btn, field, head, ic, row, tiles

DIN = '<div class="mini">Look up</div>'
page = bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{PEPCID(74)}<div class="grow">{field("Name", "Maximum Strength Pepcid AC", "Health Canada")}</div></div>
{head("Ingredients · 1")}''' + tiles([
    row(ic("science"), "Famotidine", "Health Canada", f'<span class="val">20 mg</span>{ic("close", 20)}'), row(ic("add"), "Add an ingredient")]) + f'''<div style="height:18px"></div>
{field("Expiry date", "~Pick the date on the box", "Needed to save. It’s never filled in with a guess.", "event", "amber", end=ic("edit", 20))}
<div class="two f">{field("In the package", "80")}{field("Unit", "tablets", end=ic("expand_more", 22))}</div>
<div class="two f focus">{field("Left now", "80")}{field("Low at", "10", "Tells you at 10 left")}</div>
{field("DIN", "02273357", "Health Canada’s number: fills in all the ingredients", "tag", end=DIN)}
<div class="two f">{field("UPC", "062600388926")}{field("Lot", "K23A17")}</div>'''

STYLE = '''<style>
.focus .fw:first-child .field{border:2px solid var(--ink)}
.va .field{background:var(--card)}.va .field>span{background:linear-gradient(var(--bg) 50%,var(--card) 50%)}
.vb .field{background:var(--card);border-color:transparent;height:60px;border-radius:18px;padding-top:17px;align-items:center}
.vb .field>span:first-child{top:9px;left:16px;background:none;padding:0}.vb .field{padding-left:16px}.vb .field>svg:nth-child(2){margin-top:-17px}.vb .field>svg:nth-child(2)~.grow{margin-left:0}
.vb .field:has(>svg:nth-child(2))>span:first-child{left:52px}.vb .field>:last-child:not(.grow){margin-top:-17px}
.vb .field.amber{background:var(--amberbg);border-color:transparent}.vb .focus .fw:first-child .field{border-color:var(--ink)}.vb .fw{margin-bottom:11px}
</style>'''
PAGES = [
    ("Now", "Only an outline, on the page’s grey", "light", ""),
    ("A  Outline and background", "The same boxes, filled like the cards", "light", "va"),
    ("B  Filled, no outline (my pick)", "Label inside; an outline only while typing", "light", "vb"),
    ("Now, dark", "", "", ""), ("A, dark", "", "", "va"), ("B, dark", "", "", "vb"),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div class="{v}"><div class="cap">{t}</div><div class="sub">{s or "&nbsp;"}</div><div class="ph {c}">{status}{page}</div></div>' for t, s, c, v in PAGES)
    top = '<div class="top"><div><h2>MedicRx: a background for the text boxes</h2><p>“Left now” is being typed in; the amber box still needs a date.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + STYLE + top + '<div class="sheet">' + body + "</div>")
