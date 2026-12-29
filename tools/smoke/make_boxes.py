"""Draws the made-up boxes the emulator smoke test reads in place of a camera (tools/emulator-smoke.sh).

    pip install python-barcode pillow segno ppf.datamatrix
    python3 tools/smoke/make_boxes.py
"""
import pathlib

import barcode
import segno
from barcode.writer import ImageWriter
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont
from ppf.datamatrix import DataMatrix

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
box("unsure", [("(L) B4471", 56), ("EXP: 03/04/2028", 56)])

# A stamp's letters, 5 x 7 dots each.
DOTS = {
    "0": "01110 10001 10001 10001 10001 10001 01110", "2": "01110 10001 00001 00010 00100 01000 11111",
    "4": "00010 00110 01010 10010 11111 00010 00010", "7": "11111 00001 00010 00100 00100 01000 01000",
    "8": "01110 10001 10001 01110 10001 10001 01110", "9": "01110 10001 10001 01111 00001 00001 01110",
    "-": "00000 00000 00000 01110 00000 00000 00000", "J": "00111 00010 00010 00010 00010 10010 01100",
    "A": "01110 10001 10001 11111 10001 10001 10001",
}


def stamp(d, x, y, text, step=8, wide=None, dot=5):
    """Prints [text] in dots, as the machine that stamps lots and dates on a box does."""
    for ch in text:
        for r, row in enumerate(DOTS[ch].split()):
            for c, on in enumerate(row):
                if on == "1":
                    at = x + c * (wide or step)
                    d.ellipse([at - dot, y + r * step - dot, at + dot, y + r * step + dot], fill="#1A1A1A")
        x += 6.6 * (wide or step)


def light(size):
    return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", size)


# As on a real box (Sleep-Eze, 2026-12-28): the stamp came out higher than the words it goes with.
img = Image.new("RGB", (1080, 720), "#F7F5F0")
d = ImageDraw.Draw(img)
d.text((160, 250), "LOT:", "#444444", light(36))
d.text((160, 354), "EXP:", "#444444", light(36))
stamp(d, 380, 243, "497090")
stamp(d, 380, 306, "2028-JA")
img.save(HERE / "stamped.png", optimize=True)

# The same stamp as a camera sees it: wider letters, dots that don't touch, a little askew and out of focus, with shade.
img = Image.new("RGB", (1080, 720), "#DAD5C6")
d = ImageDraw.Draw(img)
d.text((160, 250), "LOT:", "#444444", light(36))
d.text((160, 354), "EXP:", "#444444", light(36))
stamp(d, 380, 245, "497090", 8, 10, 4)
stamp(d, 380, 306, "2028-JA", 8, 10, 4)
img = img.rotate(-1.5, Image.BICUBIC, fillcolor="#DAD5C6").filter(ImageFilter.GaussianBlur(1.6))
shade = Image.linear_gradient("L").rotate(90).resize(img.size).point(lambda v: 150 + v * 105 // 255)
img = ImageChops.multiply(img, Image.merge("RGB", [shade] * 3))
img.save(HERE / "askew.png", optimize=True)

# A big number with small words beside it.
img = Image.new("RGB", (1080, 720), "#5B2A8C")
d = ImageDraw.Draw(img)
d.text((90, 150), "sleep well tonight", "#F0E8FF", font(44))
d.text((90, 330), "20", "#35B6FF", font(130))
d.text((300, 350), "coated caplets / comprimés enrobés", "#35B6FF", light(38))
d.text((300, 412), "safety sealed / indicateur d'effraction", "#35B6FF", light(38))
img.save(HERE / "count.png", optimize=True)

box("pharmacy", [("Test Pharmacy", 56), ("Rx 1234567", 48)], ("code128", "RX1234567-02"))

# A product nobody has scanned yet (a made-up number), then every code on its box: a GS1 Data Matrix with the date and lot,
# the carton's own barcode, and a website.
box("first", [("Cold and sinus", 56)], ("upca", "09999912345"))
NEW = barcode.get("upca", "09999912345").get_fullcode()
img = Image.new("RGB", (1080, 900), "white")
matrix = DataMatrix(f"\x1d0100{NEW}17280930" + "10K23A17").matrix
d = ImageDraw.Draw(img)
for y, row in enumerate(matrix):
    for x, on in enumerate(row):
        if on:
            d.rectangle([90 + x * 12, 60 + y * 12, 101 + x * 12, 71 + y * 12], fill="black")
qr = pathlib.Path("/tmp/qr.png")
segno.make("https://www.example.ca/cold?from=box").save(qr, scale=9, border=4)
img.paste(Image.open(qr).convert("RGB"), (600, 40))
carton = barcode.get("itf", "1" + "0" + NEW[:-1] + str(-sum(int(c) * (3 if i % 2 == 0 else 1) for i, c in enumerate("10" + NEW[:-1])) % 10), writer=ImageWriter()).render({"module_width": 0.25, "module_height": 14, "write_text": False, "quiet_zone": 8})
img.paste(carton.convert("RGB"), ((1080 - carton.width) // 2, 500))
img.save(HERE / "codes.png", optimize=True)
