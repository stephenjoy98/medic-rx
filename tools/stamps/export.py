"""Writes the model file the app needs, `stamps.bin`, and `check.json` to try another reader of it against this one.

    python export.py [net.pt]

stamps.bin, little-endian: "STMP", int32 version (1), int32 number of letters, the letters (ASCII), int32 number of layers, then for each layer
7 int32 (in, out, kernel height, kernel width, zeros above and below, zeros left and right, 1 when negatives become 0 after it), 2 int32 (the
largest of how many rows and columns is kept after that; 1, 1 = none), float32[out] scales, float32[out] added, int8[out][in][height][width].
A weight is its int8 x its output's scale. All steps are 1; a pool's step is its size, and a rest that doesn't fill one is dropped.

In: 1 x 32 x W, as gen.norm makes it. Out: (letters + 1) x 1 x W/4, before softmax; 0 is "no letter", then the letters in order.
"""
import base64, json, os, random, struct, sys
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__))

def load(path):
    """(letters, layers) from the file, with numpy alone."""
    b = open(path, 'rb').read(); p = 4; assert b[:4] == b'STMP'
    def ints(n):
        nonlocal p; v = struct.unpack_from(f'<{n}i', b, p); p += 4 * n; return v
    version, n = ints(2); assert version == 1; letters = b[p:p + n].decode('ascii'); p += n; layers = []
    for _ in range(ints(1)[0]):
        i, o, h, w, ph, pw, relu, mh, mw = ints(9); s = np.frombuffer(b, '<f4', o, p); p += 4 * o; add = np.frombuffer(b, '<f4', o, p); p += 4 * o
        k = np.frombuffer(b, 'i1', o * i * h * w, p).reshape(o, i, h, w); p += k.size; layers.append((k * s[:, None, None, None], add, ph, pw, relu, mh, mw))
    assert p == len(b); return letters, layers
def run(layers, x):
    """The network on one line, [32, W]: the scores [letters + 1, W/4]."""
    x = x[None].astype(np.float32)
    for k, add, ph, pw, relu, mh, mw in layers:
        x = np.pad(x, ((0, 0), (ph, ph), (pw, pw))); v = np.lib.stride_tricks.sliding_window_view(x, k.shape[2:], (1, 2))
        x = np.tensordot(k, v, ((1, 2, 3), (0, 3, 4))) + add[:, None, None]
        if relu: x = np.maximum(x, 0)
        c, h, w = x.shape; x = x[:, :h // mh * mh, :w // mw * mw].reshape(c, h // mh, mh, w // mw, mw).max((2, 4))
    return x[:, 0]
def text(letters, scores):
    """(text, how sure): the likeliest at each column, the same one in a row once, "no letter" dropped; sure is the least sure letter's highest."""
    q = np.exp(scores - scores.max(0)); q /= q.sum(0); best = q.argmax(0); out = []; before = 0
    for c, i in enumerate(best):
        if i and i == before: out[-1][1] = max(out[-1][1], float(q[i, c]))
        elif i: out.append([letters[i - 1], float(q[i, c])])
        before = i
    return ''.join(a for a, _ in out), min((s for _, s in out), default=0.)

def doubt(letters, scores):
    """How likely a Q still is where a 0 was read, or a 0 where a Q was: the highest at any of those columns, 0 to 1."""
    if 'Q' not in letters: return 0.
    q = np.exp(scores - scores.max(0)); q /= q.sum(0); best = q.argmax(0); a, b = letters.index('0') + 1, letters.index('Q') + 1
    return float(max((q[j][best == i].max() for i, j in ((a, b), (b, a)) if (best == i).any()), default=0.))

if __name__ == '__main__':
    import torch, torch.nn as nn
    from gen import CH, sample
    from net import Net, decode
    net = Net(); net.load_state_dict(torch.load(sys.argv[1] if len(sys.argv) > 1 else HERE + '/net.pt')); net.eval(); layers = []
    for m in net.modules():
        if isinstance(m, nn.Conv2d): layers.append([m, m.weight.detach().clone(), m.bias.detach().clone() if m.bias is not None else torch.zeros(m.out_channels), 0, (1, 1)])
        # The evening-out after a layer is a scale and a sum, so it goes into the layer.
        elif isinstance(m, nn.BatchNorm2d): f = m.weight.detach() / (m.running_var + m.eps).sqrt(); l = layers[-1]; l[1] = l[1] * f[:, None, None, None]; l[2] = m.bias.detach() - m.running_mean * f
        elif isinstance(m, nn.ReLU): layers[-1][3] = 1
        elif isinstance(m, nn.MaxPool2d): k = m.kernel_size; layers[-1][4] = k if isinstance(k, tuple) else (k, k)
    b = b'STMP' + struct.pack('<2i', 1, len(CH)) + CH.encode('ascii') + struct.pack('<i', len(layers))
    for m, w, add, relu, pool in layers:
        s = (w.abs().amax((1, 2, 3)) / 127).clamp(min=1e-12); pad = m.padding if isinstance(m.padding, tuple) else (m.padding, m.padding)
        b += struct.pack('<9i', m.in_channels, m.out_channels, *m.kernel_size, *pad, relu, *pool) + s.numpy().astype('<f4').tobytes() + add.numpy().astype('<f4').tobytes()
        b += (w / s[:, None, None, None]).round().clamp(-127, 127).numpy().astype('i1').tobytes()
    open(HERE + '/stamps.bin', 'wb').write(b); letters, small = load(HERE + '/stamps.bin')
    r = random.Random(77); same = right = rightsmall = 0; worst = 0.; check = []; N = 400
    for _ in range(N):
        a, t = sample(r)
        with torch.no_grad(): big, sure = decode(net(torch.from_numpy(a)[None, None])[0])
        got, s = text(letters, run(small, a)); same += got == big; right += big == t; rightsmall += got == t; worst = max(worst, abs(s - sure) if got == big else 0)
        if got == t and len(t) > 5 and len(check) < 6: check.append(dict(text=got, sure=round(s, 4), width=a.shape[1], line=base64.b64encode(np.rint(a * 63).astype('i1').tobytes()).decode()))
    # What's in the file is rounded, so the answer kept is the one for the rounded line.
    for c in check: c['text'], s = text(letters, run(small, np.frombuffer(base64.b64decode(c['line']), 'i1').reshape(32, -1) / 63)); c['sure'] = round(s, 4)
    json.dump(dict(about='Made-up lines. line: base64 of int8[32][width], each divided by 63 for the network.', lines=check), open(HERE + '/check.json', 'w'), indent=1)
    print(f'{len(b)} bytes; {N} made-up lines: the same text on {same}, right {right} before and {rightsmall} after; sure differs by {worst:.3f} at most')
