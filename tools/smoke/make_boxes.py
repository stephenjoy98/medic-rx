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
# A box of insulin pens: how many and what each holds, in two languages.
box("pens", [("Example SoloPen", 56), ("100 units / unités / mL", 52), ("For single patient use only /", 40), ("5 x 3 mL SoloPen® Injection Pens /", 40), ("5 stylos injecteurs SoloPen® de 3 mL", 40)])
box("date", [("80 TABLETS", 56), ("DIN 02273357", 48), ("LOT: K23A17", 56), ("EXP: 2028 SE", 56)])
# The directions, in small print over several lines.
box("directions", [("Directions", 48), ("Adults: take 1 to 2 tablets", 42), ("every 4 to 6 hours as needed.", 42), ("Do not take more than", 42), ("8 tablets in 24 hours.", 42)])
# Another box of the same, which expires before it.
box("sooner", [("80 TABLETS", 56), ("DIN 02273357", 48), ("LOT: A1204", 56), ("EXP: 2028 JL", 56)])
# A date long gone, asked about before it is used.
box("passed", [("DIN 02273357", 48), ("EXP: 2020 JA", 56)])
# March or April? The app must leave this one alone.
box("unsure", [("(L) B4471", 56), ("EXP: 03/04/2028", 56)])

# A stamp's letters, 5 x 7 dots each.
DOTS = {
    "0": "01110 10001 10001 10001 10001 10001 01110", "2": "01110 10001 00001 00010 00100 01000 11111",
    "4": "00010 00110 01010 10010 11111 00010 00010", "7": "11111 00001 00010 00100 00100 01000 01000",
    "8": "01110 10001 10001 01110 10001 10001 01110", "9": "01110 10001 10001 01111 00001 00001 01110",
    "-": "00000 00000 00000 01110 00000 00000 00000", "J": "00111 00010 00010 00010 00010 10010 01100",
    "A": "01110 10001 10001 11111 10001 10001 10001", "1": "00100 01100 00100 00100 00100 00100 01110",
    "5": "11111 10000 11110 00001 00001 10001 01110", "6": "01110 10000 10000 11110 10001 10001 01110",
    "/": "00001 00001 00010 00100 01000 10000 10000", "S": "01111 10000 10000 01110 00001 00001 11110",
    "K": "10001 10010 10100 11000 10100 10010 10001", "3": "11110 00001 00001 01110 00001 00001 11110",
}
# As the machine that stamped the user's box makes them: a 4 with its beam in the middle, a 9 with a short hook.
WIDE = DOTS | {
    "4": "00010 00110 01010 10010 11111 00010 00010", "9": "01110 10001 10001 01111 00001 00010 01100",
    "2": "01110 10001 00001 00110 01000 10000 11111", "7": "11111 00001 00001 00110 01000 01000 01000",
    "C": "01110 10001 10000 10000 10000 10001 01110", "J": "00001 00001 00001 00001 00001 10001 01110", "-": "00000 00000 00000 00000 01100 00000 00000",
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



def wide(name, lot, exp, size=1.0, blur=1.0, sag=0.04, dot=3.3, lean=-2):
    """A stamp as on the user's box again (2026-12-30): letters wider than high, dots that touch downwards and nearly do across, and a
    line that sags. The loop of its 9 is small, and was read as an S."""
    img = Image.new("RGB", (1080, 720), "#DDD8C6")
    d = ImageDraw.Draw(img)
    d.text((160, 250), "LOT:", "#444444", light(int(36 * size)))
    d.text((160, 250 + 78 * size), "EXP:", "#444444", light(int(36 * size)))
    for row, text in enumerate((lot, exp)):
        x = 160 + 210 * size
        for ch in text:
            for r, line in enumerate(WIDE[ch].split()):
                for c, on in enumerate(line):
                    if on == "1":
                        px, py = x + c * 8.6 * size, 250 + (row * 47 + r * 5.4) * size
                        py += (px - x + (x - 370)) * sag
                        d.ellipse([px - dot * size, py - dot * size, px + dot * size, py + dot * size], fill="#33282E")
            x += 52 * size
    img = img.rotate(lean, Image.BICUBIC, fillcolor="#DDD8C6").filter(ImageFilter.GaussianBlur(blur))
    img.save(HERE / f"{name}.png", optimize=True)


wide("wide", "497090", "2028-JA")
# Its O is the same as its zero.
wide("october", "K93095", "2027-0C", 1.3, 0.8, 0.01, 3.8)

# A bottle whose date and lot are printed away from "LOT" and "EXP", in thin light lines.
img = Image.new("RGB", (1080, 720), "#F0407A")
d = ImageDraw.Draw(img)
for text, x, y in (("09/2027", 210, 150), ("5263181940", 170, 225)):
    for ch in text:
        on = [(c, r) for r, line in enumerate(DOTS[ch].split()) for c, v in enumerate(line) if v == "1"]
        if ch == "0":
            on += [(3, 2), (2, 3), (1, 4)]
        for a in on:
            for b in on:
                if max(abs(a[0] - b[0]), abs(a[1] - b[1])) == 1:
                    d.line([x + a[0] * 7, y + a[1] * 7.5, x + b[0] * 7, y + b[1] * 7.5], fill="#F6C9B8", width=4)
        x += 49
d.text((620, 380), "LOT", "#F6D0D8", font(34))
d.text((860, 374), "EXP", "#F6D0D8", font(34))
img.filter(ImageFilter.GaussianBlur(0.8)).save(HERE / "away.png", optimize=True)

# Pressed into a box, without ink: one side of the letters is lit, the other in the shade, some hardly at all.
mask = Image.new("L", (1080, 720), 0)
d = ImageDraw.Draw(mask)
for text, y in (("10527K", 262), ("2028-05", 352)):
    for i, ch in enumerate(text):
        d.text((330 + i * 66, y), ch, fill=(255, 215, 150, 190, 240, 255, 230)[i], font=light(56))
mask = mask.filter(ImageFilter.GaussianBlur(1.6))
img = Image.new("L", (1080, 720), 176)
a, b, p = ImageChops.offset(mask, 2, -2).load(), ImageChops.offset(mask, -2, 2).load(), img.load()
for y in range(720):
    for x in range(1080):
        p[x, y] = 176 + round((b[x, y] - a[x, y]) * 0.17) + (x * 7 + y * 13) % 5 - 2 - x // 60
d = ImageDraw.Draw(img)
d.text((160, 278), "LOT", 40, light(40))
d.text((160, 366), "EXP", 40, light(40))
img.rotate(4, Image.BICUBIC, fillcolor=170).filter(ImageFilter.GaussianBlur(0.7)).save(HERE / "pressed.png", optimize=True)

# Tablets with a name of their own, in English and in French.
for name, lines in (("tabs", (("120 eZTABS", 90, 330, 200), ("325 mg each", 60, 380, 310))), ("comprimes", (("comprimés", 50, 520, 150), ("120 FaciliT", 90, 330, 200), ("325 mg chacun", 60, 350, 310)))):
    img = Image.new("RGB", (1080, 720), "#E4E2E0")
    d = ImageDraw.Draw(img)
    d.polygon([(330, 100), (1000, 100), (900, 440), (230, 440)], fill="#C8102E")
    for text, size, x, y in lines:
        d.text((x, y), text, "#F2E8E6", font(size))
    img.save(HERE / f"{name}.png", optimize=True)

# Pink on purple, equally dark once the colour is gone.
img = Image.new("RGB", (1080, 720), "#6E32AA")
d = ImageDraw.Draw(img)
d.text((130, 270), "20", "#E0284B", light(200))
d.text((400, 300), "coated caplets / comprimés", "#E0284B", light(44))
d.text((400, 390), "safety sealed / scellé", "#E0284B", light(44))
img.filter(ImageFilter.GaussianBlur(1)).save(HERE / "pink.png", optimize=True)

# The bottle's front.
img = Image.new("RGB", (1080, 720), "#0A3F94")
d = ImageDraw.Draw(img)
d.text((330, 300), "350 mL", "#FF4F80", font(96))
d.text((760, 180), "UPSET STOMACH", "#C8D4EE", light(30))
img.save(HERE / "bottle.png", optimize=True)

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


# Several Data Matrix codes on one box: the maker's own, which means nothing here, and one with the date and lot.
def codes(name, *what, upc=None):
    img = Image.new("RGB", (1080, 720), "white")
    d = ImageDraw.Draw(img)
    for i, text in enumerate(what):
        for y, row in enumerate(DataMatrix(text).matrix):
            for x, on in enumerate(row):
                if on:
                    d.rectangle([120 + i * 480 + x * 11, 60 + y * 11, 130 + i * 480 + x * 11, 70 + y * 11], fill="black")
    if upc:
        bars = barcode.get("upca", upc, writer=ImageWriter()).render({"module_width": 0.3, "module_height": 14, "write_text": False, "quiet_zone": 8})
        img.paste(bars.convert("RGB"), ((1080 - bars.width) // 2, 440))
    img.save(HERE / f"{name}.png", optimize=True)


OWN, DATED = "911Q0427", "\x1d0100062600388926172809301012K47B"
codes("matrices", OWN, DATED)
codes("own", OWN, "77A1", upc="06260038892")
# A box of pods: its date and lot, but not how many, and the maker's own small code.
codes("pods", "PQ-000031", "\x1d012039999900012711260628172806281" + "0MU1C0628")


# The words can be read, what's beside them can't: out of focus.
img = Image.new("RGB", (1080, 720), "#D8D4CA")
d = ImageDraw.Draw(img)
smear = Image.new("RGB", (1080, 720), "#D8D4CA")
for y, word, value in ((180, "LOT:", "7K2041"), (330, "EXP:", "2028 SE")):
    d.text((120, y), word, "#1A1A1A", font(60))
    ImageDraw.Draw(smear).text((330, y), value, "#1A1A1A", font(60))
img = img.filter(ImageFilter.GaussianBlur(5))
img.paste(smear.filter(ImageFilter.GaussianBlur(16)).crop((290, 0, 1080, 720)), (290, 0))
img.save(HERE / "blurry.png", optimize=True)


# A photo as a phone saves it when held upright: lying on its side, with a note to turn it. Upright, red is at the top and blue at the bottom.
img = Image.new("RGB", (900, 1200), "#2040C0")
ImageDraw.Draw(img).rectangle((0, 0, 900, 599), "#C02020")
ImageDraw.Draw(img).text((250, 200), "TOP", "#FFFFFF", font(200))
exif = Image.Exif()
exif[0x0112] = 6
img.transpose(Image.Transpose.ROTATE_90).save(HERE / "turned.jpg", quality=85, exif=exif)


# A medical device's box: its code is white on a colour and says when it was made too, and dates have pictures beside them in place of words.
img = Image.new("RGB", (1080, 720), "#4BA83A")
d = ImageDraw.Draw(img)
for y, row in enumerate(DataMatrix("\x1d0100099999123456112605011727103110MU4471200\x1d21900112233445\x1d241AB-CD-007\x1d301").matrix):
    for x, on in enumerate(row):
        if on:
            d.rectangle([150 + x * 11, 170 + y * 11, 160 + x * 11, 180 + y * 11], fill="white")
d.text((600, 180), "AB-CD-007", "white", font(44))
img.filter(ImageFilter.GaussianBlur(0.8)).save(HERE / "device.png", optimize=True)

img = Image.new("RGB", (1080, 720), "#F4F4F2")
d = ImageDraw.Draw(img)
d.text((90, 60), "10 Example DASH Pods", "#1A1A1A", font(56))
d.rectangle([90, 218, 160, 262], outline="#1A1A1A", width=4)
d.text((100, 224), "LOT", "#1A1A1A", font(26))
d.text((190, 214), "MU1C0628", "#1A1A1A", light(44))
# The hourglass (use before) and the factory (made).
d.polygon([(100, 320), (150, 320), (100, 380), (150, 380)], outline="#1A1A1A", width=5)
d.text((190, 324), "2028-06-28", "#1A1A1A", light(44))
d.polygon([(96, 490), (96, 430), (116, 448), (116, 430), (136, 448), (136, 430), (156, 448), (156, 490)], outline="#1A1A1A", width=5)
d.text((190, 434), "2026-06-28", "#1A1A1A", light(44))
img.save(HERE / "symbols.png", optimize=True)
