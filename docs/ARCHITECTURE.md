# How MedicRx fits together

One Android module (`app`), package `io.github.stephenjoy98.medicrx`, in Kotlin with Jetpack Compose and Material 3. No
dependency injection and no navigation library: a small page stack, and singletons (`object`s) that hold state as `StateFlow`s.

```
app/src/main/java/io/github/stephenjoy98/medicrx/
├── MedicRxApp.kt   Application: starts the settings, the store and the background jobs
├── scan/           Codes (barcodes, GS1, what's private), LabelText (print → date, lot, DIN), Layout (which
│                   value belongs to which word, by where it's printed), ScanSession (one scan)
├── lookup/         ProductLookup (barcode services, swappable), UpcItemDb, HealthCanada, Titles
├── store/          MedPackage and Use (Room entities), Meds (database, pictures), Pictures (resizing, loading),
│                   Kind (the drawn icons), PackageJson (a package as text, for the backup)
├── cloud/          FirebaseGate (is it set up?), Account (Google sign-in), Backup (Firestore), SyncWorker (by itself)
├── remind/         Reminders (what's due, notifications), ReminderWorker, LaterReceiver
├── data/           Prefs (settings)
├── update/         Self-update from GitHub releases
└── ui/             Screens; Draft (a package being checked); Theme feeds the settings to app-common's AppTheme

app/src/debug/      DebugScan: reads pictures in place of the camera, for the smoke test (release has an empty one);
                    TestFirebase: a Firebase of the test's own
app-common/         Git submodule, Gradle module :common: theme, tiles, About parts, dock, haptics, every ic_* icon
```

## Pages

`ui/MainActivity.kt` keeps a stack of `Page`s, saved as text keys. `open(page)` pushes, back pops (predictive back). To add one:
add it to `Page`, give it a key in `PLAIN`, and draw it in the `when`. Notifications open pages by the same keys
(`openIntent(context, "package:<id>")`).

## Scanning

1. `ScanScreen` sends camera frames to ML Kit, one at a time, on the phone. Step 1 looks for barcodes, step 2 for words.
2. `Codes.read` decides what a barcode is. **Only a `Code.Product` can be looked up.** Code 128 and Data Matrix are what
   pharmacies print too, so those count only when they follow GS1 to their last character and hold a valid GTIN. Everything else,
   and numbers GS1 leaves to shops, becomes `Code.Private`, which doesn't carry the number at all.
3. When a word such as LOT or EXP has nothing beside it, there may be a stamp of separate dots, which ML Kit doesn't see. `Stamp`
   (pure Kotlin) cuts out what's beside the words, sets it straight, joins the dots and draws its rows apart; ML Kit reads that
   picture, and what it finds goes back to its place on the box. `Readers` in `ui/ScanScreen.kt` runs these steps off the main thread.
   `Layout.text` puts values stamped away from their words back with them, then `LabelText.read` finds the date. It must follow a word such as EXP, and be readable in one way only. Two frames in a row must
   agree before `ScanSession` takes it. A date with only a month means its last day, as does day 00 in GS1.
   What may be a lot goes to `ScanState.lotAsk` and becomes the lot only through `onLot(true)`; left unanswered, the form shows it in
   yellow. `ScanState.missing` decides what the camera asks for next.
4. `ScanSession` first looks among the packages already here, then asks `Lookups.products` and `HealthCanada`.
5. `ScanSession.draft()` makes a `Draft` that says where each value is from; `FormScreen` shows it. `Draft.needs` are the boxes shown in yellow, and
   `Draft.canSave` is false without an expiry date. Only Save calls `Meds.save`.

## Pictures

`PictureSheet` offers the four ways. A photo (through `FileProvider`, `res/xml/files.xml`), one of the phone's pictures and one from
the web (`FindPictureScreen`, a WebView on Google Images whose long press downloads the picture) all go through `CropSheet`. An icon is
a `Kind` drawn in a colour (`IconScreen`). All of them end as a JPEG in `cache/drafts/`, `Draft.picture`, so the database doesn't know
the difference.

## Swiping

`SwipeCard` holds a card open at 104 dp on either side with one button; the swipe never acts by itself. Screen readers get the
button as an action of the card.

## Swapping the barcode service

Implement `ProductLookup` and set it in `Lookups.products`. **No API key may be in the app or this repo**: an APK can be unpacked.
A service with a key needs a small server of ours in between that holds it.

| | UPCitemdb (used) | Go-UPC |
| --- | --- | --- |
| Key | None on its free plan | Required, so it needs our own server |
| Free use | About 100 lookups a day for each network address | Check its current plans |
| Tried with Pepcid AC (062600388926) | Not confirmed: the daily limit was already used up where it was tried | Not tried: no key |

## Storage

- `databases/medicrx.db` (Room): `packages`, one row per package at home, and `uses`, every change to a count. Expiry dates are
  ISO text (`2028-09-30`). Each version's shape is in `app/schemas`. Raise the version with a migration, never a destructive one.
- `files/pictures/`: one JPEG per package that has a picture. `cache/drafts/`: pictures not saved yet, emptied at start.
- Preferences `medicrx`: settings.

## Backup

Optional: only in a build with `app/google-services.json`, and only once signed in. Firestore, all under `users/{uid}`, which
`firestore.rules` opens to that person alone:

- `packages/{id}`: `j` the package with its history (`PackageJson`), `u` when it last changed, `p` the picture the backup has, `b` its size.
- `files/{picture}__{n}`: pictures in parts of up to 900 KB, since a document can be 1 MiB at most and Cloud Storage isn't free.

`Backup.backUp` reads `packages` and sends what's newer here; a picture goes before its package, and an old one is removed last.
Packages deleted here are remembered (`Prefs.pendingDeletes`) and deleted there next time. It's a backup, not a sync: what's
newer in the cloud only comes here by restoring, and `Meds.deleteAll` doesn't touch the cloud. `SyncWorker` runs at the chosen frequency, 20 s
after a change, and when the app opens. Reading is always from the server, as Firestore's cache may be empty without a connection.

## Reminders

`ReminderWorker` runs daily at the chosen time; opening the app catches up if the phone put it off. Low stock is also checked
right after a count changes. `Reminders.due` decides, and `quiet_*` on the package makes each reminder come once: a new date or a
refill resets them. With names hidden, the notifications are `VISIBILITY_SECRET` and only the summary, which has no names, shows
on the lock screen.

## Adding a feature

1. A mockup, approved, for anything people see.
2. The code, a line in `FEATURES` (`ui/AboutScreen.kt`), a version bump in `gradle.properties` with its CHANGELOG entry, README.
3. New settings go inside a section's page, never on the first one.
4. Taps in the suite of `tools/emulator-smoke.sh` they belong to.

## Tests

`./gradlew testDebugUnitTest` covers barcodes, print, the services' answers, marks and reminders. CI
(`.github/workflows/android.yml`, app-common's `docs/CI.md`) runs four smoke test suites on emulators (scan, medicines, app, backup) and
puts their pictures on the `ci-screenshots` branch. The smoke test asks UPCitemdb about one ordinary
product, and `tools/fake_health_canada.py` in place of Health Canada, Google Images and GitHub's releases, whose first answer there is an error on purpose. The backup suite uses
Firebase's local emulators with the real `firestore.rules`, never the real project: sign-in with a real Google account can only be tried by hand.
`tools/check_firebase.py` checks in CI that the secret fits this app, without printing any of it.
