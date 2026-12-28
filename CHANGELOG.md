# Changelog

Everything that changes in MedicRx, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow
[Semantic Versioning](https://semver.org/).

## [0.1.2] - 2026-12-28

### Added

- **"No day on the box"** when you pick an expiry date, for boxes with only a month: it selects the last day of that
  month, as that's how long the medicine is good.

- **The number of tablets is read off the box**: show the camera the side that says "80 tablets" while it looks for the date.
  Health Canada can't tell, as one DIN covers every size it's sold in.

### Changed

- **Picking an expiry date starts with the year**, then the month, then the day. Swipe sideways on the days to change the month.
- **MedicRx's page on GitHub has a new address**: github.com/stephenjoy98/medic-rx. Updates and the links in About use it.

### Fixed

- **Ingredients no longer go missing on a slow connection**: if Health Canada hasn't answered when you tap Check it, the next page
  asks again, shows that it's asking, and fills them in. If it can't be reached, it says so.
- The clock for the reminders' time of day is in the middle of its pop-up instead of on the left.
- A product name with a strength, like "20 mg tablets", no longer fills in 20 tablets.

## [0.1.1] - 2026-12-28

### Changed

- **Text boxes have a background** now, in the colour of the cards, on every page and in every pop-up.

### Fixed

- Settings, Scanning and lookup: the line under the switch no longer reads as if lookups were off when they're on.

## [0.1.0] - 2026-12-28

The first version.

### Added

- **Scan a package**: point the camera at the barcode for its name, then at the expiry date. The lot and the DIN are read too.
- **Check before saving**: every value says where it came from, and nothing is saved until you tap Save. An expiry date that
  can't be read for sure is left for you to pick.
- **Look up by DIN** in Health Canada's Drug Product Database for every ingredient with its strength. A product can have one
  ingredient, several, or none, like needles.
- **Your medicines**, soonest expiry first, with marks for expired, expiring soon and running low. Search and filter them.
- **Count what's left**: note what you used, on what day, or put the count right. Every change can be undone.
- **Reminders** before a package expires, once it has expired, and when it runs low.
- **Pharmacy labels stay private**: their barcodes are never looked up, saved or sent.
- **Type it in** without the camera, with a picture and notes.
