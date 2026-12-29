"""Draws docs/design/date-setting-mockup.png: Settings > Localization > Date format, and the longest format in the list.

    python3 docs/design/mock_date_setting.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/date-setting-mockup.png
"""
import os

from mock import *

FORMATS = ["2028-01-31", "31 January, 2028", "2028, January 31", "Jan 31, 2028", "31 Jan, 2028", "2028, Jan 31"]
go = lambda icon, title, sub, end="": row(ic(icon), title, sub, end)
NEW = '<span class="new">NEW</span>'
settings = '<h1>Settings</h1>' + "".join(f'<div class="gap">{tiles(g)}</div>' for g in (
    [go("account_circle", "Sign in with Google", "Backup, and the shared product list")],
    [go("palette", "Look and feel", "Dark, colours from wallpaper")],
    [go("language", "Localization", "Dates as 2028-01-31", NEW), go("notifications", "Reminders", "Expiry 60 days before, low stock"), go("qr_code_scanner", "Scanning and lookup", "Barcodes, Health Canada, what's sent")],
    [go("lock", "Permissions", "All allowed"), go("storage", "Your data", "5 packages, only on this phone")],
    [go("system_update", "Updates", "Up to date"), go("info", "About", "MedicRx 0.4.3")])) + dock(1)
local = bar("Localization", "arrow_back", "") + '<div class="lit">' + tiles([row(ic("event"), "Date format", FORMATS[0], NEW)]) + "</div>"
radios = "".join(f'<div class="opt"><i class="{"on" if i == 0 else ""}"></i><div><div class="b">{f}</div>{"<div class=s>Year, month, day. The usual one</div>" if i == 0 else ""}</div></div>' for i, f in enumerate(FORMATS))
dialog = local + f'<div class="scrim up3"></div><div class="dlg"><div class="ct">Date format</div>{radios}<div class="cancel">Cancel</div></div>'


def under(pic, name, sub, left, size, unit, state):
    """A card whose date is too long to stand beside the count: it goes below it."""
    return med(pic, name, sub, left, size, unit, "").replace("</div></div></div>", f'</div><div class="below">{state}</div></div></div>')


longest = library([
    under(pack("", "", "vial"), "Amoxicillin", "500 mg capsules", 4, 21, "capsules", tag("error", "Expired 30 November, 2026", "red")),
    under(pack("#2E7D5B", "#BFE3CF"), "Cetirizine", "10 mg tablets", 18, 30, "tablets", tag("event_busy", "31 January, 2027 · 33 days", "amber")),
    under(IBU(), "Ibuprofen", "200 mg tablets", 8, 100, "tablets", '<span class="s">31 August, 2027</span> ' + tag("inventory_2", "Low", "blue")),
    under(PEPCID(), "Maximum Strength Pepcid AC", "Famotidine 20 mg", 62, 80, "tablets", date("30 September, 2028"))], 4)

PAGES = [("1  Settings", "Localization is a section of its own", settings), ("2  Localization", "The date format now; languages and units can join it", local), ("3  Tap Date format", "2028-01-31 unless you choose another", dialog),
         ("4  A long format in the list", "It goes below the count, so nothing is cut off", longest)]
EXTRA = '''<style>.sheet{grid-template-columns:repeat(4,412px)!important}.own{padding:16px;width:100%}.segs{display:flex;gap:3px;margin-top:12px}.segs div{flex:1;text-align:center;padding:10px 0;background:var(--high);border-radius:8px;font-size:14px}.segs .on{background:var(--ink);color:var(--on);border-radius:20px}
.sw{width:46px;height:28px;border-radius:14px;background:var(--ink);position:relative;flex:none}.sw i{position:absolute;right:4px;top:4px;width:20px;height:20px;border-radius:50%;background:var(--on)}.new{background:var(--ink);color:var(--on);border-radius:10px;font-size:11px;font-weight:700;padding:3px 8px}.gap{margin-bottom:12px}.lit .tiles>*{background:#3A3D42!important}
.up3{z-index:3}.dlg{position:absolute;left:16px;right:16px;top:190px;background:var(--high);border-radius:28px;padding:24px;z-index:4}.dlg .ct{margin-bottom:12px}.opt{display:flex;gap:16px;align-items:center;min-height:52px}.opt i{width:20px;height:20px;border-radius:50%;border:2px solid var(--dim);flex:none;box-sizing:border-box}.opt i.on{border:6px solid var(--ink)}.cancel{text-align:right;font-weight:600;font-size:14px;margin-top:10px}
.below{margin-top:7px;display:flex;align-items:center;gap:8px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + EXTRA + '<div class="top"><div><h2>Choosing the date format</h2><p>The medicines are made up.</p></div></div><div class="sheet">' + body + "</div>")
