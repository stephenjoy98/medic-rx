# Stamp reader

A small network that reads one stamped line (a lot or an expiry date) that ML Kit gets wrong: dots, thin lines, letters pressed in
without ink. It's in MedicRx since 0.7.0, beside today's reading: `app/src/main/assets/stamps.bin` and `scan/StampNet.kt`, `scan/StampRows.kt`.

## Rules (the user's)

- Trained on made-up stamps only. Collecting pictures from people is a later step that needs a mockup and the user's yes.
- The user's photos never go into this repo, into CI or to a service, and are never trained on: they are only for testing. They go in
  `private/`, which git ignores, with `lines.json` (its format is in `test.py`).
- It goes into MedicRx only if it beats today's reading, and the user sees the comparison either way.
- ML Kit stays the reader for everything else. PaddleOCR was turned down. The app never guesses an expiry, and always shows the check page.

## Result of the first version (2026-12-31, without Q)

Whole boxes, the same pictures for both, measured in [training](https://github.com/stephenjoy98/training) (`stamps/test`: 106 made-up boxes in letter
shapes the network never saw, fixed before tuning, read once at the end). Today is MedicRx 0.6.0 on an emulator, up to six pictures a box.

| 106 boxes | both right | wrong lot shown | wrong date shown |
|---|---|---|---|
| MedicRx today | 72 | 13 | 0 |
| this reader alone, from 0.6 sure | 85 | 0 | 0 |
| **this reader from 0.6 sure, else today's** | **100** | 1 | 0 |

- **Use it with today's reading, not in place of it**: on one letter shape of separate round dots (Doto) it alone reads 2 of 16, today's 15.
- Two wrong lots there were just under 0.6 sure, each with a letter missing. The check page stays necessary.
- The one wrong lot is today's. Five of the six boxes missed had no "LOT" or "EXP" found by ML Kit, so there was nowhere to look.
- `stamps.bin` gives the same counts as `net.pt`. Lines cut out by hand (`test.py`): 237 of 240, none sure and wrong.
- Eight real packages of the user's, never trained on: still mixed. Plain ink, white on black and laser marks read well; letters that overlap, clear
  letters pressed into clear plastic and hair-thin marks on shiny film mostly don't, and one half-read date was over 0.9 sure (no valid
  date, so it isn't shown). Some made-up styles were added after seeing the first seven, so only the eighth is a fresh test, and it wasn't read.

## Files

- `stamps.bin`: the model, 257 KB, 8-bit weights. `export.py` writes it, says its format, and has a reader of it in numpy alone, which is what
  the Kotlin does. `check.json`: six lines with the expected answers.
- `read.py`: finds the rows beside "LOT" and "EXP" in a whole picture from ML Kit's words, reads each in five cuts and says which is a lot and
  which a date. Also EXP and LOT on one line, sideways, and with a barcode beside them. Its answers count from 0.6 sure.
- `gen.py` makes the stamps, and `norm` is how a line goes into the network: 32 high, 40 to 400 wide, light and contrast evened out.
  Run it to see 72 of them in `gen.png`. `fonts.sh` fetches the letter shapes it draws with (SIL Open Font License 1.1); it also uses DejaVu and Liberation when installed.
- `net.py`: the network (convolutions only, about 252,700 numbers) and how its answer is read. An O is always `0`, as stamps draw both alike. Q is known since the second version.
- `train.py <minutes> [weights]` trains, or goes on from weights, and writes `net.pt`. `test.py` reads each test line cropped 20 slightly different ways.
  The first `stamps.bin` had 22 minutes and then 40 more with the harder stamps, the one with Q twice 45 more.

Needs Python 3 with numpy, Pillow and torch (the CPU version is enough: about 190 steps of 64 lines a minute on 4 cores). Training isn't
repeatable to the letter.

## Still to do

1. Time it on a phone; the network takes about 15 ms a line in numpy.
   ML Kit's barcode boxes could replace `block`, and a sideways word's angle hasn't been tried with ML Kit's own numbers.
2. The Doto kind of dots, overlapping letters, and fresh real packages.

## What the app asked for

- One model file of at most 1 MB, and whatever runs it adding at most 5 MB to the APK. As the network has convolutions only, plain weights and a
  page of Kotlin may do, with no library; otherwise a `.tflite` file. The licence has to fit GPL-3.0-or-later. Android 8 (API 26) and later,
  offline, under 50 ms a line on a phone. These limits are proposals by the MedicRx chat; say so if they get in the way.
- In: one grey line as `norm` makes it. Out: the text, and how sure it is of its least sure letter. `/`, `-` and `.` count.
- A handful of lines with the expected answer, so that the Kotlin side can be checked against the Python side.
- `scan/LotVote.kt` is where a second reading of a lot would count; the MedicRx chat does that part.

## With a Q: the version in use (the user's choice, 2026-12-31)

`stamps.bin` and `check.json` are this version since then; the first is in commit 18abe87. It knows Q too (last of the letters, so 39 scores a column; 256,654 bytes) and comes with a guard: where a 0
could as well be a Q, the lot isn't sure (`export.doubt`, `read.Q_OR_0`), so today's reading is used.

| Sure from 0.6 | | first version | with Q |
|---|---|---|---|
| 106 test boxes, no Q (the third look at them) | with today's reading for the rest: both right / wrong lot / wrong date | 100 / 1 / 0 | 100 / 1 / 0 |
| the same | alone | 85 / 0 / 0 | 81 / 0 / 0 |
| 112 new boxes, 41 lots with a Q (`stamps/fresh2`) | alone | 61 / 37 / 0 | 85 / 2 / 0 |
| 112 with other print around the stamp, 40 with a Q (`stamps/busy`) | alone | 56 / 29 / 0 | 83 / 2 / 0 |

The guard costs right lots with a 0: without it the version with Q has 84 / 0 / 0 alone on the test boxes, but 9 wrong lots on `fresh2`. On the user's vial it
holds back a lot that's read right. The vial's date and the box are the same with both files. In `fresh2` and `busy` a third of the lots have a Q, far
more than on real boxes. In this table the places of "LOT" and "EXP" on them are where they were drawn, not ML Kit's.

The whole app (0.7.0) on emulators, up to six pictures a box, with ML Kit finding the words itself; both right / wrong lot / wrong date:

| | without this reader | with it |
|---|---|---|
| 106 test boxes | 72 / 13 / 0 | 100 / 1 / 0 |
| `fresh2` | 77 / 26 / 1 | 102 / 7 / 0 |
| `busy` | 66 / 31 / 0 | 101 / 8 / 0 |

The app gives the same answers as `read.py` on 811 of 812. At first it was 805: its cut was one pixel too large, a mistake in the port, since mended.
The guard can tip when a row is cut one pixel differently (16 of 404 sure lots, on 448 newly made boxes), as one loose cut out of the five often decides.
The highest, second highest, median, trimmed and geometric mean were tried there at several limits: none was clearly better, so the mean above 0.01 stays.

## How today's reading is measured

ML Kit runs only on Android, so it's measured on CI's emulators: `look_at <box>` in `tools/emulator-smoke.sh` gives the app a picture from
`tools/smoke` in place of the camera (`src/debug`, `DebugScan`), and what it read is in `steps.txt` of the suites `scan` and `boxes`. A box counts as
read when the lot and the date are both right. For real photos, compare with what the user's phone showed: ask the user, don't put them in CI.
