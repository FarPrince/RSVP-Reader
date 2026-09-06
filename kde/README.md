# RSVP Reader — Fedora KDE (Plasma)

A native C++/Qt6/Kirigami RSVP (speed-reading) app. It gets Breeze/Plasma
theming for free by using real Kirigami widgets and colors — there's no
custom theme code to keep in sync with Plasma.

## Features

- Adjustable words-per-minute, words-per-flash (chunk size), and pause
  behavior (sentence-end, comma, paragraph, long-word).
- ORP (Optimal Recognition Point) pivot-letter highlighting.
- Font family/size settings.
- A reading library/history backed by SQLite, with resume-from-where-you-left-off.
- Heuristic article extraction when you give it a URL (strips nav/ads,
  guesses the main body text — not a full Readability port).
- Paste text, drag a link or text onto the window, `rsvp-reader some-text-or-url`
  from the CLI, or "Open With → RSVP Reader" on a `.txt` file from Dolphin —
  a second launch forwards its argument to the already-running window instead
  of opening a duplicate.
- A Plasma tray icon (Show / Read Clipboard / Quit) and a desktop
  notification when a reading session finishes.

## Building on Fedora

```
sudo dnf install cmake extra-cmake-modules gcc-c++ \
  qt6-qtbase-devel qt6-qtdeclarative-devel kf6-kirigami-devel

cmake -B build
cmake --build build -j$(nproc)
./build/rsvp-reader
```

To install system-wide (binary, `.desktop` launcher, AppStream metadata, icon):

```
sudo cmake --install build
```

## Packaging an RPM

```
sudo dnf install rpm-build   # if not already present
cd build
cpack -G RPM
rpm -qip rsvp-reader-*.rpm   # sanity-check the metadata
```

The `CPack`/RPM config (`kde/CMakeLists.txt`, bottom of the `BUILD_QML_UI`
block) was smoke-tested end-to-end in this project's own sandbox — a real
`rpmbuild` run producing a valid `.rpm` with correct name/version/license/
summary — but only against a throwaway executable, since the real
`rsvp-reader` target needs the KF6 build above to succeed first. Build and
package the real thing on Fedora before trusting it further.

## Building just the core library + tests (no KDE Frameworks needed)

The RSVP engine, tokenizer, article extractor, settings store, library
model, single-instance guard, and notification helper depend only on Qt6
Core/Network/Sql/DBus — not on KDE Frameworks or even QtQml/QtWidgets. This
is the mode used to develop and unit-test this project in environments
without KF6 available:

```
sudo apt install cmake extra-cmake-modules qt6-base-dev qt6-base-dev-tools \
  libqt6sql6-sqlite   # Debian/Ubuntu equivalent

cmake -B build -DBUILD_QML_UI=OFF
cmake --build build -j$(nproc)
ctest --test-dir build --output-on-failure
```

**This is exactly how this project's own core logic was verified** — the
`RsvpTokenizer`/`RsvpEngine`/`ArticleExtractor`/`LibraryModel` test suite
(26 assertions across 4 QtTest executables) passes with `-Wall -Wextra` and
no warnings. The Kirigami/QML desktop shell (`src/main.cpp`, everything
under `qml/`) is written against the current KF6 Kirigami QML API but has
**not** been build- or run-verified anywhere in this repo's own tooling —
this sandbox's Ubuntu base only has KF5's Kirigami2 available via apt, not
KF6, and there's no real Plasma session to check the visuals against
either. Build and run it on an actual Fedora KDE machine (per the section
above) before relying on it; if something in `qml/` doesn't compile against
your KF6 version, the C++ side (`src/*.cpp`) is the verified, trustworthy
part to debug from.

## Project layout

- `src/` — C++. `RsvpTokenizer`/`RsvpChunk`/`RsvpSettings` are plain
  Qt6-only logic; `RsvpEngine` is the QObject-based stateful player exposed
  to QML; `LibraryModel`, `SettingsStore`, `ArticleExtractor`/`ArticleFetcher`,
  `SingleInstanceGuard`, `NotificationHelper`, `TrayIcon` round out the
  platform integration.
- `qml/` — Kirigami UI: `Main.qml` (window + navigation + drop handling),
  `LibraryPage.qml`, `ReaderPage.qml`, `SettingsPage.qml`, `WordDisplay.qml`.
- `tests/` — QtTest suites for everything in `src/` that doesn't need KF6.
- `packaging/` — `.desktop` file, AppStream metadata, app icon.

## Known limitations (by design, documented rather than hidden)

- `ArticleExtractor` is a hand-rolled heuristic HTML scanner (see the doc
  comment in `src/ArticleExtractor.h`), not a full HTML5 parser or a
  Mozilla-Readability port. It does not decode numeric HTML entities
  (`&#233;`), and it can mis-pick the "main" content block on unusual page
  layouts.
- No KDE Purpose share-plugin (would let other Plasma apps' "Share" menu
  target this app directly) — the CLI-arg / drag-and-drop / clipboard paths
  cover the same need with less KDE-specific plumbing. A Purpose plugin is a
  reasonable follow-up.
- Settings persist via `QSettings` (a plain INI file), not `KConfigXT` — it
  keeps the core library KF6-independent and unit-testable; migrating to
  KConfigXT later would only touch `SettingsStore`.
