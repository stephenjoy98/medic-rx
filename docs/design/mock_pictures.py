"""Draws the page of product-picture-mockup.png (choosing a package's picture: photo, Google Images, or a drawn icon in a colour).

    python3 docs/design/mock_pictures.py <the round SVGs>
    NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/product-picture-mockup.png
"""
import os

from mock import *

# Twelve kinds, drawn on 52 x 52 in one colour (C) with white and a darker shade (D).
KINDS = {
    "Box": '<rect x="7" y="15" width="38" height="28" rx="3" fill="C"/><path d="M7 18l5-7h28l5 7z" fill="D"/><rect x="12" y="24" width="20" height="4" rx="2" fill="#fff"/><rect x="12" y="31" width="13" height="3" rx="1.5" fill="#fff" opacity=".7"/>',
    "Pill bottle": '<rect x="16" y="6" width="20" height="9" rx="2.5" fill="D"/><rect x="13" y="15" width="26" height="31" rx="5" fill="C"/><rect x="13" y="22" width="26" height="15" fill="#fff" opacity=".94"/><path d="M17 27h14M17 32h9" stroke="C" stroke-width="2.4"/>',
    "Pill strip": '<rect x="9" y="6" width="34" height="40" rx="5" fill="D" opacity=".35"/>' + "".join(f'<circle cx="{x}" cy="{y}" r="5" fill="C"/><circle cx="{x - 1.4}" cy="{y - 1.6}" r="1.3" fill="#fff" opacity=".8"/>' for x in (19, 33) for y in (14, 26, 38)),
    "Capsule": '<g transform="rotate(45 26 26)"><rect x="17" y="5" width="18" height="42" rx="9" fill="C"/><path d="M17 26h18v12a9 9 0 0 1-18 0z" fill="#fff" stroke="C" stroke-width="2"/></g>',
    "Tablet": '<circle cx="26" cy="26" r="18" fill="D"/><circle cx="26" cy="24" r="18" fill="C"/><path d="M14 34L38 14" stroke="#fff" stroke-width="2.6" stroke-linecap="round" opacity=".85"/>',
    "Small bottle": '<rect x="19" y="8" width="14" height="6" rx="1.5" fill="D"/><rect x="21" y="14" width="10" height="4" fill="#BFC4C8"/><rect x="15" y="18" width="22" height="27" rx="4" fill="C" opacity=".3"/><path d="M15 27h22v14a4 4 0 0 1-4 4H19a4 4 0 0 1-4-4z" fill="C"/><rect x="18" y="30" width="16" height="8" rx="1" fill="#fff"/>',
    "Insulin pen": '<g transform="rotate(45 26 26)"><rect x="25" y="-3" width="2" height="8" fill="#9AA0A4"/><rect x="22.5" y="4" width="7" height="6" rx="1" fill="#C9CED2"/><rect x="20" y="10" width="12" height="13" fill="C" opacity=".35"/><rect x="24" y="10" width="4" height="13" fill="D"/><rect x="19" y="23" width="14" height="23" rx="2" fill="C"/><rect x="22" y="28" width="8" height="6" rx="1" fill="#fff"/><rect x="21" y="46" width="10" height="7" rx="2" fill="D"/></g>',
    "Syringe": '<g transform="rotate(45 26 26)"><rect x="25.2" y="-3" width="1.6" height="13" fill="#9AA0A4"/><rect x="23" y="8" width="6" height="4" fill="D"/><rect x="20" y="12" width="12" height="26" rx="2" fill="#fff" stroke="C" stroke-width="2"/><rect x="21" y="19" width="10" height="13" fill="C"/><rect x="24.5" y="32" width="3" height="16" fill="D"/><rect x="16" y="37" width="20" height="3" rx="1.5" fill="C"/><rect x="20" y="47" width="12" height="3.5" rx="1.7" fill="D"/></g>',
    "Syrup": '<rect x="20" y="4" width="12" height="7" rx="2" fill="D"/><path d="M21 11h10v5q8 3 8 10v16q0 5-5 5H18q-5 0-5-5V26q0-7 8-10z" fill="C"/><rect x="13" y="27" width="26" height="13" fill="#fff" opacity=".94"/><path d="M26 29q4 5 0 8q-4-3 0-8" fill="C"/>',
    "Drops": '<path d="M22 4h8v9h-8z" fill="D"/><path d="M20 13h12v5H20z" fill="D"/><rect x="15" y="18" width="22" height="28" rx="6" fill="C"/><path d="M26 24c5 6 6 8 6 11a6 6 0 0 1-12 0c0-3 1-5 6-11z" fill="#fff"/>',
    "Tube": '<path d="M12 6h28l-4 32H16z" fill="C"/><rect x="11" y="4" width="30" height="5" rx="1.5" fill="D"/><rect x="19" y="39" width="14" height="8" rx="2" fill="D"/><path d="M19 17h14M20 23h9" stroke="#fff" stroke-width="3" stroke-linecap="round"/>',
    "Inhaler": '<rect x="17" y="4" width="13" height="16" rx="3" fill="#BFC4C8"/><path d="M14 16h19v17h9q3 0 3 3v8q0 3-3 3H20q-6 0-6-6z" fill="C"/><rect x="40" y="33" width="5" height="14" rx="2" fill="D"/><rect x="18" y="23" width="10" height="7" rx="1.5" fill="#fff" opacity=".9"/>',
}
COLOURS = ["#D93A34", "#F26B3A", "#F2A41F", "#E9CB2C", "#8BBF3D", "#2E9E5B", "#17908A", "#27A5D6", "#1F62C4", "#3B3FA6", "#7B4FB0", "#C04BA6", "#EE7FA5", "#8A5A3C", "#5F6B76"]
dark = lambda c: "#" + "".join(f"{int(int(c[i:i + 2], 16) * .68):02X}" for i in (1, 3, 5))


