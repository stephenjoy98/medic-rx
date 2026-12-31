"""Counts what read.sh logged against what's on the boxes: table.py <out> <boxes> [set …]. "Wrong" is shown to the person, but not what's on the box."""
import calendar, glob, json, sys
MONTH = {"JA": 1, "0C": 10}
def day(s):
    a, b = s.split("-") if "-" in s else s.split("/")[::-1]; m = MONTH.get(b) or int(b)
    return f"{a}-{m:02d}-{calendar.monthrange(int(a), m)[1]}"
out, boxes = sys.argv[1:3]; got = {}; stamp = []; picture = []
for f in glob.glob(out + "/[0-9]*.txt"):
    for l in open(f, errors="replace"):
        if "DONE " in l:
            name, lot, date, how, n, ms, times = l.strip().split("DONE ")[1].split("|"); got[name[:-4]] = (lot.replace("O", "0"), date, how); stamp.append(int(ms)); picture += [int(t) for t in times.split(",") if t]
for s in sys.argv[3:] or ("test", "fresh2", "busy"):
    rows = {}; missing = 0
    for n, b in json.load(open(f"{boxes}/{s}/boxes.json")).items():
        g = got.get(f"{s}-{n}")
        if not g: missing += 1; continue
        lot, date, how = g; D = day(b["date"]); L = b["lot"]
        for k in (b["style"], "ALL"):
            c = rows.setdefault(k, [0] * 7); c[0] += 1; c[1] += lot == L and date == D; c[2] += lot == L; c[3] += bool(lot) and lot != L; c[4] += date == D; c[5] += bool(date) and date != D; c[6] += bool(date) and date != D and how == "taken"
        if lot != L or date != D: print(f"{s}-{n} {b['style']}: {L} {D}, read {lot or '-'} {date or '-'} ({how})")
    print(f"\n{s:14}boxes  both right  lot right  lot wrong  date right  date wrong  and not asked")
    for k, c in sorted(rows.items(), key=lambda x: x[0] == "ALL"): print(f"{k:14}{c[0]:5}{c[1]:12}{c[2]:11}{c[3]:11}{c[4]:12}{c[5]:12}{c[6]:15}")
    if missing: print(missing, "of them were never read")
    print()
for name, t in (("the stamp reader, last picture of a box", stamp), ("a picture, all of it", picture)):
    t.sort(); print(f"{name}: {t[len(t) // 2]} ms in the middle, {t[len(t) * 9 // 10]} ms for the slowest tenth, on an emulator (not a phone)")
