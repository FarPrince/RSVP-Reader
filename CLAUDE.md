# RSVP Reader — project notes for Claude Code

Two independent, idiomatically-native RSVP (speed-reading) apps sharing a
design, not code:

- `android/` — Kotlin + Jetpack Compose + Material 3 (stable `MaterialTheme`;
  Expressive is still internal in material3 1.4.0).
- `kde/` — C++20 + Qt6 + Kirigami (KDE Frameworks 6).

Full context (feature set, architecture rationale, per-app details) is in
the root `README.md`, `android/README.md`, and `kde/README.md` — read
those first.

## Current status

Both halves now compile for real. The KDE app was built, run, and packaged
on a Fedora KDE machine (Qt 6.11, KF6 Kirigami 6.29). The Android app now
builds a debug APK (AGP 8.11.2, Kotlin 2.2.21, JDK 21) and both apps carry
the same `v0.1.4` reader-UX feature set, but the Android app has not been
installed or run on a device/emulator (no hardware available here).

**KDE reader-UX overhaul → shipped in `v0.1.4` (Sep 2026), KDE only,
Android unchanged.** A four-batch overhaul bringing the KDE reader to
rough Reedy parity, per the approved plan
`replicated-juggling-dijkstra.md`, delivered as four reviewed commits on
`main` (each spot-checked by the user under a real Plasma session before
the next started):

- **A `a928005` — reader display.** Fixed pivot column (the ORP letter no
  longer drifts), `FocusFrame.qml` guide rules + centre tick + inline
  progress bar, dimmed trailing-sentence context, on-screen pivot-column
  and vertical-offset sliders (with type-in %), "N words left" beside the
  time estimate. Tokenizer now sets `RsvpChunk::isSentenceEnd` and pivots a
  multi-word chunk on its first word.
- **B `dfd03f6` + `e6aa8f9` — navigation & persistence.** Idempotent
  `openReader`/`openSettings` (no more stacked pages), reading position
  persisted on pause/finish/close/tray-quit and resumed on a plain
  relaunch, `ScreenInhibitor` (`org.freedesktop.ScreenSaver` D-Bus) keeps
  the screen awake while playing, and the previously-dead
  `SettingsStore::save()` for engine settings is now wired.
- **C `cd0db56` — theming & fonts.** System / Light / Dark / Black (OLED)
  themes applied to the reading surfaces via a `ThemePalette.qml` +
  per-role `Kirigami.Theme` overrides on the reader (not a page-level
  override — that broke the transport icons), an independent accent
  colour, a full `Qt.fontFamilies()` reader-font picker, Settings moved to
  a centred `Kirigami.OverlaySheet`, window geometry remembered (first run
  maximised), and a fullscreen single-column **Focus mode**. Focus-mode
  exit repoints the restore geometry at the work area then
  `showNormal(); showMaximized()` so KWin doesn't flash a windowed frame.
- **D `8578ea3` — document navigation.** EPUB TOC parsing (EPUB 3
  `<nav epub:type="toc">`, else EPUB 2 NCX) → `QVector<Chapter>` with
  global `startWord` indices, `#fragment` anchors resolved to word offsets;
  two-pass front-matter skip so reading starts at the first real chapter.
  `RsvpEngine` gains `sourceText` / `chapters` / `currentChapter` /
  `currentCharOffset` and `loadDocument` / `seekToWord` / `seekToChapter` /
  `seekToCharOffset` — **the engine is the only text→position mapper; QML
  never re-tokenizes.** `LibraryModel` gains `chaptersJson` /
  `firstChapterStartWord` columns via a `PRAGMA table_info`-guarded
  `ALTER TABLE` (nullable, `DEFAULT ''` — the 3-arg `addSession` binds a
  null QString). New `DocumentView.qml` (scrollable normal view: tap a
  paragraph to seek, in-text search, opens synced to the reader position)
  and `ChapterDrawer.qml` (collapsible two-level chapter tree, per-entry
  percent-through-book). Also fixed the library-row delete button (was
  ~12px / invisible): explicit `Layout.preferredWidth/Height` + a
  `Kirigami.Icon { source: "edit-delete" }` content item + bordered
  background.

