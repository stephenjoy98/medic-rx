"""Finds the stamped rows beside "LOT" and "EXP" in a whole picture and reads them. This is what the app would have to do too, so it uses
nothing but numpy arrays and says each step.

`words` is what ML Kit found: [left, top, right, bottom, angle, text], each line, with "LOT:" apart from what follows it.
"""
import calendar, math, re
import numpy as np, torch
from PIL import Image
from export import doubt
from gen import CH, norm
from net import decode

HEAD = re.compile(r'^(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE|LOT|BATCH|\(L\))(?:\s*(?:NO|NUMBER|#|DATE))?[\s.:#]*$')
HEADED = re.compile(r'^(?:EXP|USE|BEST|LOT|BATCH|\(L\))')   # no other line, even when ML Kit ran it together with its value
LABEL = re.compile(r'\b(?:DIN|NPN|UPC|NDC|GTIN|REF|TEL|RX)\b')
SURE = .6
MONTHS = {m: i + 1 for i, a in enumerate('JAN/JA FEB/FE MAR/MR APR/AL MAY/MA JUN/JN JUL/JL AUG/AU SEP/SE 0CT/0C N0V/N0 DEC/DE'.split()) for m in a.split('/')}
SHAPE = [(re.compile(r'^(20[2-4]\d)[-/.]?(' + '|'.join(MONTHS) + r')(\d\d)?$'), (1, 2, 3)), (re.compile(r'^(\d\d)?(' + '|'.join(MONTHS) + r')[-/.]?(20[2-4]\d)$'), (3, 2, 1)),
         (re.compile(r'^(20[2-4]\d)[-/.](\d\d)(?:[-/.](\d\d))?$'), (1, 2, 3)), (re.compile(r'^(\d\d)[-/.](20[2-4]\d)$'), (2, 1, None))]

def date(t):
    """The day a stamped date means (the last of the month when only that is printed), or None."""
    for shape, (y, m, d) in SHAPE:
        f = shape.match(t)
        if f:
            y, m, d = int(f[y]), MONTHS.get(f[m]) or int(f[m]), int(f[d]) if d and f[d] else None
            if 1 <= m <= 12: last = calendar.monthrange(y, m)[1]; return f'{y}-{m:02d}-{d or last:02d}' if (d or 1) <= last else None
def lot(t):
    """Whether this can be a lot: 4 to 12 letters and figures, mostly figures, and no date."""
    return re.fullmatch(r'[A-Z0-9]{4,12}', t) and sum(c.isdigit() for c in t) * 2 > len(t) and not date(t)

def at(g, x, y):
    """[g] between its pixels; its edge goes on outside."""
    x = np.clip(x, 0, g.shape[1] - 1.001); y = np.clip(y, 0, g.shape[0] - 1.001); i, j = x.astype(int), y.astype(int); a, b = x - i, y - j
    return (g[j, i] * (1 - a) + g[j, i + 1] * a) * (1 - b) + (g[j + 1, i] * (1 - a) + g[j + 1, i + 1] * a) * b
def box(a, r, axis):
    """The mean within [r] pixels."""
    n = a.shape[axis]; c = np.cumsum(np.concatenate([np.zeros_like(np.take(a, [0], axis)), a], axis), axis); i = np.arange(n); lo, hi = np.maximum(0, i - r), np.minimum(n, i + r + 1)
    s = [1, 1]; s[axis] = n; return (np.take(c, hi, axis) - np.take(c, lo, axis)) / (hi - lo).reshape(s)

def strip(g, x0, y0, wide, half, lean, k):
    """What's right of (x0, y0), [wide] x 2 [half], set straight; [k] is how much larger."""
    c, s = math.cos(math.radians(lean)), math.sin(math.radians(lean)); x, y = np.meshgrid(np.arange(int(wide * k)) / k, np.arange(int(2 * half * k)) / k - half)
    return at(g, x0 + x * c - y * s, y0 + x * s + y * c)
def ink(p, h):
    """How much each pixel differs from the paper around it: 0 to 1. Pressed letters have no ink, but edges."""
    paper = box(box(p, h, 0), h, 1); d = np.abs(box(box(p, 1, 0), 1, 1) - paper); near = box(box(d, h, 0), h, 1)
    top = np.percentile(d, 99.5); return np.clip((d - .25 * top) / (.5 * top + 1e-6), 0, 1)

