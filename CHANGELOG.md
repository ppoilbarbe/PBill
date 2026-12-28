# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.4.1] - 2026-12-28

### Added

- Simplified Chinese and Brazilian Portuguese translations of the app and
  of its store description (automatic, pending review)
- Store description: the list of languages is sorted alphabetically in each
  language
- Store screenshots in every app language
- `make store-screenshots` takes the store screenshots of every language
  (`LOCALES="fr-FR …"` to limit them) on the emulator: restarts it, installs
  the signed release APK, then for each language imports the example tab of
  that language and walks through the screens (`tools/store_screenshots.py`)
- Example tab of the store screenshots in every app language
  (`bill-samples/`)

### Changed

- Google Play: every language is installed with the app, not only those of
  the device at install time
- CI: Gradle distribution, plugins and dependencies cached between runs
  (`gradle/actions/setup-gradle`), so that a Maven repository hiccup no
  longer fails the build of a tag
- CI: the text of the "Development build" pre-release gives the build date
  (GitHub keeps showing the date of its first publication)
- Store screenshots in JPEG instead of PNG, also those of
  `make avd-screenshot`
- Example tabs of `bill-samples/` named after the fastlane locale
  (`pbill-london-fr-FR.json`)
- Tab currencies: a warning tells that changing the exchange rate changes the
  balances when reimbursements are recorded in the participants' currency
- Store description: the Android backup, when turned on, is mentioned among
  the ways data leaves the device

### Fixed

- Rotating the device with the member dialog open closed it, and its values
  then replaced those of the next member opened; the dialog now stays open.
  Same for the date pickers
- The member dialog scrolls, so that its dates can be reached in landscape
- A double tap on ✓ saved a new expense or reimbursement twice, and one on
  "Mark paid" could record the reimbursement twice
- A double tap on a button closing a screen could also close the screen below
- Absurd exchange rates and amounts were accepted, then the tab crashed every
  time it was opened: they are now refused, and tabs already holding such a
  rate can be opened again to correct it

## [0.4.0] - 2026-11-28

### Added

- Tab currencies: a tab has the currency of its payments and the currency of
  its participants, with an exchange rate entered either way (1 GBP = x EUR or
  1 EUR = y GBP, the other value follows); when they differ, amounts are also
  shown converted, on screen and in the PDF report. Amounts stay stored in the
  payment currency, so changing the rate loses nothing; existing tabs keep a
  single currency (database migration to version 2)
- Reimbursements are entered in the participants' currency (by default,
  including the suggested ones marked as paid) or in the payment currency;
  their amount is kept in that currency and converted at the current rate in
  the balances
- Backup files (version 2) include the participants' currency, the exchange
  rate and the currency of each reimbursement; version 1 files can still be
  imported
- Privacy policy (`PRIVACY.md`), for the store listings
- Example tabs of the store screenshots in `bill-samples/` (a trip to London,
  in English and in French); `make pull-bill-samples` copies the backups
  `pbill*.json` of the Downloads folder of the device into it, and
  `make push-bill-samples` copies them back to a device, to be imported
- PDF report: the category icon is shown at the start of each expense title;
  a setting (on by default) turns it off
- `make icon-png` renders the icon as shown by Android (rounded corners,
  512 px) into `art/pbill-android.png`
- CI: every push to `main` updates the "Development build" pre-release
  (`dev-build` tag) with the latest APK, downloadable under a fixed name
  (`pbill-dev.apk`); its text is the `[Unreleased]` section of the CHANGELOG

### Changed

- Back on the list of tabs asks to press again, then quits the app instead of
  leaving it in the background
- About screen, README and store listing: PBill shows no notifications
- About screen, README and store listing: description reworked around the
  weights (1.5 for an adult with a child, 0 by default or expense by
  expense) and the simplicity of the app (no ads, no account, no network, no
  special permission, no tracking, nothing running in the background, no
  notifications)
- Settings: the default currency is the default currency of the participants
- Debug build: own application id (`net.cardolan.pbill.debug`) and name
  ("PBill debug"), so that it installs next to the release build; the
  Makefile targets acting on an installed app take `DEBUG=1` for it, and
  `make uninstall-debug` removes it
- README and store listing: tabs described with their two currencies
- Store screenshots retaken in English and in French, with two more (8 and 9)
- Launcher icon source renamed from `art/icon.svg` to `art/pbill-android.svg`

## [0.3.0] - 2026-11-23

### Added

- "Fuel/Energy" expense category, with a fuel pump icon
- "Tolls" expense category (motorway tolls), with a toll booth icon
- Settings: export of every tab to a JSON file (`pbill-<date>.json`, in Downloads
  by default, so it survives the uninstallation of the app) and import of such a
  file; an imported tab replaces the tab with the same id, the others are kept

### Changed

- "Reopen the last tab" reopens the last tab opened even when the app was left
  from the list of tabs; only a deleted tab is not reopened
- Member names are trimmed of every kind of blank (Unicode spaces, zero-width
  characters) and must be unique within a tab

## [0.2.0] - 2026-11-21

### Added

- `make fdroid-check` checks and builds the F-Droid build metadata in the
  fdroiddata clone (`FDROIDDATA`, default `../fdroiddata`)
- `keystore.properties.example`, template of the local release signing
  settings (missing from 0.1.0)

### Changed

- Store listing and README: "deliberately simple" highlighted, and PBill
  "tries to" cover every way of sharing costs

## [0.1.0] - 2026-11-21

### Added

- Initial setup
- GNU GPL v3 license
- Edit a tab: rename it and change its currency (amounts are kept, not
  converted)
- Member participation period: editable start date (by default the day the
  member is added) and optional end date, used to preselect the participants
  of new expenses
- Expense categories, each with its own icon (none by default)
- Confirmation before leaving an expense, tab or member with unsaved changes
- Balances tab: list of the reimbursements made, which can be opened to change
  or delete them
- Fastlane store listing metadata in every app language, and `make store-icon`
  to render its icon
- Release signing with a dedicated key (`keystore.properties` or environment
  variables) and `make release-apk`
- GitHub CI on every push and pull request: tests, Android Lint and release
  APK (kept as a workflow artifact); a version tag also creates the GitHub
  release with the signed APK and the CHANGELOG section of the version
- pixi environment providing fdroidserver (`make tools-fdroid`)
- `make avd-screenshot NAME=…` saves the screenshot into the store listing
- `make avd-clear-data` deletes the app data on the emulator

### Changed

- Expense screen: save (✔) and close (✗) buttons in the top bar instead of the
  bottom button, validation errors in a snackbar
- Tab screen: a "+" button in the top bar replaces the floating buttons
- Reimbursements are no longer listed with the expenses
- Adding a member no longer adds them to the expenses already recorded
- Without a release key, the release build is unsigned (no more debug key),
  as the F-Droid build server expects it; the dependency metadata block is
  left out of the APK
- pre-commit hooks updated

### Fixed

- `make hooks`: markdownlint now runs on the latest LTS release of Node.js
  (installing the latest pre-release failed)