rsvpcore test count went 5 → 10 suites (added `RsvpMetricsTest`,
`RsvpSeekTest`, `ScreenInhibitorTest`, `SettingsStoreTest`,
`ChapterModelTest`; extended `RsvpTokenizerTest`, `LibraryModelTest`,
`DocumentExtractorTest`); all green, `-Wall -Wextra` clean, full
`-DBUILD_QML_UI=ON` Kirigami build clean. Headless UI grab hooks in
`main.cpp` are env-guarded (`RSVP_TEST_SHOT_DIR`, `RSVP_TEST_GEOMETRY`,
`RSVP_TEST_OPEN_DOCVIEW`, `RSVP_TEST_OPEN_CHAPTERS`). **Not** done by
Claude: a sustained click-through of every path in one Plasma session
(each batch got a user spot-check and targeted screenshot verification via
the real-display `RSVP_TEST_SHOT_DIR` harness — `grabWindow` works under
real KWin but not `QT_QPA_PLATFORM=offscreen`; `kwin_wayland --virtual`
hangs in this environment).

**Android reader-UX port → shipped in `v0.1.4` (Sep 2026), bringing Android
to the same feature set as the KDE overhaul above.** Four batches mirroring
the KDE plan, per the approved plan `foamy-tumbling-moon.md`, delivered as
four commits (not yet pushed/reviewed by the user — Android has no device
here to spot-check against, so verification per batch was build + lint +
unit tests only, explicitly called out as runtime-unverified in each commit):

- **Batch A — reader display.** `RsvpChunk.isSentenceEnd` +
  first-word `orpIndex` for multi-word chunks (same tokenizer change as
  KDE); `RsvpSettings.pivotFraction`/`readerOffsetFraction`; `RsvpEngine`
  gains `wordsRemaining`/`totalWords`/`trailingContext()`. `WordDisplay`
  gets a fixed pivot column via `rememberTextMeasurer()` (measures the
  plain pre-pivot substring + half the pivot glyph, offsets the chunk so
  the pivot sits on a fixed x); new `FocusFrame` Canvas overlay (guide
  rules + tick + progress bar); `ReaderScreen` derives the pivot/vertical
  position from settings and shows "M:SS remaining • N words left";
  `SettingsScreen` gains the two matching sliders.
- **Batch B — persistence & keep-awake.** `KeepScreenOn` composable
  (`FLAG_KEEP_SCREEN_ON` toggled via a `Context.findActivity()` walk, the
  Android analog of `ScreenInhibitor`) driven by `ui.isPlaying`; the reader
  observes the lifecycle and calls `pause()` on `ON_STOP`; `pause()` now
  also persists progress (guarded by a `lastPersistedIndex` so repeat
  writes are skipped); reader/settings navigation uses
  `launchSingleTop`/`popUpTo` so repeated shares don't stack screens.
- **Batch C — theming & fonts.** `AppTheme.BLACK` (OLED) forces the dark
  scheme to true black with a near-white (`0xFFE0E0E0`) foreground;
  `accentArgb` (0 = follow Material You) always wins over dynamic color
  when set; three bundled OFL reading fonts (Atkinson Hyperlegible Next,
  Literata, Lexend) in `res/font/` — Google Fonts ships Literata/Lexend
  only as variable fonts, so their static Regular/700 instances were cut
  locally with `fonttools varLib.instancer` (Literata at `opsz=18`) rather
  than fetched pre-built; `ui/theme/ReaderFonts.kt` maps the three keys to
  `FontFamily`s directly (no XML font-family resource needed). Fullscreen
  Focus mode hides the app bar/controls/footer and the system bars
  (`WindowInsetsControllerCompat`), exited by its own button, a long-press,
  or back — not persisted, mirroring KDE always starting Focus mode off.
