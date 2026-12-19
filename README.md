<h1 align="center">RSVP Reader</h1>

<p align="center">
  <b>A speed-reading app that flashes text one chunk at a time.</b><br>
  For <b>Android</b> and <b>Fedora KDE (Plasma)</b>. Rapid Serial Visual Presentation, in the spirit of the Reedy app.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-GPLv3-blue" alt="GPL-3.0-or-later license">
  <img src="https://img.shields.io/badge/Android-Compose-3ddc84" alt="Android">
  <img src="https://img.shields.io/badge/KDE-Qt%206-1d99f3" alt="KDE">
</p>

<p align="center">
  <img src="docs/images/library-kde.png" width="760" alt="The KDE app's Library page, with a Continue reading card and the saved documents as cards">
</p>

<p align="center">
  <img src="docs/images/reader-kde.png" width="760" alt="The KDE app's reader, flashing one word at a time with the focus letter highlighted, and the speed and playback controls below">
</p>

<!-- TODO screenshots: docs/images/reader-android.png and docs/images/library-android.png (need an Android emulator) -->

## Features

- **Speed and chunk size** you control, with an ORP pivot letter held in a fixed column.
- **Pause tuning** for sentences, commas, paragraphs and long words.
- **A reading library** that remembers where you stopped and shows your time left.
- **Read almost anything:** plain text, web articles, `.epub`, `.docx` and `.html` (plus `.txt` and `.md` on KDE). EPUBs get chapter navigation and a scrollable normal view with search.
- **Themes and fonts:** system, light, dark and black (OLED), accent colours and reading fonts, in Material 3 Expressive.
- **Focus mode** hides everything but the words.
- **Two native apps** with the same features: Kotlin and Jetpack Compose on Android, C++20 and Qt 6 Quick on KDE. Details in [`android/README.md`](android/README.md) and [`kde/README.md`](kde/README.md).

> What has and hasn't been run on real hardware is listed under *Verification status* near the bottom.

## Android vs. KDE

| | Android | Fedora KDE |
|---|---|---|
| Stack | Kotlin, Jetpack Compose, Material 3 Expressive | C++20, Qt6 Quick, Material 3 Expressive (`kde/qml/M3E`) |
| Get text *in* | Sharesheet (`ACTION_SEND`), text-selection toolbar (`ACTION_PROCESS_TEXT`), "Open with" + in-app picker for files | Drag & drop, CLI arg, "Open With" from Dolphin, in-app file picker, clipboard-read from the tray |
| Input formats | Plain text, web URL, `.epub`, `.docx`, `.html` | Plain text, web URL, `.epub`, `.docx`, `.html`, `.txt`/`.md` |
| Article extraction | [Readability4J](https://github.com/dankito/Readability4J) (in-process) | bundled [`readeck/go-readability`](https://codeberg.org/readeck/go-readability) CLI, C++ heuristic fallback |
| Styling | Material 3 Expressive, Material You dynamic color or a preset accent | Material 3 Expressive, colours built from the Plasma accent (or a preset), Plasma light/dark and animation speed |
| Details | [`android/README.md`](android/README.md) | [`kde/README.md`](kde/README.md) |

EPUB and DOCX are both ZIP-of-XML, so ingestion is "unzip, walk the XML, emit blank-line-separated paragraphs". Android uses `java.util.zip` and jsoup, KDE uses a vendored [miniz](https://github.com/richgel999/miniz) and `QXmlStreamReader`. Neither adds a heavyweight ebook library.

<details>
<summary><h2>Why two separate codebases</h2></summary>

The KDE app could have been a Kotlin/Compose-Multiplatform port sharing
code with Android, at the cost of only approximating Plasma's look. Native
C++/Qt6 was chosen instead so it is a real desktop app (portal file
dialogs, the tray, D-Bus screensaver inhibition, the Plasma accent and
animation settings), with both apps now sharing one Material 3 Expressive
design rather than one codebase. The tradeoff is that the RSVP engine, settings model,
tokenizer, and the EPUB/DOCX/article extraction layer are implemented
twice (once in Kotlin under `android/engine/`, once in C++ under
`kde/src/`), kept intentionally close in design so the two apps behave the
same way, but with no shared code. The one deliberate asymmetry is web
article extraction: Android runs Readability4J in-process, while KDE builds
and bundles the `go-readability` CLI at build time (Go toolchain required)
and shells out to it, keeping its hand-rolled C++ heuristic as the
fallback.

</details>

<details>
<summary><h2>Verification status (read this before assuming it works)</h2></summary>

This was built inside a sandboxed Ubuntu container with no Android SDK, no
KDE Frameworks 6, and network access that blocked Google's Maven repo
(`dl.google.com`). Given those constraints, here's what was **actually**
compiled and unit tested versus what was written and reviewed but not
build-verified:

- ✅ **`android/engine/`** — the pure-Kotlin RSVP engine, tokenizer, article
  and EPUB/DOCX extraction, chapter/TOC model. Real `gradle test`, 71
  passing JUnit 5 tests across 9 suites (added `RsvpMetricsTest`,
  `RsvpSeekTest`, `ChapterModelTest`, `RsvpSettingsTest` for the `v0.1.4`
  reader-UX port and `RsvpSkipTest` for the post-testing feedback round),
  zero warnings.
- ✅ **`kde/` core library** (`RsvpEngine`, `RsvpTokenizer`, `ArticleExtractor`,
  `DocumentExtractor`, `LibraryModel`, `SettingsStore`, `ScreenInhibitor`,
  `Chapter`, `SingleInstanceGuard`, `NotificationHelper`) — real
  `cmake --build` + `ctest`, 11 QtTest suites, all passing, clean under
  `-Wall -Wextra`. Buildable with `-DBUILD_QML_UI=OFF` wherever Qt6 is
  available, KDE Frameworks or not.
- ✅ **`kde/qml/` + `kde/src/main.cpp`** (the Kirigami desktop shell) —
  now built, packaged (`cpack -G RPM`), and run on a real Fedora KDE
  machine (Qt 6.11, KF6 Kirigami 6.29). The `v0.1.4` reader-UX overhaul
  (fixed pivot, focus frame, themes, font picker, focus mode, EPUB chapter
  navigation, scrollable normal view + search) was spot-checked per batch
  under Plasma but not click-tested end to end in one sustained session —
  see [`CLAUDE.md`](CLAUDE.md).
- ⚠️ **`android/app/`** (the actual Android app: Compose UI, Room, DataStore,
  the manifest) — builds a debug APK and passes lint (AGP 8.11.2, Kotlin
  2.2.21, JDK 21) with the same `v0.1.4` reader-UX feature set as the KDE
  app (fixed pivot, focus frame, OLED theme + accent + bundled fonts, Focus
  mode, EPUB chapter navigation + normal view + search) — ported per
  [`android/README.md`](android/README.md#verification-status). **Not yet
  installed or run** on a device/emulator; no Android hardware available in
  this environment.

Each subproject's README has the exact commands to build and verify the
unverified half yourself (an Android SDK + network to Google's Maven for
the app; `kf6-kirigami-devel` and friends on real Fedora for the desktop
shell). **[`CLAUDE.md`](CLAUDE.md)** has the concrete step-by-step for
finishing that verification and cutting a release (APK + RPM) from a
machine that actually has that tooling.

</details>

## License

GPL-3.0-or-later, see [`LICENSE`](LICENSE).
