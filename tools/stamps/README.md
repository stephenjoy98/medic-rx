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
4. For the app: a model file as small as possible with a way to run it on Android 8 and later, and its licence. `scan/LotVote.kt` is where a
   second reading would count.
