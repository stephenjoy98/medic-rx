"""Draws docs/design/lot-edit-mockup.png: tapping the lot the camera read, to correct it.

    python3 docs/design/mock_lot.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/lot-edit-mockup.png
"""
import os

from mock import *
from mock_swipe import EXTRA as SWIPE, FRAME, STEP, buttons, camera, done, found, wait

# A made-up box end with a stamp of separate dots, whose 9 and 0 are easily taken for S and O.
BOX = '''<div class="boxend"><div class="purple"></div><div class="words"><span>LOT:</span><span>EXP:</span></div><div class="dots"><div>497090</div><div>2028-JA</div></div></div>'''
CARET = '<i class="caret"></i>'


def ask(value, sub, buttons, tone="", icon="edit"):
    return f'''<div class="ct">Is this the lot number?</div><div class="s">{sub}</div><div class="lotno edit {tone}"><span></span><b>{value}</b>{ic(icon, 22, "var(--dim)")}</div>{buttons}'''


keys = "".join('<div class="kr">' + "".join(f'<div class="k">{k}</div>' for k in r) + "</div>" for r in ("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM-"))
keyboard = f'<div class="keys">{keys}</div>'
SAYS = "Next to LOT on the box. Letters and numbers can look alike: tap it to correct it."
ticked = '<div class="s mid">Ticked off so far: expiry date</div>'
yes = f'<div class="two">{btn("No, it isn’t", "soft")}{btn("Yes, that’s it", "", "check")}</div>'

now = camera(BOX, FRAME, "Hold on, one question", f'''<div class="ct">Is this the lot number?</div><div class="s">The box says “LOT: 4970SO”. LOT, L and BATCH can all mean the lot.</div>
<div class="lotno">4970SO</div>{yes}{ticked}''', STEP)
one = camera(BOX, FRAME, "Hold on, one question", ask("4970SO", SAYS, yes + ticked), STEP)
two = camera(BOX, "left:44px;top:128px;width:324px;height:190px", "", ask(f"497090{CARET}", "Type it as it is on the box.", f'<div class="two">{btn("Cancel", "soft")}{btn("Use this", "", "check")}</div>', "on", "close") + keyboard, STEP).replace('class="cam"', 'class="cam high"')
three = camera(BOX, FRAME, "Now the side that says how many", '<div class="ct">2 things left</div>' + found(("31 January 2028", "Printed as “2028-JA”", done()), None, None, ("Lot 497090", "You typed it in", done())) + buttons("Type it in"), STEP)

PAGES = [("Now", "A wrong lot can only be refused", now), ("1  Tap the card", "A pencil shows that it can be changed", one),
         ("2  Correct it", "The keyboard opens, the box stays in view above it", two), ("3  Use this", "Your lot is taken as typed", three)]
EXTRA = SWIPE + '''<style>.boxend{position:absolute;left:0;right:0;top:232px;height:176px;background:#EDE6EA;color:#333}.high .boxend{top:142px}.purple{height:44px;background:#4B2A7B}
.words{position:absolute;left:60px;top:70px;display:flex;flex-direction:column;gap:20px;font-size:15px;color:#666}.dots{position:absolute;left:140px;top:62px;font:700 30px/33px monospace;letter-spacing:3px;color:#222;-webkit-mask:radial-gradient(circle,#000 56%,transparent 62%) 0 0/3.6px 3.6px}
.lotno.edit{display:flex;align-items:center;justify-content:space-between;padding:18px 16px}.lotno.edit>span{width:22px}.lotno.edit b{font-weight:400;display:flex;align-items:center}.lotno.on{border:2px solid var(--ink);padding:16px 14px}.caret{width:2px;height:34px;background:var(--ink);margin-left:3px}
.keys{margin:18px -20px -30px;padding:10px 6px 40px;background:var(--bg)}.kr{display:flex;justify-content:center;gap:5px;margin-bottom:9px}.k{width:35px;height:42px;border-radius:7px;background:var(--high);display:flex;align-items:center;justify-content:center;font-size:18px}
.hint:empty{display:none}.sheet{grid-template-columns:repeat(4,412px)!important}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>Correcting the lot</h2><p>Tap the number to change it before it is used.</p></div></div><div class="sheet">' + body + "</div>")
