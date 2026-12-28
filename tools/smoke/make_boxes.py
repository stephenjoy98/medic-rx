"""Draws the made-up boxes the emulator smoke test reads in place of a camera (tools/emulator-smoke.sh).

    pip install python-barcode pillow
    python3 tools/smoke/make_boxes.py
"""
import pathlib

import barcode
from barcode.writer import ImageWriter
from PIL import Image, ImageDraw, ImageFont

HERE = pathlib.Path(__file__).parent


def font(size):
    return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", size)


def box(name, lines, code=None):
    img = Image.new("RGB", (1080, 720), "#F7F5F0")
    d = ImageDraw.Draw(img)
    y = 60
    for text, size in lines:
        d.text((70, y), text, "#1A1A1A", font(size))
        y += int(size * 1.6)
    if code:
        kind, value = code
        bars = barcode.get(kind, value, writer=ImageWriter()).render({"module_width": 0.4, "module_height": 22, "write_text": False, "dpi": 200})
        img.paste(bars, (70, y))
    img.save(HERE / f"{name}.png", optimize=True)


box("barcode", [("Pepcid AC", 64)], ("upca", "06260038892"))
box("date", [("80 TABLETS", 56), ("DIN 02273357", 48), ("LOT: K23A17", 56), ("EXP: 2028 SE", 56)])
# March or April? The app must leave this one alone.
box("unsure", [("LOT: B4471", 56), ("EXP: 03/04/2028", 56)])
box("pharmacy", [("Test Pharmacy", 56), ("Rx 1234567", 48)], ("code128", "RX1234567-02"))
