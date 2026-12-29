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
    out = ""
    for i, (icon, name, a, b) in enumerate(KINDS):
        both = "".join(f'<div class="{"on" if way == j else ""}">{ic("check", 18, "currentColor") if way == j else ""}{t}</div>' for j, t in enumerate((a, b)))
        out += f'<div class="opt"><i class="{"on" if i == on else ""}"></i><div class="b grow">{name}</div>{ic(icon)}</div>' + (f'<div class="segs">{both}</div>' if i == on else "")
    return f'<div class="scrim up3"></div><div class="sheet0 up3"><div class="grab"></div><div class="ct">Sort by</div>{out}</div>'


expiry = [gone, cet, syrup, pep]
name, added = [gone, cet, syrup, pep], [pep, syrup, gone, cet]
PAGES = [
    ("1  The list", "The line above the cards is now a button", listed(expiry, "Soonest expiry first")),
    ("2  Tap it", "Pick what to sort by, then which way round", listed(expiry, "Soonest expiry first") + sheet(0, 0)),
    ("3  By name", "A to Z, or Z to A", listed(name[::-1], "Name, Z to A") + sheet(1, 1)),
    ("4  By date added", "The newest package is on top", listed(added, "Newest first")),
]
EXTRA = '''<style>body{width:1880px}.sheet{grid-template-columns:repeat(4,412px)!important}.ph{height:760px!important;min-height:0!important}.up3{z-index:3}.sortby{display:inline-flex;align-items:center;gap:8px;font-size:14px;font-weight:600;padding:8px 12px 8px 14px;margin:2px 0 6px}
.opt{display:flex;gap:16px;align-items:center;min-height:54px}.opt i{width:20px;height:20px;border-radius:50%;border:2px solid var(--dim);flex:none;box-sizing:border-box}.opt i.on{border:6px solid var(--ink)}.sheet0 .ct{margin-bottom:8px}
.segs{display:flex;gap:3px;margin:2px 0 12px}.segs div{flex:1;display:flex;gap:8px;align-items:center;justify-content:center;height:44px;background:var(--high);border-radius:8px;font-size:14px;font-weight:600}.segs .on{background:var(--ink);color:var(--on);border-radius:22px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>Sorting the list</h2><p>The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
