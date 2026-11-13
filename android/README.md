# RSVP Reader — Android

An RSVP (speed-reading) app in Kotlin + Jetpack Compose, styled with
Material 3 (Material You dynamic color or a chosen accent, Light/Dark/System/
OLED themes), integrated with the Android sharesheet.

## Features

- Adjustable words-per-minute, words-per-flash (chunk size), and pause
  behavior (sentence-end, comma, paragraph, long-word).
- ORP (Optimal Recognition Point) pivot-letter highlighting, or "Hold in
  place: First letter" to always anchor the word's first letter instead.
- Font family/size and Light/Dark/System/**OLED (Black)** theme, with
  Material You dynamic color on Android 12+ or a chosen accent swatch (the
  same 9-colour palette as the KDE app) — plus a launcher icon that follows
  Android 13+ Material You icon theming.
- A small curated set of bundled reading typefaces (Atkinson Hyperlegible,
  Literata, Lexend — see **Bundled fonts** below) alongside the generic
  sans/serif/monospace picker, both previewed in their own typeface in
  Settings, and a fullscreen single-column Focus mode.
- Settings shows a **live preview** of the flashed word as font size,
  pivot column, and vertical position change, and a **"Reset to
  defaults"** button.
- Arrow-button navigation skips by **sentence** (tap) or **paragraph**
  (hold) instead of a single chunk — much faster to skim with.
- A reading library/history (Room), with resume-from-where-you-left-off
  and each row showing time left to finish at the current WPM (e.g.
  "12:30 (40%)") rather than a raw word count.
- Article extraction when the shared content is a URL, via
  [Readability4J](https://github.com/dankito/Readability4J) — a faithful
  Kotlin port of Mozilla's Readability.js — with the old hand-rolled
  jsoup heuristic kept as a fallback.
- **EPUB and DOCX files**: "Open with → RSVP Reader" from a file manager
  (`ACTION_VIEW`), the in-app file button, or share a file into the app
  (`ACTION_SEND` + `EXTRA_STREAM`). Both formats are unzipped and flattened
  to paragraphs with `java.util.zip` + jsoup — no ebook library.
- **Sharesheet integration**: share a link or selected text from any app
  (browser, etc.) into RSVP Reader via `ACTION_SEND`, or select text
  anywhere and pick "RSVP Reader" from the text-selection toolbar
  (`ACTION_PROCESS_TEXT`).
- **Reader display**: a fixed on-screen pivot column (the flashed word's
  first/ORP letter holds still; the word grows around it) with adjustable
  pivot position and vertical placement, a `FocusFrame` guide (rules + tick +
  inline progress bar), a dimmed preview of the words up to the next
  sentence end, and "N words left" alongside the time estimate.
- **EPUB chapter navigation**: table of contents parsed from the EPUB (EPUB3
  `<nav epub:type="toc">`, else the EPUB2 NCX), with `#fragment` anchors
  resolved to exact word positions and front-matter (cover/title
  page/copyright/etc.) skipped so reading starts at the first real chapter.
  A two-level chapter list (Settings-reachable "Chapters" screen, grouping
  numbered chapters under their "Part"), plus a scrollable "Normal view" of
  the whole document with tap-a-paragraph-to-seek and in-text search, both
  opened in sync with the reader's current position.
- Keeps the screen awake while actively playing and saves the reading
  position on pause, app-background, or navigating away.
- **Read aloud**: Android text-to-speech speaks the text while it flashes,
  and the flashed word follows the voice (speech rate tracks the WPM
  setting). Headphones button in the reader toolbar, or Settings → Reading.
- Every library card has a ⋮ menu: **Remove from library** for a book (the
  file itself is never touched), **Delete** for an article or pasted text,
  as in the KDE app; rows also swipe away. Both are undoable. **Select**
  (header button, the ⋮ menu, or a long-press) starts batch selection: tap
  cards to toggle, then Select all / Remove from the floating bar; back
  leaves it.

## Project layout

```
android/
  settings.gradle.kts     includeBuild("engine"), include(":app")
  engine/                 plain Kotlin/JVM module: the RSVP engine, tokenizer,
                           URL article extraction (Readability4J), EPUB/DOCX
                           document extraction, settings/session models.
                           No Android dependency at all.
  app/                    the actual Android app: Compose UI, Room, DataStore,
                           the manifest with the sharesheet / process-text /
                           VIEW (.epub/.docx) intent filters, depends on `engine`.
    src/main/kotlin/.../ui/screens/     LibraryScreen, ReaderScreen, SettingsScreen,
                                          DocumentView (scrollable normal view + search)
    src/main/kotlin/.../ui/components/  WordDisplay, FocusFrame, PlaybackControls,
                                          ChapterDrawer (two-level table of contents)
    src/main/kotlin/.../data/           SettingsRepository (DataStore), LibraryRepository
                                          + LibraryDatabase (Room, with a v1->v2 migration
                                          for the chapter columns)
```

`engine` is a separate composite Gradle build specifically so it (and only
it) can be built and unit tested without the Android Gradle Plugin or any
AndroidX artifact — see **Verification status** below for why that split
exists.

## Building

```
cd android
./gradlew assembleDebug     # or: gradle assembleDebug
```

Requires the Android SDK (compileSdk 36) and network access to Google's
Maven repository (`dl.google.com` / `maven.google.com`) for the Android
Gradle Plugin and AndroidX artifacts.

Dependency versions (`app/build.gradle.kts`, `build.gradle.kts`) are pinned
to specific releases rather than left to the Compose BOM's default —
`androidx.compose.material3:material3:1.4.0` is declared explicitly because
Material 3 Expressive (`MaterialExpressiveTheme`) was still `internal` there;
the app currently themes with the stable `MaterialTheme` instead (see
`ui/theme/Theme.kt`). Bump to a newer `material3` release (and switch to
`MaterialExpressiveTheme`) once Expressive graduates out of alpha.

## Bundled fonts

`app/src/main/res/font/` bundles static Regular/Bold instances of three
open-source reading typefaces, selectable in Settings → Reader font:

- **Atkinson Hyperlegible Next** — Braille Institute of America.
- **Literata** — Google Fonts reading serif (a static 18pt/Regular+Bold
  instance cut from the variable font with `fonttools varLib.instancer`,
  since Google Fonts ships it only as a variable `[opsz,wght]` font).
- **Lexend** — Bonnie Shaver-Troup / Thomas Jockin (reading-fatigue-oriented
  sans), similarly instanced from its variable `[wght]` font at 400/700.

All three are licensed under the SIL Open Font License 1.1; the license
texts are bundled as-is at `app/src/main/assets/licenses/`. Total footprint
is roughly 830 KB across the six files.

## Verification status

**`engine`** is a plain Kotlin/JVM Gradle project (Kotlin, kotlinx-coroutines,
kotlinx-serialization, Jsoup, OkHttp, JUnit 5) with no Android dependency, and
is fully built and unit tested:

```
cd android
./gradlew :engine:test     # RSVP engine, tokenizer, seek/chapters, article + document extraction
```

As of the post-`v0.1.4` feedback fixes this is 71 JUnit 5 tests across 9
suites: `RsvpTokenizerTest`, `RsvpEngineTest`, `RsvpMetricsTest`,
`RsvpSeekTest`, `RsvpSkipTest`, `ChapterModelTest`, `ArticleExtractorTest`,
`DocumentExtractorTest`, `RsvpSettingsTest`. The `DocumentExtractor`/`ChapterModelTest` tests build
EPUB/DOCX fixtures in memory with `ZipOutputStream` and cover title/body
extraction, spine order, NCX and EPUB3 nav table-of-contents parsing,
`#fragment` anchor resolution, the front-matter skip heuristic, and clean
failure on malformed input.

**`:app`** (the actual Android app — Compose UI, Room, DataStore) builds a
debug APK and passes lint in this repo's own toolchain (JDK 21, Gradle 8.14,
`compileSdk`/`platforms;android-36` + `build-tools;36.0.0`):

```
cd android
./gradlew :app:assembleDebug   # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:lintDebug       # 0 errors
```

**Not done: installing or running the app on a device or emulator.** No
Android device/emulator is available in this environment, so the Compose UI,
Room persistence (including the v1→v2 chapter-column migration), DataStore
settings, keep-screen-awake, immersive Focus mode, Material You/accent
theming, bundled-font rendering, sharesheet/file-open flows, and the EPUB
chapter navigation are all built and reviewed but **runtime-unverified** —
install the built APK on real hardware before relying on it. This mirrors
the KDE app's own situation (built + unit tested here, click-tested by the
user under a real desktop session).