def kind(name, colour, size=52):
    svg = KINDS[name].replace('"C"', f'"{colour}"').replace('"D"', f'"{dark(colour)}"')
    return f'<div class="pic" style="width:{size}px;height:{size}px"><svg width="{size}" height="{size}" viewBox="-3 -3 58 58">{svg}</svg></div>'


BLUE = COLOURS[8]
form = lambda pic: bar("New package", "close", btn("Save", "small")) + f'''<div class="hrow">{pic}<div class="grow">{field("Name", "Pen needles 4 mm", "From the barcode")}</div></div>
<div class="two f">{field("Ingredient", "~None")}{field("Strength", "~Optional")}</div>{field("Expiry date", "31 May 2029", "Read from the box: 2029-05", "event", end=ic("edit", 20))}
<div class="two f">{field("In the package", "100")}{field("Unit", "needles", end=ic("expand_more", 22))}</div>'''
edit = lambda pic: f'<div class="edpic">{pic}<i>{ic("edit", 15, "var(--on)")}</i></div>'
sheet = lambda c: f'<div class="scrim"></div><div class="sheet0"><div class="grab"></div>{c}</div>'

p1 = form(edit(kind("Box", BLUE, 74))) + sheet(f'<div class="ct">Picture of Pen needles 4 mm</div><div class="s" style="margin-bottom:14px">Only for you to tell packages apart in the list</div>' + tiles([
    row(ic("photo_camera"), "Take a photo", "Of your own box", CHEVRON), row(ic("image_search"), "Find on Google Images", "Press and hold a picture to use it", CHEVRON),
    row(ic("photo_library"), "Choose from your photos", "", CHEVRON), row(ic("palette"), "Use an icon", "12 kinds, 15 colours", CHEVRON),
    row(ic("delete"), "Remove the picture", "")]).replace('class="tiles"', 'class="tiles up"'))


def picker(which, colour):
    cells = "".join(f'<div class="cell {"sel" if n == which else ""}">{kind(n, colour, 58)}<span>{n}</span></div>' for n in KINDS)
    dots = "".join(f'<div class="dot {"sel" if c == colour else ""}"><i style="background:{c}">{ic("check", 20, "#fff") if c == colour else ""}</i></div>' for c in COLOURS)
    return bar("Use an icon", "arrow_back", btn("Use it", "small")) + f'''<div class="card prev">{kind(which, colour, 76)}<div><div class="b" style="font-weight:600">Pen needles 4 mm</div><div class="s">{which} · how it looks in your list</div></div></div>
{head("Kind")}<div class="cells">{cells}</div>{head("Colour")}<div class="dots">{dots}</div>'''


fake = [("Box", 9), ("Box", 7), ("Insulin pen", 8), ("Syringe", 6), ("Box", 1), ("Insulin pen", 5)]
results = "".join(f'<div class="res {"held" if i == 1 else ""}"><div>{kind(k, COLOURS[c], 120)}</div><span>Pen needles 4 mm</span><small>example-shop-{i + 1}.com</small></div>' for i, (k, c) in enumerate(fake))
web = lambda extra: bar("Find on Google Images", "arrow_back", ic("open_in_new", 22)) + f'<div class="hintbar">{ic("touch_app", 22, "var(--ink)")}<span>Press and hold the picture you want</span></div><div class="web"><div class="gs">{ic("search", 20, "#555")}<span>Pen needles 4 mm 100</span></div><div class="ress">{results}</div></div>' + extra
crop = web(f'<div class="scrim"></div><div class="sheet0"><div class="grab"></div><div class="ct">Use this picture?</div><div class="s">Pinch and drag to fit it in the square</div><div class="crop">{kind("Box", COLOURS[7], 330).replace("pic", "big")}<b></b></div><div class="two">{btn("Another one", "soft")}{btn("Use it")}</div></div>')