- **Batch D — document navigation.** New `Chapter.kt`
  (`@Serializable data class Chapter(title, startWord)` +
  `chaptersToJson`/`chaptersFromJson` via kotlinx.serialization, added as a
  dependency of `engine` only). `DocumentExtractor.extractEpub` now parses
  the EPUB3 `<nav epub:type="toc">` or EPUB2 NCX, resolves `#fragment`
  anchors to word offsets (`htmlToPlainText` gained an
  `anchorWordOffsets` out-param), and runs the same two-pass front-matter
  skip as KDE (an explicit "Chapter/Part" heading wins over an earlier
  substantial-but-unlabelled section). `RsvpEngine` gains
  `sourceText`/`chapters` (via `setDocument`, called right after
  `updateChunks` on a document load — a settings-only re-tokenize leaves
  them alone) plus `seekToWord`/`seekToChapter`/`seekToCharOffset` and
  `currentChapter`/`currentCharOffset` — **the engine is the only
  text→position mapper; Compose never re-tokenizes.** Room bumped to
  `version = 2` with an explicit `Migration(1, 2)` adding
  `chaptersJson`/`firstChapterStartWord` columns (`NOT NULL DEFAULT`,
  cleaner than KDE's `PRAGMA` probe since Room requires a registered
  migration or it throws on the schema bump). New `DocumentView.kt`
  (scrollable normal view: tap a paragraph to seek, in-text search, opens
  synced to `currentCharOffset`) and `ui/components/ChapterDrawer.kt` (a
  two-level chapter tree grouping numbered chapters under a "Part",
  rendered as its own nav destination rather than an overlay drawer — a
  deliberate Android-idiom adaptation of the KDE `OverlayDrawer`, since the
  app already treats Settings the same way). The existing
  `Icons.Default.Delete` library-row button already rendered fine on
  Android — the invisible-button bug KDE hit was Kirigami-specific, no fix
  needed there.

`engine` test count went from the pre-overhaul baseline to 65 across 8
suites (added `RsvpMetricsTest`, `RsvpSeekTest`, `ChapterModelTest`,
`RsvpSettingsTest`; extended `RsvpTokenizerTest`, `RsvpEngineTest`,
`DocumentExtractorTest`); all green. `versionCode` bumped to 5 /
`versionName "0.1.4"`. **Not** done by Claude: installing/running on a
device or emulator — every Compose visual, Room migration-at-runtime,
keep-screen-on, immersive Focus mode, Material You/accent rendering, and
bundled-font rendering is unverified beyond compiling and a code review.