def block(m, H):
    """Where a square barcode starts in [m]: ink all the way down 2.6 [H], for the width of one. None when there's none."""
    n = max(2, int(.52 * H)); h, w = m.shape
    if h < 5 * n or w < H: return None
    d = box(box(m, n // 2, 0), H // 2, 1); low = np.min([d[n // 2 + i * n:h - 5 * n + n // 2 + i * n + 1] for i in range(5)], 0).max(0)
    x = np.flatnonzero(low > .25)
    if not len(x): return None
    # Its smoothed edge is about half a height off, so the emptiest column near it.
    a, b = max(0, int(x[0]) - H // 2), min(w, int(x[0]) + H); s = box(m.sum(0)[None], 1, 1)[0][a:b]; return a + int(np.median(np.flatnonzero(s <= s.min() + .3)))

def rows(g, x0, y0, wide, half, lean, high, again=True):
    """The likeliest rows there: [(lean, strip, top, bottom, left, right)], best first. [high] is the height of the words."""
    k = min(1.5, 30 / high); H = 30; p = strip(g, x0, y0, wide, half, lean, k); m = ink(p, H); h, w = m.shape
    xx = np.arange(w)
    def turned(d):
        """How much ink there is at each height when it leans [d] more."""
        off = np.rint(np.tan(math.radians(d)) * xx).astype(int); yy = np.arange(h)[:, None] + off; ok = (yy >= 0) & (yy < h)
        return np.where(ok, m[np.clip(yy, 0, h - 1), xx], 0)
    best = max(np.arange(-5, 5.1, .5), key=lambda d: (lambda s: (s ** 2).sum() / (s.sum() ** 2 + 1e-6))(turned(d).sum(1)) * (1 - .01 * abs(d)))
    p = strip(g, x0, y0, wide, half, lean + best, k); m = ink(p, H); s = m.sum(1); c = np.concatenate([[0], np.cumsum(s)]); found = []
    for tall in (.62, .75, .9, 1.08, 1.3, 1.55, 1.85, 2.2):
        n = int(tall * H); e = max(2, n // 7)
        for y in range(e, h - n - e):
            inside = (c[y + n] - c[y]) / n; edge = (c[y] - c[y - e] + c[y + n + e] - c[y + n]) / 2 / e; ends = min(s[y:y + e].mean(), s[y + n - e:y + n].mean())
            # A row has ink up to its edges and none past them.
            found.append((min(inside, ends * 1.5) - edge, y, y + n))
    out = []; top = max(found, default=(0,))[0]
    found.sort(reverse=True)
    def choose(some, most):
        new = []
        for q, a, b in some:
            if q < top * .22 or len(new) == most: break
            if any(min(b, j) - max(a, i) > .45 * min(b - a, j - i) for _, i, j in new): continue
            new.append((q, a, b))
        return new
    out = choose(found, 5)
    # The lot and the date are stamped by one machine, so also the rows as tall as the best one: two that nearly touch come apart by this.
    if out: n = out[0][2] - out[0][1]; out += [r for r in choose([r for r in found if .85 < (r[2] - r[1]) / n < 1.18], 4) if r not in out]
    res = []; c, s = math.cos(math.radians(lean + best)), math.sin(math.radians(lean + best))
    def where(a, b, l):
        """Where the row starts in the picture, and how high it is there."""
        x, y = l / k, (a + b) / 2 / k - half; return x0 + x * c - y * s, y0 + x * s + y * c, (b - a) / k
    for q, a, b in out:
        n = b - a; col = m[a:b].sum(0) > .06 * n
        xs = np.flatnonzero(col)
        if not len(xs): continue
        # From the first letter on, up to where there's nothing for the width of two and a half.
        cut = np.flatnonzero(np.diff(xs) > 2.5 * n); parts = np.split(xs, cut + 1); part = max(parts, key=len)
        # One that runs off the strip may have lost its last letters: nothing is better than half a lot.
        if part[-1] >= w - 2: continue
        if part[-1] - part[0] > 1.2 * n: res.append((lean + best, p, a, b, part[0], part[-1] + 1, True, where(a, b, part[0])))
        # Something else may stand behind a date. A date's shape shows that it's whole, a lot's doesn't, so this end is for dates only.
        less = np.split(part, np.flatnonzero(np.diff(part) > .9 * n) + 1)[0]
        if len(less) < len(part) and less[-1] - less[0] > 2.5 * n: res.append((lean + best, p, a, b, less[0], less[-1] + 1, False, where(a, b, less[0])))
    # A barcode beside the rows gets taken for one: also what's there without it.
    x = block(m, H) if again else None
    if x and x > 3 * H: res += rows(g, x0, y0, (x + 2) / k, half, lean, high, False)
    return res

# How each row is cut out: paper above and below, and left and right, as parts of its height.
CUTS = ((.12, .12, .2), (.02, .2, .1), (.22, .04, .3), (.28, .28, .4), (.0, .0, .15))
# A lot where a 0 could be a Q, or a Q a 0, isn't sure from this on: the mean over the cuts of export.doubt. Picked on made-up lines, where it
# stops 83 in 100 of those mistakes and 10 in 100 of the right lots with a 0. A date has no Q.
Q_OR_0 = .01
letters = CH
def look(net, row):
    """One row read in five cuts: (text, how sure). Sure is the mean over all cuts of how sure those with this text were of their least sure letter."""
    _, p, a, b, l, r = row[:6]; n = b - a; got = {}; q_or_0 = {}
    for up, down, side in CUTS:
        c = p[max(0, int(a - up * n)):int(b + down * n) + 1, max(0, int(l - side * n)):int(r + side * n)]
        with torch.no_grad(): o = net(torch.from_numpy(norm(c))[None, None])[0]
        t, q = decode(o); q_or_0.setdefault(t, []).append(doubt(letters, o.numpy()))
        got[t] = got.get(t, 0) + q / len(CUTS)
    t, q = max(got.items(), key=lambda v: v[1])
    return t, min(q, .5) if lot(t) and np.mean(q_or_0[t]) > Q_OR_0 else q

def upright(g, words):
    """The picture and its words turned so that "LOT" and "EXP" stand upright, when they're printed sideways."""
    lean = [w[4] for w in words if HEAD.match(w[5])]; lean = float(np.median(lean)) if lean else 0.
    k = int(round(lean / 90)) % 4   # quarter turns to undo
    for _ in range(k):
        W = g.shape[1]; g = np.rot90(g); words = [[w[1], W - w[2], w[3], W - w[0], w[4] - 90, w[5]] for w in words]
    return np.ascontiguousarray(g), [[*w[:4], (w[4] + 180) % 360 - 180, w[5]] for w in words]

def other(row, words):
    """Whether a row is something else that's printed there: the end of a line that starts further left, such as "DIN 02273357" right above "LOT", or a
    line that says what its number is."""
    x, y, high = row[7]
    return any(w[0] < x + 1.5 * high < w[2] and not HEADED.match(w[5]) and abs((w[1] + w[3]) / 2 + (x - (w[0] + w[2]) / 2) * math.tan(math.radians(w[4])) - y) < .5 * max(high, w[3] - w[1])
               and (w[0] < x - .7 * high or LABEL.search(w[5])) for w in words)

def read(net, g, words):
    """What's beside the words in [g] (grey, 0 to 1): dict(lot=(text, sure), date=(text, sure))."""
    g, words = upright(g, [w[:5] + [w[5].strip().upper()] for w in words]); heads = [w for w in words if HEAD.match(w[5])]; got = []
    def pick(seen, at=None): got.extend((*look(net, row), row[6], at) for row in seen if at or not other(row, words))
    if heads:
        islot = lambda w: w[5][0] in 'LB(' and not w[5].startswith('BEST')
        first = next((w for w in heads if islot(w)), heads[0]); high = max(w[3] - w[1] for w in heads)
        col = [w for w in heads if abs(w[0] - first[0]) <= 2 * high and abs(w[1] - first[1]) <= 6 * high]; lean = float(np.mean([w[4] for w in col])); high = max(w[3] - w[1] for w in col)
        x0 = max(w[2] for w in col) + .2 * high; y0 = (min(w[1] for w in col) + max(w[3] for w in col)) / 2; half = (max(w[3] for w in col) - min(w[1] for w in col)) / 2 + 2.2 * high
        def end(w):
            """Where the next of these words starts on the same line, or the picture's edge."""
            return min([v[0] - .3 * high for v in heads if v[0] > w[2] and abs((v[1] + v[3]) - (w[1] + w[3])) / 2 < .8 * high] + [g.shape[1] - 1])
        if high >= 8:
            one = [w for w in heads if any(v is not w and abs((v[1] + v[3]) - (w[1] + w[3])) / 2 < .8 * high for v in heads)]
            for w in one:   # "EXP … LOT …" on one line: each has its own piece
                if end(w) - w[2] > 2 * high: pick(rows(g, w[2] + .1 * high, (w[1] + w[3]) / 2, min(32 * high, end(w) - w[2]), 1.4 * high, w[4], high)[:3])
            wide = min(32 * high, g.shape[1] - x0)
            if not one and wide > 3 * high: pick(rows(g, x0, y0, wide, half, lean, high))
    whole = [v for v in got if v[2]]
    # Away from its words, as on a bottle: where ML Kit saw figures.
    if not any(date(v[0]) for v in got) or not any(lot(v[0]) for v in whole):
        for w in words:
            if w[5] and not HEAD.match(w[5]) and sum(c.isdigit() for c in w[5]) >= 3 and w[3] - w[1] >= 8:
                h = w[3] - w[1]; pick(rows(g, w[0] - .4 * h, (w[1] + w[3]) / 2, w[2] - w[0] + .9 * h, .95 * h, w[4], h)[:1], w)
    best = lambda ok, of: max((v[:2] for v in of if ok(v[0])), key=lambda v: v[1], default=('', 0.))
    # Any number with a few figures looks like a lot. Away from "LOT" it's only the one right above or below the date.
    dated = [v[3] for v in got if v[3] and v[1] >= SURE and date(v[0])]
    near = lambda w: any(d is not w and w[0] < d[2] and w[2] > d[0] and abs(w[1] + w[3] - d[1] - d[3]) / 2 <= 2 * max(w[3] - w[1], d[3] - d[1]) for d in dated)
    lots = [v for v in got if v[2] and lot(v[0]) and (not v[3] or near(v[3]))]
    # Two different ones: one of them is something else, and it can't be told which.
    if len({v[0] for v in lots if v[1] >= SURE}) > 1: lots = []
    return dict(lot=best(lot, lots), date=best(date, got), all=[v[:2] for v in got])