listed = [("Box", 8, "Maximum Strength Pepcid AC", "Famotidine 20 mg", 62, 80, "tablets", "Mar 2028"), ("Insulin pen", 5, "Insulin pens", "3 mL each", 3, 5, "pens", "Jun 2027"),
          ("Pill strip", 0, "Cold and Sinus", "Ibuprofen 200 mg + 1 more", 14, 24, "tablets", "Oct 2027"), ("Syrup", 11, "Cough Syrup DM", "Dextromethorphan 15 mg/5 mL", 160, 250, "mL", "Aug 2027"),
          ("Drops", 7, "Eye drops", "Lubricant", 8, 15, "mL", "Sep 2027"), ("Inhaler", 3, "Inhaler", "100 mcg", 140, 200, "puffs", "Dec 2027")]
end = library([med(kind(k, COLOURS[c]), n, s, a, b, u, date(d)) for k, c, n, s, a, b, u, d in listed], 6).replace("Expired · 1", "Expired").replace("Soon · 1", "Soon").replace("Low · 1", "Low")

PAGES = [("1  Tap the picture", "On the page where you check or edit a package", p1, ""), ("2  Use an icon", "12 kinds, 15 colours, with a preview", picker("Insulin pen", COLOURS[5]), ""),
         ("3  Any kind, any colour", "Every kind takes the colour you pick", picker("Pill strip", COLOURS[0]), ""), ("4  Find on Google Images", "Opens with the product's name already searched", web(""), ""),
         ("5  After you press and hold", "Fit it in the square, then use it", crop, ""), ("6  In your list", "Icons instead of the same grey one everywhere", end, "")]
EXTRA = '''<style>.edpic{position:relative}.edpic i{position:absolute;right:-5px;bottom:-5px;width:28px;height:28px;border-radius:14px;background:var(--ink);display:grid;place-items:center;border:3px solid var(--bg)}
.prev{display:flex;gap:16px;align-items:center}.prev .pic{border-radius:18px}.cells{display:grid;grid-template-columns:repeat(4,1fr);gap:6px}.cell{background:var(--card);border-radius:18px;padding:9px 0 8px;display:flex;flex-direction:column;align-items:center;gap:6px;font-size:12.5px;border:2.5px solid transparent}.cell.sel{border-color:var(--ink);background:var(--sel)}
.dots{display:grid;grid-template-columns:repeat(8,1fr);gap:8px 4px;padding:0 4px}.dot{display:grid;place-items:center;height:44px;border-radius:22px;width:44px;border:2.5px solid transparent}.dot.sel{border-color:var(--ink)}.dot i{width:34px;height:34px;border-radius:17px;display:grid;place-items:center}
.hintbar{display:flex;gap:12px;align-items:center;background:var(--sel);border-radius:18px;padding:13px 18px;margin-bottom:12px;font-size:15px;font-weight:500}.web{background:#fff;border-radius:24px 24px 0 0;color:#222;padding:16px;height:720px}.gs{display:flex;gap:10px;align-items:center;border:1px solid #ccc;border-radius:24px;padding:11px 16px;margin-bottom:16px}
.ress{display:grid;grid-template-columns:1fr 1fr;gap:16px 12px}.res>div{background:#F1F2F4;border-radius:14px;display:grid;place-items:center;height:138px}.res .pic{background:none}.res span{display:block;font-size:13.5px;margin-top:6px}.res small{color:#777;font-size:12px}.held>div{outline:4px solid #1F62C4;outline-offset:2px}
.crop{position:relative;height:330px;width:330px;margin:16px auto 18px;background:#ECECEC;border-radius:28px;overflow:hidden}.crop b{position:absolute;inset:0;border:3px solid var(--ink);border-radius:28px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph {c}">{status}{p}</div></div>' for t, s, p, c in PAGES)
    top = f'<div class="top"><div class="logo">{ic("medication", 40, "#E3E3E3")}</div><div><h2>MedicRx: a picture for each package</h2><p>The search results are made up, as are the medicines and counts.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + top + '<div class="sheet">' + body + "</div>")
