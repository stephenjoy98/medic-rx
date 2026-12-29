"""Draws docs/design/shared-settings-mockup.png: settings that are the same in all the owner's apps on one phone.

    python3 docs/design/mock_shared_settings.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/shared-settings-mockup.png
"""
import os

from mock import *
from mock_date_setting import EXTRA, NEW

ON, OFF = '<div class="sw"><i></i></div>', '<div class="sw off"><i></i></div>'


def page(date, shared, sub, new=False, more=()):
    """The settings in one block, and the one switch for all of them below, on its own. [new] highlights it until it's been tried."""
    settings = tiles([row(ic("event"), "Date format", date, "")] + [row(ic(i), t, v, "") for i, t, v in more])
    switch = tiles([row(ic("sync"), "Same in all my apps", sub, (NEW if new else "") + (ON if shared else OFF))])
    return bar("Localization", "arrow_back", "") + f'<div class="gap">{settings}</div><div class="{"fresh" if new else ""}">{switch}</div>'


PAGES = [
    ("1  Change it in MedicRx", "One switch, on unless you turn it off", page("31 January, 2028", True, "With Pulse and Toolkit", new=True)),
    ("2  Then open Pulse", "It has taken over the newest choice", page("31 January, 2028", True, "With MedicRx and Toolkit")),
    ("3  Switched off", "This app keeps its own. The others don't notice", page("2028-01-31", False, "Only in MedicRx")),
    ("4  No other app on the phone", "An app installed later starts with this choice", page("2028-01-31", True, "No other app of mine here yet")),
    ("5  Later, with more settings", "An example only: still the one switch, for all of them", page("2028-01-31", True, "With Pulse and Toolkit", more=[("thermostat", "Temperature", "Celsius, °C"), ("speed", "Speed", "km/h")])),
]
MORE = '''<style>.sheet{grid-template-columns:repeat(3,412px)!important}.ph{height:430px!important;min-height:0!important}.sw{flex:none}.sw.off{background:transparent;box-shadow:inset 0 0 0 2px var(--dim)}.sw.off i{left:7px;right:auto;top:7px;width:14px;height:14px;background:var(--dim)}
.fresh .tiles>*{background:#3A3D42!important}.fresh .new{margin-right:10px}</style>'''

if __name__ == "__main__":
    status = f'<div class="status"><span>1:25</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div><div class="cap">{t}</div><div class="sub">{s}</div><div class="ph">{status}{p}</div></div>' for t, s, p in PAGES)
    os.makedirs("build", exist_ok=True)
    head = "<h2>The same settings in all my apps</h2><p>Only between apps on the same phone: no account, and nothing leaves the phone. The newest choice wins.</p>"
    open("build/mock.html", "w").write(CSS + EXTRA + MORE + f'<div class="top"><div>{head}</div></div><div class="sheet">' + body + "</div>")
