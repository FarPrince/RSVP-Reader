# RSVP Reader — Android

An RSVP (speed-reading) app in Kotlin + Jetpack Compose, styled with
**Material 3 Expressive**, integrated with the Android sharesheet.

## Features

- Adjustable words-per-minute, words-per-flash (chunk size), and pause
  behavior (sentence-end, comma, paragraph, long-word).
- ORP (Optimal Recognition Point) pivot-letter highlighting.
- Font family/size and Light/Dark/System/**OLED (Black)** theme, with
  Material You dynamic color on Android 12+ or a chosen accent swatch.
- A small curated set of bundled reading typefaces (Atkinson Hyperlegible,
  Literata, Lexend — see **Bundled fonts** below) alongside the generic
  sans/serif/monospace picker, and a fullscreen single-column Focus mode.
- A reading library/history (Room), with resume-from-where-you-left-off.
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

Dependency versions (`app/build.gradle.kts`, `build.gradle.kts`) were picked
as reasonably current at the time of writing but **not** resolved/verified
against Google's Maven from this environment (see below) — if a version
fails to resolve, bump it to the current stable release from
[developer.android.com](https://developer.android.com/jetpack/androidx/versions)
for the library in question. In particular, `androidx.compose.material3`
is pinned above the Compose BOM specifically to get **Material 3
Expressive** (`MaterialExpressiveTheme`); check for a newer `material3`
release before shipping.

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

**The `engine` module is fully built and unit tested in this repo's own
tooling** — it's a plain Kotlin/JVM Gradle project (Kotlin, kotlinx-coroutines,
Jsoup, OkHttp, JUnit 5, all resolved from Maven Central + the Gradle Plugin
Portal) with no Android dependency:

```
cd android
./gradlew :engine:test     # RSVP engine, tokenizer, article + document extraction
```

The `DocumentExtractor` tests build EPUB/DOCX fixtures in memory with
`ZipOutputStream` and assert title, body text, spine order, surviving
paragraph breaks, and clean failure on non-zip / missing-part input. The
`ArticleExtractor` tests run against the Readability4J-backed `extract()`.

**The `:app` module (the actual Android app — Compose UI, Room, DataStore,
the manifest) has not been compiled in this environment.** Android's own
Maven repository (`dl.google.com`/`maven.google.com`), which the Android
Gradle Plugin and every AndroidX/Compose artifact are hosted on, was
unreachable through this sandbox's network policy (`CONNECT` to
`dl.google.com:443` was rejected with a policy 403) — plain Maven Central
and the Gradle Plugin Portal were reachable, which is what let `engine` get
real build+test coverage, but there was no way to fetch `com.android.tools.build:gradle`
or any `androidx.*`/`androidx.compose.*` package to actually compile `:app`.
The Kotlin in `:app` was written carefully and reviewed manually, and it
consumes the already-tested `engine` module for all the non-trivial logic
(tokenizing, timing, ORP, article extraction), but **build it yourself
(`./gradlew assembleDebug`) before relying on it** — that first real
compile is the one thing this repo's own tooling couldn't do.
