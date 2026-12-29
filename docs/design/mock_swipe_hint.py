"""Draws docs/design/swipe-hint-mockup.png: ways to show that a card can be swiped.

    python3 docs/design/mock_swipe_hint.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/swipe-hint-mockup.png
"""
import os

from mock import *
from mock_pills import EXTRA, cet, gone, pep, pulled, syrup

arrow = lambda way: ic(f"keyboard_double_arrow_{way}", 20, "var(--dim)")
marked = lambda card: card.replace('<div class="med">', '<div class="med"><div class="chev">' + arrow("left") + "</div>", 1)
TIP = f'<div class="card tip" style="margin:0 0 10px">{ic("swipe", 24)}<div class="grow"><div class="b">Swipe a card to use some</div><div class="s">To the left or the right</div></div>{ic("close", 20)}</div>'
PAGES = [
    ("A  The card shows it once", "A card slides open and shut by itself, and the tip stays until your first swipe", library([gone, pulled(cet, 104, "medication", "Use", "use"), syrup, pep], 4).replace('<div class="line in">', TIP + '<div class="line in">')),
    ("B  Arrows on every card", "Always there, as in your screenshot", library([marked(c) for c in (gone, cet, syrup, pep)], 4)),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    more = "<style>.sheet{grid-template-columns:repeat(2,412px)!important;justify-content:start}body{width:920px}.sub{min-height:38px}.med{position:relative}.chev{position:absolute;right:14px;top:12px}</style>"
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + more + '<div class="top"><div><h2>Showing that a card can be swiped</h2><p>The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
