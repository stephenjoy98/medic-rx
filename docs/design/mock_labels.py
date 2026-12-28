"""Draws docs/design/filled-fields-label-mockup.png: filled text boxes with the label halfway over the top edge, on top of mock_fields.py.

    python3 docs/design/mock_labels.py <package/round> && NODE_PATH=$(npm root -g) node docs/design/mock.js build/mock.html docs/design/filled-fields-label-mockup.png
"""
import os

from mock import CSS, ic
from mock_fields import STYLE, page

LABELS = '''<style>
.vc .field{background:var(--card);border:2px solid transparent;border-radius:18px;height:56px}
.vc .field>span:first-child{background:none;padding:0;left:16px;top:-10px;font-weight:600;color:var(--ink)}
.vc .field.amber{background:var(--amberbg);border-color:transparent}.vc .field.amber>span:first-child{color:var(--amber)}
.vc .focus .fw:first-child .field{border-color:var(--ink)}.vc .fw{margin-bottom:17px}
.vc .focus .fw:first-child .field>span:first-child{background:linear-gradient(var(--bg) 52%,var(--card) 52%);padding:0 5px;left:11px}
.vt .field>span:first-child{background:var(--card);padding:2px 10px;left:10px;top:-12px;border-radius:10px}
.vt .field.amber>span:first-child{background:var(--amberbg)}.vt .focus .fw:first-child .field>span:first-child{background:var(--ink);color:var(--on);padding:2px 10px;left:10px}
</style>'''
PAGES = [
    ("B  Label inside", "From the last sheet, to compare", "light", "vb"),
    ("C  Label halfway, no outline", "What you asked for", "light", "vc"),
    ("D  Halfway, on a small tab", "The same, with one colour behind the label", "light", "vc vt"),
    ("B, dark", "", "", "vb"), ("C, dark", "", "", "vc"), ("D, dark", "", "", "vc vt"),
]
if __name__ == "__main__":
    status = f'<div class="status"><span>12:30</span><span>{ic("wifi", 17, "currentColor")}{ic("battery_full", 17, "currentColor")}</span></div>'
    body = "".join(f'<div class="{v}"><div class="cap">{t}</div><div class="sub">{s or "&nbsp;"}</div><div class="ph {c}">{status}{page}</div></div>' for t, s, c, v in PAGES)
    top = '<div class="top"><div><h2>MedicRx: filled text boxes, label halfway</h2><p>“Left now” is being typed in; the amber box still needs a date.</p></div></div>'
    os.makedirs("build", exist_ok=True)
    open("build/mock.html", "w").write(CSS + STYLE + LABELS + top + '<div class="sheet">' + body + "</div>")
