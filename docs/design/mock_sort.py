"""Draws docs/design/sort-mockup.png: choosing the order of the list.

    python3 docs/design/mock_sort.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/sort-mockup.png
"""
import os

from mock import *
from mock_pills import cet, gone, pep, syrup

OLD = '<div class="line in"><span class="s">Soonest expiry first</span></div>'
KINDS = [("event", "Expiry date", "Soonest first", "Latest first"), ("sort_by_alpha", "Name", "A to Z", "Z to A"), ("history", "Date added", "Newest first", "Oldest first")]


def listed(meds, says):
    page = library(meds, 4)
    assert OLD in page
    return page.replace(OLD, f'<div class="sortby">{ic("sort", 20, "var(--ink)")}<span>{says}</span>{ic("expand_more", 20)}</div>')


def sheet(on, way):
    """The menu: the picked order says which way round it goes, and a tap on it reverses it."""
    out = ""
    for i, (icon, name, *ways) in enumerate(KINDS):
        end = f'<span>{ways[way]}</span>{ic("arrow_downward" if way else "arrow_upward", 22, "currentColor")}' if i == on else ""
        out += f'<div class="ord {"on" if i == on else ""}">{ic(icon, 24, "currentColor")}<div class="b grow">{name}</div>{end}</div>'
    return f'<div class="scrim up3"></div><div class="sheet0 up3"><div class="grab"></div><div class="ct">Sort by</div><div class="s" style="margin-bottom:12px">Tap the selected one again to reverse it</div>{out}</div>'


expiry = [gone, cet, syrup, pep]
name = [gone, cet, syrup, pep]
PAGES = [
    ("1  Tap the line above the cards", "It says how the list is sorted now", listed(expiry, "Soonest expiry first") + sheet(0, 0)),
    ("2  Tap Name", "A to Z. The list changes behind the menu", listed(name, "Name, A to Z") + sheet(1, 0)),
    ("3  Tap Name again", "Z to A. One more tap goes back to A to Z", listed(name[::-1], "Name, Z to A") + sheet(1, 1)),
    ("4  Close the menu", "Swipe it down or tap beside it", listed(name[::-1], "Name, Z to A")),
]
EXTRA = '''<style>body{width:1880px}.sheet{grid-template-columns:repeat(4,412px)!important}.ph{height:760px!important;min-height:0!important}.up3{z-index:3}.sortby{display:inline-flex;align-items:center;gap:8px;font-size:14px;font-weight:600;padding:8px 12px 8px 14px;margin:2px 0 6px}
.sheet0 .ct{margin-bottom:2px}.ord{display:flex;gap:14px;align-items:center;height:58px;padding:0 18px;background:var(--high);border-radius:6px;margin-top:3px;color:var(--dim);font-size:14px;font-weight:600}.ord .b{color:var(--ink)}.ord:nth-of-type(4){border-radius:20px 20px 6px 6px}.ord:last-child{border-radius:6px 6px 20px 20px}.ord.on{background:var(--ink);color:var(--on);border-radius:29px!important}.ord.on .b{color:var(--on)}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>Sorting the list</h2><p>The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
