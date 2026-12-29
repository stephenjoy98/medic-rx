"""Draws docs/design/shared-settings-mockup.png: a setting that's the same in all the owner's apps on one phone.

    python3 docs/design/mock_shared_settings.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/shared-settings-mockup.png
"""
import os

from mock import *
from mock_date_setting import EXTRA, NEW

ON, OFF = '<div class="sw"><i></i></div>', '<div class="sw off"><i></i></div>'


def setting(icon, title, value, shared, sub, new=False):
    """A setting with its switch under it, as one block. [new] highlights the switch until it's been tried."""
    both = tiles([row(ic(icon), title, value, ""), row(ic("sync"), "Same in all my apps", sub, (NEW if new else "") + (ON if shared else OFF))])
    return f'<div class="gap{" fresh" if new else ""}">{both}</div>'


page = lambda *s, app="arrow_back": bar("Localization", app, "") + "".join(s)
date = lambda *a, **k: setting("event", "Date format", *a, **k)
PAGES = [
    ("1  Change it in MedicRx", "The switch is on unless you turn it off", page(date("31 January, 2028", True, "With Pulse and Toolkit", new=True))),
    ("2  Then open Pulse", "It has taken over the newest choice", page(date("31 January, 2028", True, "With MedicRx and Toolkit"))),
    ("3  Switched off", "This app keeps its own. The others don't notice", page(date("2028-01-31", False, "Only in MedicRx"))),
    ("4  No other app on the phone", "An app installed later starts with this choice", page(date("2028-01-31", True, "No other app of mine here yet"))),
    ("5  Later, with more settings", "An example only: each has its own switch", page(date("2028-01-31", True, "With Pulse and Toolkit"), setting("thermostat", "Temperature", "Celsius, °C", False, "Only in this app"))),
]
MORE = '''<style>.sheet{grid-template-columns:repeat(3,412px)!important}.ph{height:430px!important;min-height:0!important}.sw{flex:none}.sw.off{background:transparent;box-shadow:inset 0 0 0 2px var(--dim)}.sw.off i{left:7px;right:auto;top:7px;width:14px;height:14px;background:var(--dim)}
.fresh .tiles>*:nth-child(2){background:#3A3D42!important}.fresh .new{margin-right:10px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    head = "<h2>The same settings in all my apps</h2><p>Only between apps on the same phone: no account, and nothing leaves the phone. The newest choice wins.</p>"
    open("build/mock.html", "w").write(CSS + EXTRA + MORE + f'<div class="top"><div>{head}</div></div><div class="sheet">' + body + "</div>")
