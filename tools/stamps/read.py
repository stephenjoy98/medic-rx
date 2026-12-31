"""Finds the stamped rows beside "LOT" and "EXP" in a whole picture and reads them. This is what the app would have to do too, so it uses
nothing but numpy arrays and says each step.

`words` is what ML Kit found: [left, top, right, bottom, angle, text], each line, with "LOT:" apart from what follows it.
"""
import calendar, math, re
import numpy as np, torch
from PIL import Image
from gen import norm
from net import decode

HEAD = re.compile(r'^(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE|LOT|BATCH|\(L\))(?:\s*(?:NO|NUMBER|#|DATE))?[\s.:#]*$')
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

def rows(g, x0, y0, wide, half, lean, high):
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
    res = []
    for q, a, b in out:
        n = b - a; col = m[a:b].sum(0) > .06 * n; xs = np.flatnonzero(col)
        if not len(xs): continue
        # From the first letter on, up to where there's nothing for the width of two and a half.
        cut = np.flatnonzero(np.diff(xs) > 2.5 * n); parts = np.split(xs, cut + 1); part = max(parts, key=len)
        # One that runs off the strip may have lost its last letters: nothing is better than half a lot.
        if part[-1] >= w - 2: continue
        if part[-1] - part[0] > 1.2 * n: res.append((lean + best, p, a, b, part[0], part[-1] + 1))
    return res

# How each row is cut out: paper above and below, and left and right, as parts of its height.
CUTS = ((.12, .12, .2), (.02, .2, .1), (.22, .04, .3), (.28, .28, .4), (.0, .0, .15))
def look(net, row):
    """One row read in five cuts: (text, how sure). Sure is the mean over all cuts of how sure those with this text were of their least sure letter."""
    _, p, a, b, l, r = row; n = b - a; got = {}
    for up, down, side in CUTS:
        c = p[max(0, int(a - up * n)):int(b + down * n) + 1, max(0, int(l - side * n)):int(r + side * n)]
        with torch.no_grad(): t, q = decode(net(torch.from_numpy(norm(c))[None, None])[0])
        got[t] = got.get(t, 0) + q / len(CUTS)
    return max(got.items(), key=lambda v: v[1])

def read(net, g, words):
    """What's beside the words in [g] (grey, 0 to 1): dict(lot=(text, sure), date=(text, sure))."""
    words = [w[:5] + [w[5].strip().upper()] for w in words]; heads = [w for w in words if HEAD.match(w[5])]; seen = []
    if heads:
        lots = [w for w in heads if w[5][0] in 'LB(' and not w[5].startswith('BEST')] or heads; first = lots[0]; high = max(w[3] - w[1] for w in heads)
        col = [w for w in heads if abs(w[0] - first[0]) <= 2 * high and abs(w[1] - first[1]) <= 6 * high]; lean = float(np.mean([w[4] for w in col])); high = max(w[3] - w[1] for w in col)
        x0 = max(w[2] for w in col) + .2 * high; y0 = (min(w[1] for w in col) + max(w[3] for w in col)) / 2; half = (max(w[3] for w in col) - min(w[1] for w in col)) / 2 + 2.2 * high
        wide = min(32 * high, g.shape[1] - x0)
        if high >= 8 and wide > 3 * high: seen += rows(g, x0, y0, wide, half, lean, high)
    def pick():
        for row in seen: 
            if len(row) == 6: got.append(look(net, row))
    got = []; pick()
    # Away from its words, as on a bottle: where ML Kit saw figures.
    if not any(date(t) for t, _ in got) or not any(lot(t) for t, _ in got):
        seen = []
        for w in words:
            if w[5] and not HEAD.match(w[5]) and sum(c.isdigit() for c in w[5]) >= 3 and w[3] - w[1] >= 8:
                h = w[3] - w[1]; seen += rows(g, w[0] - .4 * h, (w[1] + w[3]) / 2, w[2] - w[0] + .9 * h, .95 * h, w[4], h)[:1]
        pick()
    best = lambda ok: max((v for v in got if ok(v[0])), key=lambda v: v[1], default=('', 0.))
    return dict(lot=best(lot), date=best(date), all=got)