**EPUB/DOCX + article-extraction work → shipped in `v0.1.3` (Sep 2026;
`v0.1.1` and `v0.1.2` were pulled — the installed binary wouldn't launch, then couldn't open anything; see the
QTP0001 fix below)** — adds `.epub`/`.docx` ingestion to both apps, in-app
file pickers, OS file-type association, and upgrades URL extraction
(Android → Readability4J in-process; KDE → bundled `go-readability` CLI
built from source, C++ heuristic kept as fallback). Verified on the Fedora
build box: `./gradlew :engine:test` (Android engine, incl. new
`DocumentExtractorTest`) green; `./gradlew :app:assembleDebug` (versionCode
4 / 0.1.3) + `:app:lintDebug` clean (0 errors); KDE full
`-DBUILD_QML_UI=ON` build with Go 1.26 present — `go install
…/go-readability@v2.1.2` runs, `rsvp-reader` + the bundled binary build,
`ctest` 5/5 green under `-Wall -Wextra`; `cpack -G RPM` →
`rsvp-reader-0.1.3-1.x86_64.rpm` carrying
`/usr/libexec/rsvp-reader/go-readability`; `DESTDIR=… cmake --install` +
run from the staged prefix launches. CLI smoke-tested: `--force --text -` /
`--force --metadata -` on stdin produce clean output.
**Post-v0.1.1 runtime findings (from the user's Plasma session):** the
window shows and EPUB/article import populates the library, but v0.1.2
still couldn't *open* anything — `RsvpEngine::loadText` wasn't
`Q_INVOKABLE`, so every QML "start reading" call (library-row click, paste
field, drag-drop, the article/EPUB/DOCX ingest in `Main.qml`) silently
threw. v0.1.3 marks it `Q_INVOKABLE` (verified: `metaObject()` now exposes
`loadText(QString)`, index 9; `QMetaObject::invokeMethod` succeeds and
tokenizes) and resumes at `lastChunkIndex` on a library click. A full
audit of every `qml/` → context-object call now maps to a `Q_INVOKABLE` /
`Q_PROPERTY`. **Still not** done by me: an actual click-through in Plasma,
and Android device testing.

- ✅ **Verified — KDE, full app**: `cmake -B build && cmake --build build`
  builds the real Kirigami/QML `rsvp-reader` executable (Fedora 44,
  `qt6-*-devel` + `kf6-kirigami-devel` + `extra-cmake-modules`). All 4
  QtTest suites pass; clean under `-Wall -Wextra`. The app launches under
  Plasma Wayland: window renders with Breeze theming, ReaderPage shows the
  ORP pivot-letter highlight, and `SingleInstanceGuard` forwarding works (a
  second `rsvp-reader "…"` invocation loads its text into the running
  window instead of opening a second one). *Not* click-tested end to end:
  live settings-slider updates, library persistence/resume, and the tray
  menu rely on the (unit-tested) engine/model code but weren't driven
  through the GUI.
- ✅ **Verified — RPM**: `cd build && cpack -G RPM` produces
  `rsvp-reader-0.1.0-1.x86_64.rpm` from the real app. `rpm -qip`/`-qlp`
  check out (binary, `.desktop`, appdata.xml, icon all present; autodetected
  `libKirigami`/`libQt6*` deps plus the explicit `kf6-kirigami` /
  `qt6-qtbase >= 6.4` / `qt6-qtdeclarative` requires). Not yet
  `dnf install`-tested on a clean machine.
- ✅ **Verified — `android/engine/`**: pure-Kotlin RSVP engine/tokenizer/
  article extractor — `./gradlew :engine:test`, 26 tests green (re-run
  locally after the Kotlin 2.2.21 / okhttp 4.12.0 downgrade below).
- ✅ **Built (not run) — `android/app/`**: `./gradlew :app:assembleDebug`
  produces `app/build/outputs/apk/debug/app-debug.apk` (~19 MB,
  debug-signed). `aapt2 dump badging` confirms `io.github.farprince.rsvpreader`
  0.1.0, minSdk 26 / target 36, `INTERNET` permission, and MainActivity
  wired for `MAIN`/`LAUNCHER` + `ACTION_SEND` + `ACTION_PROCESS_TEXT`
  (both `text/plain`). `./gradlew :app:lintDebug` — 0 errors, 12 benign
  warnings. **Not** installed/run: no device or emulator was attached, so
  the Compose UI, Room persistence, share-in flows, and Material You color
  are still un-exercised at runtime.

### Fixes made getting the KDE app to build (committed)

- `kde/CMakeLists.txt`: added `find_package(ECM)` + `CMAKE_MODULE_PATH`
  before `find_package(KF6 …)` — Fedora ships only per-framework
  `KF6*Config.cmake`, so the single-call `KF6 COMPONENTS` form needs ECM's
  `FindKF6.cmake` on the module path. Also gave the RPM a real
  `%description` instead of the CPack boilerplate.
- `kde/src/main.cpp`: load the root QML via
  `qmlEngine.loadFromModule("io.github.farprince.rsvpreader", "Main")`
  instead of a hardcoded `qrc:/qt/qml/…` path.
- `kde/CMakeLists.txt`: `qt_policy(SET QTP0001 NEW)` before
  `qt_add_qml_module` (v0.1.2). With the OLD default (implied by
  `cmake_minimum_required(3.16)`) the compiled-in QML module lands at
  `qrc:/io/github/farprince/…`, which is **not** on QML's default import
  path — only the build-tree `qmldir` CMake writes to disk made it
  resolvable, so `./build/rsvp-reader` ran but the **installed** binary
  exited -1 (`rootObjects().isEmpty()`). NEW relocates it to
  `qrc:/qt/qml/<URI>`, which is searched, so an installed `rsvp-reader`
  launches. This is why v0.1.1's RPM was dead on `dnf install`; v0.1.2
  fixes it. (Verified via `DESTDIR=… cmake --install` + run from the
  staged prefix; still not launched under a real Plasma session.)

### Fixes made getting the Android app to build (committed)

The versions the cloud sandbox pinned were partly ahead of what actually
exists / is mutually compatible:

- `android/build.gradle.kts` + `app/build.gradle.kts`: AGP 8.9.1 → 8.11.2,
  Kotlin 2.4.10 → 2.2.21, KSP `2.3.11` (no such version) → `2.2.21-2.0.5`.
  KSP has no Kotlin-2.3/2.4 release yet, and Room needs KSP, so the app is
  held at the newest KSP-supported Kotlin. Added the
  `org.jetbrains.kotlin.plugin.compose` plugin (mandatory for Compose on
  Kotlin 2.0+; `buildFeatures { compose = true }` alone isn't enough).
- `app/build.gradle.kts`: Room 2.6.1 → 2.8.4 — 2.6.1 + KSP2 dies with
  `unexpected jvm signature V`; 2.7+ is KSP2-clean.
- `engine/build.gradle.kts`: Kotlin 2.4.10 → 2.2.21 (metadata compat with
  the app), okhttp 5.5.0 → 4.12.0 — okhttp 5's Android variant demands
  `compileSdk 37`; 4.12.0 is a plain JVM jar. One matching source tweak in
  `ArticleFetcher.kt` (`response.body` is nullable in okhttp 4).
- `app/.../ui/theme/Theme.kt`: `MaterialExpressiveTheme` → stable
  `MaterialTheme`. Expressive is still `internal` in material3 1.4.0 (only
  public in the 1.5.0-alphas). Dynamic Material You color is unchanged;
  only the Expressive motion/shape scheme is dropped for now.
- `app/.../ui/screens/{Library,Reader}Screen.kt`: removed a bogus
  `import androidx.compose.foundation.layout.weight` that resolved to an
  `internal` symbol — `Modifier.weight` comes from the `Row`/`Column`
  scope receiver, no import.
- Added a committed Gradle wrapper (`android/gradlew`, `gradle/wrapper/`,
  Gradle 8.14) — there wasn't one, though every instruction assumes
  `./gradlew`. Bumped `org.gradle.jvmargs` to `-Xmx4g` for KSP2/Room.

### EPUB/DOCX & article-extraction layer (this branch)

New shared shape on both sides: an `ExtractedArticle {title, text}` produced
by format-specific extractors, with `\n\n` between paragraphs (the tokenizer
keys paragraph pauses off blank lines).

**Android** (`android/engine/.../engine/`):
- `DocumentExtractor.kt` — `extractEpub(InputStream)` / `extractDocx(InputStream)`
  via `java.util.zip` + jsoup (xmlParser mode); throws
  `IllegalArgumentException` on malformed input. Top-level `internal fun
  htmlToPlainText(html)` (jsoup `NodeVisitor`) is shared with `ArticleExtractor`.
- `ArticleExtractor.kt` — `extract()` now runs Readability4J
  (`net.dankito.readability4j:readability4j:1.0.8`, Apache-2.0) with a
  lowered `wordThreshold` (50, not the default 500 — the default made it
  discard short bodies and grab a sidebar), flattens `article.content` via
  `htmlToPlainText`, and falls back to the old jsoup container-scoring
  heuristic (`extractHeuristically`) when that's empty.
- `MainViewModel.ingestUri(Uri, displayName?)` dispatches on MIME/extension
  off `Dispatchers.IO`; `MainActivity` handles `ACTION_VIEW` +
  `ACTION_SEND`/`EXTRA_STREAM`; manifest adds the `VIEW` filter + EPUB/DOCX
  MIME on `SEND`; `LibraryScreen` adds an `OpenDocument` picker button.

**KDE** (`kde/src/`, all in `rsvpcore` unless noted):
- `third_party/miniz.{c,h}` — vendored miniz 3.0.2 (MIT). CMake now enables
  `LANGUAGES C`; `miniz.c` gets `COMPILE_OPTIONS "-w"`.
- `HtmlText.{h,cpp}` — `stripTags`/`decodeEntities` moved out of
  `ArticleExtractor.cpp` verbatim (behaviour unchanged, its test still
  passes) + new `toPlainText(html)`.
- `DocumentExtractor.{h,cpp}` — `extractEpub`/`extractDocx` returning
  `std::optional<ExtractedArticle>` (+ `QString *error`); miniz +
  `QXmlStreamReader` by local element name.
- `ExternalReadability.{h,cpp}` — `run(html)` shells out to the bundled
  `go-readability --force --text -` / `--force --metadata -` (10 s timeout,
  `QProcess`; `--force` so borderline-but-real short articles aren't
  rejected by the readerable pre-check and dropped to the heuristic; the
  metadata call returns JSON → `QJsonDocument` → `title`). Resolves the
  binary next to the exe, at `../libexec/rsvp-reader/`, or on PATH; any
  failure → `std::nullopt`.
- `DocumentLoader.{h,cpp}` — **linked into the executable, not rsvpcore.**
  `Q_INVOKABLE void open(QString)` classifies URL / local file / raw text
  and emits `succeeded`/`failed` like `ArticleFetcher`. `main.cpp` routes
  the CLI arg, `SingleInstanceGuard`, and the tray clipboard action through
  it — which also fixes `rsvp-reader /path/file.txt` reading the path
  literally.
- `ArticleFetcher` tries `ExternalReadability::run` before the C++
  heuristic, gated by `SettingsStore::useExternalReadability` (bool, default
  true; wired in `main.cpp`, checkbox in `SettingsPage.qml`).
- `CMakeLists.txt`: `option(BUNDLE_GO_READABILITY ON)` →
  `find_program(go)` (FATAL if missing) + `add_custom_command` running `go
  install …/go-readability@${GO_READABILITY_VERSION}` (default `v2.1.2`,
  the tag `v0.1.3` shipped with) → `${CMAKE_BINARY_DIR}/go-readability` →
  `install(PROGRAMS … libexec/rsvp-reader)`. The Go binary links glibc
  (`libc`/`libresolv` via the `net` package) — already-satisfied deps on
  any Fedora box, but the RPM's autodetected `Requires:` now lists
  `libresolv.so.2`.
  **Deviation from the plan:** the plan called for a pinned
  `third_party/go-readability-build/go.mod`; `go install pkg@version` needs
  no local module, so there's a `GO_READABILITY_VERSION` cache var instead —
  set it to a real `v2.x.y` tag for a reproducible build (unverified: no Go
  on the box this was written on).

### Known cosmetic issue (not blocking)

`Main.qml:*: QML …Page: Created graphical object was not placed in the
graphics scene.` prints to stderr on startup for the `pageStack`
`initialPage` (and any pushed page). It's Kirigami PageRow noise during
page instantiation — the pages render fine (see screenshots) and the app
is fully usable. Left alone rather than chasing a Kirigami-internal
warning.

## What's left

The APK and RPM both build and are attached to the `v0.1.0` release. What
remains is runtime verification on real hardware.

### 1. Build & verify the Android app — ⚙️ BUILDS + LINTS clean (`v0.1.4`, Sep 2026); not yet run

```
cd android
export JAVA_HOME=<a JDK 21>          # AGP 8.11 wants 17-21; JDK 21 used here
export ANDROID_HOME=<sdk>            # needs platforms;android-36, build-tools;36.0.0
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk (versionCode 5 / 0.1.4)
./gradlew :app:lintDebug           # 0 errors
./gradlew :engine:test             # 65 green across 8 suites
```

Reader-UX port (`v0.1.4`, mirrors the KDE overhaul below — build + lint +
unit tests only, no device here, so all of this is **runtime-unverified**;
see "Current status" for the per-batch breakdown):
- Fixed pivot column holds while words change; `FocusFrame` rules + tick +
  progress bar render; trailing context dims and clears at sentence ends.
- Screen stays awake while playing, sleeps on pause; reading position saves
  on pause / app-backgrounded (`ON_STOP`) / navigating away; reopening a
  library row resumes there; repeated shares don't stack Reader screens.
- Theme → OLED (Black): true-black background, legible near-white text;
  accent swatches / "Dynamic" override Material You; the 3 bundled fonts
  (Atkinson Hyperlegible, Literata, Lexend) render in the reader. Focus mode
  hides all chrome and the system bars, exits via its button/long-press/back.
- Open a real multi-chapter EPUB: reading starts at chapter 1, not the
  cover; "Chapters" shows the two-level TOC and jumps correctly; "Normal
  view" scrolls the whole document, opens at the reader's position, tapping
  a paragraph starts RSVP there, search works.
- A fresh install's Room database creates at `version 2` directly; an
  upgrade from a `v0.1.3`-era `version 1` database exercises
  `MIGRATION_1_2` (untested at runtime — no existing installed app here to
  upgrade from).

EPUB/article paths (unchanged since `v0.1.3`, still worth re-checking):
- Sharing a URL or text from a browser into RSVP Reader shows up correctly
  (`ACTION_SEND`).
- "Open with → RSVP Reader" on a real `.epub` and `.docx` from a file
  manager (`ACTION_VIEW`), the in-app file-picker button, and sharing a
  `.docx` from another app (`ACTION_SEND` + `EXTRA_STREAM`) — title + body
  render, resume works.
- A shared news URL extracts cleanly via Readability4J.
- Selecting text anywhere and choosing "RSVP Reader" from the
  text-selection toolbar works (`ACTION_PROCESS_TEXT`).

If a dependency needs another bump, the constraint chain is: Room needs
KSP, KSP tracks Kotlin and currently tops out at `2.2.21-2.0.5`, so the
app's Kotlin can't move past 2.2.21 until KSP catches up.

### 2. Build & verify the KDE app — ✅ BUILDS + PACKAGES (Fedora, Go 1.26, Sep 2026); GUI not click-tested

```
sudo dnf install cmake extra-cmake-modules gcc-c++ rpm-build golang \
  qt6-qtbase-devel qt6-qtdeclarative-devel kf6-kirigami-devel

cd kde
cmake -B build                       # -DGO_READABILITY_VERSION=vX.Y.Z to change the pin
cmake --build build -j$(nproc)       # runs `go install …/go-readability@v2.1.2` once
./build/rsvp-reader
```

Full build (`-DBUILD_QML_UI=ON`) done with Go present: the custom target
`go install`s `go-readability@v2.1.2`, `rsvp-reader` + the binary build,
`ctest` 10/10, `cpack -G RPM` produces `rsvp-reader-0.1.4-1.x86_64.rpm`
with `/usr/libexec/rsvp-reader/go-readability` inside. Attached to the
`v0.1.4` GitHub release. Still to do — **launch it under Plasma and
click-test**:

Reader-UX overhaul (`v0.1.4`, per-batch user spot-checks done, no sustained
Claude click-through — see "Current status"):
- Pivot letter holds a fixed column while words change; focus rules + tick
  + inline progress bar render; trailing context dims and clears at
  sentence ends without the band jumping.
- Tap Settings twice / open a library row mid-read — no stacked pages.
  Read, close to tray, relaunch with no args — resumes at the saved
  position. Screen stays awake while playing, sleeps after pause/finish.
  Change WPM, restart — persists.
- Theme → Black (OLED): reader band pure black, text legible; back to
  System restores Breeze live. Font picker: search, pick an installed
  family, the flashed word uses it; "Use default" reverts.
- Focus mode enters fullscreen single-column and exits straight back to
  maximised (no windowed-frame flash).
- Open a real multi-chapter EPUB: reading starts at chapter 1 not the
  cover; the chapter drawer shows the two-level TOC and jumps correctly;
  "Normal view" scrolls the whole text, opens at the reader's position,
  tapping a paragraph starts RSVP there, search + "read from here" works.
- Library rows show a working delete button that doesn't overlap the word
  count.
- Task Manager shows the app icon (window icon is now set from an embedded
  SVG with a `QIcon::fromTheme` lookup first — `e516951`; verify both the
  `dnf install`ed build and a run-in-place `./build/rsvp-reader`).

EPUB/article paths (unchanged since `v0.1.3`):
- Open a news URL: article body is clean (go-readability path). Toggle
  "Use go-readability" off in Settings, reopen → C++ heuristic. Hide
  `build/go-readability`, reopen with the toggle on → graceful fallback, no
  crash.
- `rsvp-reader some-book.epub` / `some-doc.docx` start reading; "Open file…"
  dialog and Dolphin "Open With" work; drag an `.epub` onto the window.
- `rsvp-reader /path/to/file.txt` now reads the **file** (regression fix).
- `-DBUNDLE_GO_READABILITY=OFF` still configures/builds (heuristic-only);
  a missing `go` fails configure with the intended clear message.
- `sudo dnf install ./rsvp-reader-0.1.4-*.rpm` on a clean box.

Still worth doing (unchanged from before), ideally click-tested under Plasma:
- Drag a link or some selected text onto the window and it starts reading.
- The tray icon shows up (Show / Read Clipboard / Quit) and a notification
  fires when a session finishes.
- Settings page sliders (speed, chunk size, pause tuning, font/size) update
  playback live and persist (`~/.config/rsvp-reader.ini` by default).
- Library resume-from-where-you-left-off.

If something in `kde/qml/*.qml` doesn't compile against a newer KF6, the
C++ core (unit-tested) is the trustworthy half to debug from.

### 3. Package the RPM — ✅ DONE

```
cd kde/build
cpack -G RPM
```

Produces `rsvp-reader-0.1.0-1.x86_64.rpm`. `rpm -qip`/`-qlp`/`--requires`
all check out. Still untested: `sudo dnf install ./rsvp-reader-*.rpm` on a
clean machine.

### 4. GitHub release — ✅ `v0.1.0`, `v0.1.3`, `v0.1.4` cut

`v0.1.0` has `rsvp-reader-0.1.0-1.x86_64.rpm` and `app-debug.apk` attached;
`v0.1.3` — EPUB & DOCX support — `rsvp-reader-0.1.3-1.x86_64.rpm` + APK.
`v0.1.4` — the KDE reader-UX overhaul — is currently **RPM only**
(`rsvp-reader-0.1.4-1.x86_64.rpm`). The Android `v0.1.4` reader-UX port
(this document's "Android reader-UX port" above) is code-complete,
committed, and versioned `versionCode 5` / `0.1.4`, but its `app-debug.apk`
has **not yet been built for and attached to a release** — that's a
deliberate pending step, not an oversight (asked the user; holding off on
a release deploy until they say go). Build one with `./gradlew
:app:assembleDebug` and `gh release upload v0.1.4 app/build/outputs/apk/debug/app-debug.apk`
when ready. Release notes should flag the same runtime-unverified caveats as
the "Build & verify the Android app" section above. No CI/release-automation
workflow in this repo (yet).

## Notes for whoever does this

- The Android APK above is **debug-signed** (Android's standard debug
  keystore) — installs fine for sideloading, not suitable for Play Store
  distribution as-is. If you want a real release-signed build instead,
  that means generating a signing keystore and wiring it into
  `app/build.gradle.kts`'s `signingConfigs` — nothing here currently
  assumes one exists, so treat that as a deliberate, separate decision
  before publishing anywhere beyond direct APK distribution.
- Don't invent verification you didn't actually do — if a step above
  wasn't checked on real hardware, say so rather than assuming the written
  code is correct just because it compiles.
