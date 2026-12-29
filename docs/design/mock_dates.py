"""Draws docs/design/date-format-mockup.png: every date as 2028-01-31, or as 2028, January 31st.

    python3 docs/design/mock_dates.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/date-format-mockup.png
"""
import os

from mock import *
from mock_lot import BOX, EXTRA
from mock_swipe import FRAME, STEP, buttons, camera, done, found


def pages(old, soon, a, b, c, long, printed):
    meds = [
        med(pack("", "", "vial"), "Amoxicillin", "500 mg capsules", 4, 21, "capsules", tag("error", f"Expired {old}", "red")),
        med(pack("#2E7D5B", "#BFE3CF"), "Cetirizine", "10 mg tablets", 18, 30, "tablets", tag("event_busy", f"{soon} · 33 days", "amber")),
        med(IBU(), "Ibuprofen", "200 mg tablets", 8, 100, "tablets", f'<div class="tags"><span class="s">{a}</span>' + tag("inventory_2", "Low", "blue") + "</div>"),
        med(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg", 62, 80, "tablets", date(b)),
        med(pack("#D98A1F", "#F8E3BF", "bottle"), "Vitamin D", "1000 IU tablets", 144, 180, "tablets", date(c)),
    ]
    scan = camera(BOX, FRAME, "Now the side that says how many", '<div class="ct">2 things left</div>' + found((long, printed, done()), None, None, ("Lot 497090", "You typed it in", done())) + buttons("Type it in"), STEP)
    return library(meds, 5), scan


PRINTED = "Printed as “2028-JA”"
A = pages("2026-11-30", "2027-01-31", "2027-08-31", "2028-03-31", "2028-10-31", "2028-01-31", PRINTED)
B = pages("2026, Nov 30th", "2027, Jan 31st", "2027, Aug 31st", "2028, Mar 31st", "2028, Oct 31st", "2028, January 31st", PRINTED)
PAGES = [("A  2028-01-31", "The list", A[0]), ("A  2028-01-31", "Scanning a box", A[1]),
         ("B  2028, January 31st", "The list, with the month cut short", B[0]), ("B  2028, January 31st", "Scanning a box, with the whole month", B[1])]

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>How dates are written</h2><p>The same everywhere: lists, scanning, the check page, reminders. The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
