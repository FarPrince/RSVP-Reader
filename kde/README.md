# RSVP Reader — Fedora KDE (Plasma)

A native C++/Qt6 Quick RSVP (speed-reading) app in **Material 3
Expressive**, built on an adapted copy of
[material-3-expressive-qt](https://github.com/FarPrince/material-3-expressive-qt)'s
`M3E` component module (`qml/M3E/`). It stays a Plasma citizen: colours are
generated from your Plasma accent (settings portal, else `kdeglobals`), it
follows Plasma's light/dark setting and animation speed, and it uses your
desktop font, the portal file dialog, the tray and notifications.

## Features

- Adjustable words-per-minute, words-per-flash (chunk size), and pause
  behavior (sentence-end, comma, paragraph, long-word).
- ORP (Optimal Recognition Point) pivot-letter highlighting, held in a
  **fixed pivot column** so the focus letter never drifts as words change.
- Reedy/Spritz-style **focus frame**: guide rules above and below the word
  band, a centre tick on the pivot column, and a thin inline progress bar.
- Dimmed **trailing-context** preview of the next few words up to the end of
  the sentence, plus a "N words left" readout beside the time estimate.
- On-screen controls for the pivot column position and the word band's
  vertical offset, plus a "Hold in place" choice between the ORP pivot
  letter and always the first letter.
- Arrow-button navigation skips by **sentence** (tap) or **paragraph**
  (hold) instead of a single chunk — much faster to skim with.
- **Focus mode** — a distraction-free fullscreen single-column view
  (toggle from the reader; exits back to the previous window state).
- Theme options — **System / Light / Dark / Black (OLED)** — and either
  the Plasma accent or one of nine preset accents; the whole UI is a
  Material 3 Expressive scheme built from that one colour (vendored
  material-color-utilities, `src/M3Scheme.*`, `src/ThemeBridge.*`).
- Navigation rail (open-file FAB, Library, Reading, Settings); a library of
  cards with a "Continue reading" hero, filter chips and Undo on delete; a
  reader with Flash/Page views, a Contents side panel, a floating toolbar
  and a wavy progress bar with chapter ticks you can drag to seek.
- Reader font picker over every installed family (`Qt.fontFamilies()`),
  with size — Settings shows a **live preview** of the flashed word as
  these and the pivot/vertical controls change, and a **"Reset to
  defaults"** button.
- A reading library/history backed by SQLite, with
  resume-from-where-you-left-off (position saved on pause/finish/close),
  a keep-screen-awake inhibitor while reading, and each row showing time
  left to finish at the current WPM (e.g. "12:30 (40%)") rather than a
  raw word count.
- **EPUB chapter navigation** — the table of contents (EPUB 3 `nav`, else
  EPUB 2 NCX) is parsed into a collapsible two-level chapter drawer;
  reading starts at the first real chapter, skipping front matter.
- A scrollable **normal view** of the whole document: tap a paragraph to
  start RSVP from there, with in-text search that jumps the reader to a
  hit. Opens synced to the reader's current position.
- Article extraction when you give it a URL: the bundled
  [`readeck/go-readability`](https://codeberg.org/readeck/go-readability)
  CLI (a line-by-line port of Mozilla's Readability.js, built from source at
  build time) runs first, with the hand-rolled C++ heuristic as the
  fallback. Toggle in Settings → "Use go-readability for web articles".
- **EPUB and DOCX files**: `rsvp-reader book.epub`, "Open With → RSVP
  Reader" from Dolphin, the in-app "Open file…" button, or drag one onto
  the window. Both are unzipped (vendored miniz) and flattened to
  paragraphs with `QXmlStreamReader` — no ebook library, and the core stays
  KF6-free.
- Paste text, drag a link/text/file onto the window, or
  `rsvp-reader some-text-or-url-or-file` from the CLI — a second launch
  forwards its argument to the already-running window instead of opening a
  duplicate. (Passing a plain file path now reads the *file*; it previously
  tokenised the path string.)
- A Plasma tray icon (Show / Read Clipboard / Quit) and a desktop
  notification when a reading session finishes.

## Building on Fedora

```
sudo dnf install cmake gcc-c++ golang \
  qt6-qtbase-devel qt6-qtdeclarative-devel   # Qt 6.9 or newer

cmake -B build
cmake --build build -j$(nproc)
./build/rsvp-reader
```

The build runs `go install
codeberg.org/readeck/go-readability/v2/cmd/go-readability@v2.1.2` once, so a
**Go toolchain and network access are needed at build time** — the
resulting binary lands at `build/go-readability`, installed to
`<prefix>/libexec/rsvp-reader/` (it links glibc, so the RPM gains a
`libresolv.so.2` require — trivially satisfied). Change the pin with
`-DGO_READABILITY_VERSION=vX.Y.Z`, or skip the bundle entirely with
`-DBUNDLE_GO_READABILITY=OFF` (the app still works, heuristic-only). The
core-library build (`-DBUILD_QML_UI=OFF`, below) never touches Go.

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

The RSVP engine, tokenizer, article extractor, EPUB/DOCX document
extractor, `go-readability` subprocess wrapper, settings store, library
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
`RsvpTokenizer`/`RsvpEngine`/`RsvpMetrics`/`RsvpSeek`/`RsvpSkip`/`ArticleExtractor`/
`DocumentExtractor`/`ChapterModel`/`LibraryModel`/`SettingsStore`/
`ScreenInhibitor` test suite (11 QtTest executables) passes with
`-Wall -Wextra` and no warnings. `DocumentExtractorTest` builds EPUB/DOCX fixtures in memory with
miniz's ZIP writer and asserts title, spine order, tab/`<br>` handling, and
clean failure on non-zip / missing-part input. The QML shell is checked
off-screen with `QT_QPA_PLATFORM=offscreen` and `RSVP_TEST_STEPS` (see
`main.cpp`) against scratch `XDG_CONFIG_HOME`/`XDG_DATA_HOME` dirs, which
drives pages and grabs screenshots without touching a real desktop.

## Project layout

- `src/` — C++. `RsvpTokenizer`/`RsvpChunk`/`RsvpSettings` are plain
  Qt6-only logic; `RsvpEngine` is the QObject-based stateful player exposed
  to QML; `LibraryModel`, `SettingsStore`, `ArticleExtractor`/`ArticleFetcher`,
  `HtmlText` (shared HTML→text helpers), `DocumentExtractor` (EPUB/DOCX),
  `ExternalReadability` (`go-readability` subprocess), `SingleInstanceGuard`,
  `NotificationHelper`, `TrayIcon` round out the platform integration.
  `DocumentLoader` (linked into the executable, not the core lib) is the one
  entry point that classifies raw input — URL, file, or text — and routes it.
- `src/third_party/` — vendored [miniz](https://github.com/richgel999/miniz)
  (single-file ZIP reader/writer, MIT), used only by `DocumentExtractor`.
- `qml/` — Material 3 Expressive UI: `Main.qml` (window, nav rail, page
  fade-through, scheme binding, snackbar, drop handling, resume/keep-awake,
  the `RSVP_TEST_STEPS` driver hook), `LibraryPage.qml`, `ReaderPage.qml`,
  `DocumentView.qml` (Page view + find), `ContentsPanel.qml` (two-level
  table of contents), `SettingsPage.qml`, `FontPicker.qml`,
  `WordDisplay.qml` (fixed-pivot `TextMetrics` layout), `FocusFrame.qml`,
  `Format.js`.
- `qml/M3E/` — the component module (tokens, scheme, buttons, sliders,
  switch, chips, nav rail, floating toolbar, connected lists, dialog,
  snackbar) plus the bundled Material Icons Round font; see its README for
  what changed from the guideline copy.
- `src/third_party/mcu/` — the subset of Google's material-color-utilities
  (Apache-2.0) that builds the schemes. `tools/android-schemes.cpp`
  regenerates the Android app's preset schemes from the same code.
- `src/Chapter.h`, `src/ScreenInhibitor.*` — chapter model + JSON
  round-trip (D), and the D-Bus screensaver inhibitor (B), both in the
  KF6-free core.
- `tests/` — QtTest suites for everything in `src/` that doesn't need KF6.
- `packaging/` — `.desktop` file (with EPUB/DOCX MIME types), AppStream
  metadata, app icon.

## Known limitations (by design, documented rather than hidden)

- `ArticleExtractor` (the *fallback* web-article extractor) is a hand-rolled
  heuristic HTML scanner (see the doc comment in `src/ArticleExtractor.h`),
  not a full HTML5 parser. It does not decode numeric HTML entities
  (`&#233;`), and it can mis-pick the "main" content block on unusual page
  layouts. When `go-readability` builds and runs, it handles the URL path
  and this is only a safety net; EPUB/DOCX never use it.
- The bundled `go-readability` is pinned to `v2.1.2` in `CMakeLists.txt`
  (`GO_READABILITY_VERSION`). Bump it deliberately; `@latest` also works.
- No KDE Purpose share-plugin (would let other Plasma apps' "Share" menu
  target this app directly) — the CLI-arg / drag-and-drop / clipboard paths
  cover the same need with less KDE-specific plumbing. A Purpose plugin is a
  reasonable follow-up.
- Settings persist via `QSettings` (a plain INI file), not `KConfigXT` — it
  keeps the core library KF6-independent and unit-testable; migrating to
  KConfigXT later would only touch `SettingsStore`.
