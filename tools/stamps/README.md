# Stamp reader

A small network that reads one stamped line (a lot or an expiry date) that ML Kit gets wrong: dots, thin lines, letters pressed in
without ink. An experiment: nothing here is in the app yet.

## Rules (the user's)

- Trained on made-up stamps only. Collecting pictures from people is a later step that needs a mockup and the user's yes.
- The user's photos never go into this repo, into CI or to a service, and are never trained on: they are only for testing. They go in
  `private/`, which git ignores, with `lines.json` (its format is in `test.py`).
- It goes into MedicRx only if it beats today's reading, and the user sees the comparison either way.
- ML Kit stays the reader for everything else. PaddleOCR was turned down. The app never guesses an expiry, and always shows the check page.

## Files

- `gen.py` makes the stamps, and `norm` is how a line goes into the network: 32 high, 40 to 320 wide, light and contrast evened out.
  Run it to see 72 of them in `gen.png`.
- `net.py`: the network (convolutions only, 252,650 numbers) and how its answer is read. An O is always `0`, as stamps draw both alike.
- `train.py <minutes>` trains and writes `net.pt`. `test.py` reads each test line cropped 20 slightly different ways.

Needs Python 3 with numpy, Pillow and torch (the CPU version is enough: about 375 steps a minute on 4 cores).

## Known so far (2026-12-31)

- After two minutes it read 6 of 8 lines from the user's real photos, cut out by hand. After about one minute it read 76 of 160 crops of them,
  and 172 of 240 crops of the lines in `tools/smoke`.
- It can be sure and wrong: `497090` read as `49Z090`, 0.99 sure. A wrong lot is worse than none, so count those apart (`sure and wrong`).

## Still to do

1. Better on the shifted, tilted and blurred crops, with hardly any "sure and wrong". Lots are mostly digits, and dates have few
   shapes: that can rule readings out.
2. Find the lines in a whole picture. Here they are cut out by hand; the app has only what ML Kit and `scan/Stamp.kt` find.
3. Compare with today's reading on the same pictures, whole and at several placements: ML Kit's answer changes with the framing.
4. The model file, as below.

## What the app needs

- One model file of at most 1 MB, and whatever runs it adding at most 5 MB to the APK. As the network has convolutions only, plain weights and a
  page of Kotlin may do, with no library; otherwise a `.tflite` file. The licence has to fit GPL-3.0-or-later. Android 8 (API 26) and later,
  offline, under 50 ms a line on a phone. These limits are proposals by the MedicRx chat; say so if they get in the way.
- In: one grey line as `norm` makes it. Out: the text, and how sure it is of its least sure letter. `/`, `-` and `.` count.
- A handful of lines with the expected answer, so that the Kotlin side can be checked against the Python side.
- `scan/LotVote.kt` is where a second reading of a lot would count; the MedicRx chat does that part.

## How today's reading is measured

ML Kit runs only on Android, so it's measured on CI's emulators: `look_at <box>` in `tools/emulator-smoke.sh` gives the app a picture from
`tools/smoke` in place of the camera (`src/debug`, `DebugScan`), and what it read is in `steps.txt` of the suites `scan` and `boxes`. A box counts as
read when the lot and the date are both right. For real photos, compare with what the user's phone showed: ask the user, don't put them in CI.
