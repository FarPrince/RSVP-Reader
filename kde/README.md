# RSVP Reader — Fedora KDE (Plasma)

A native C++/Qt6/Kirigami RSVP (speed-reading) app. It gets Breeze/Plasma
theming for free by using real Kirigami widgets and colors — there's no
custom theme code to keep in sync with Plasma.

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
- Theme options — **System / Light / Dark / Black (OLED)** applied to the
  reading surfaces — plus an independent accent colour, on top of the
  Breeze/Plasma chrome you get for free from Kirigami.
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
sudo dnf install cmake extra-cmake-modules gcc-c++ golang \
  qt6-qtbase-devel qt6-qtdeclarative-devel kf6-kirigami-devel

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
clean failure on non-zip / missing-part input. The Kirigami/QML desktop
shell (`src/main.cpp`, `src/DocumentLoader.*`, everything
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
  `HtmlText` (shared HTML→text helpers), `DocumentExtractor` (EPUB/DOCX),
  `ExternalReadability` (`go-readability` subprocess), `SingleInstanceGuard`,
  `NotificationHelper`, `TrayIcon` round out the platform integration.
  `DocumentLoader` (linked into the executable, not the core lib) is the one
  entry point that classifies raw input — URL, file, or text — and routes it.
- `src/third_party/` — vendored [miniz](https://github.com/richgel999/miniz)
  (single-file ZIP reader/writer, MIT), used only by `DocumentExtractor`.
- `qml/` — Kirigami UI: `Main.qml` (window + navigation + drop handling +
  theme override + resume/keep-awake), `LibraryPage.qml` (+ "Open file…"
  dialog), `ReaderPage.qml`, `SettingsPage.qml`, `WordDisplay.qml`
  (fixed-pivot `TextMetrics` layout), `FocusFrame.qml` (guide rules + tick
  + progress bar), `ThemePalette.qml` (the four reader palettes),
  `DocumentView.qml` (scrollable normal view + search), `ChapterDrawer.qml`
  (two-level table of contents).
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
