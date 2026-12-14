# RSVP Reader — project notes for Claude Code

Two independent, idiomatically-native RSVP (speed-reading) apps sharing a
design, not code:

- `android/` — Kotlin + Jetpack Compose + Material 3 (stable `MaterialTheme`;
  Expressive is still internal in material3 1.4.0, so the expressive
  components are hand-built in `ui/components/Expressive.kt`).
- `kde/` — C++20 + Qt6 Quick, Material 3 Expressive via the vendored/adapted
  `kde/qml/M3E` module (no Kirigami since the M3E rebuild below).

Both UIs follow the M3E mockup (Design artifact
https://claude.ai/artifact/GuYnzpFYWAryL2SJxH7yxp) and the guideline repo
github.com/FarPrince/material-3-expressive-qt.

Full context (feature set, architecture rationale, per-app details) is in
the root `README.md`, `android/README.md`, and `kde/README.md` — read
those first.

## Current status

**Input size limits, both apps -> `v0.1.11` (Dec 2026).** Oversized input
now fails with a message: zip entries 50 MB / 200 MB total unpacked, web
pages and text/HTML files 20 MB, EPUB/DOCX files on KDE 200 MB; repeated
EPUB spine entries are skipped. Verified on the Fedora box: KDE `ctest`
13/13 + RPM; Android `:engine:test` 77/77, `assembleDebug`, `lintDebug`
0 errors (scratch Temurin JDK 21). Android not run on a device. (`v0.1.10`
was a KDE-only Qt packaging fix.)

**Material 3 Expressive UI rebuild, both apps (Nov 2026) — released as
`v0.1.9` (APK + RPM attached), merged to `main`.** Asked for by the user ("rebuild the UX for both apps in M3
Expressive, guideline material-3-expressive-qt, mockup first"); mockup
approved, then both UIs rewritten. Engine/model logic is unchanged apart
from the small additions noted.

- **KDE (verified off-screen, not on a real Plasma session):** Kirigami is
  gone. `qml/M3E/` is the guideline's M3E module (commit 520a8270) plus
  `Chip`, `Snackbar`, `NavRail`, `FloatingToolbar`, `ListGroup`/`ListRow`,
  `MDialog`, `MTextField`, `MScrollBar`; durations scale with KDE's
  `AnimationDurationFactor`; Material Icons Round is bundled; a fix to
  `ConnectedButtonGroup` (narrow segments got pointed edges). New C++:
  `M3Scheme` (scheme JSON from a seed, via vendored material-color-utilities
  in `src/third_party/mcu`, absl call patched out; matches the guideline's
  Rust scheme-gen exactly — tested) and `ThemeBridge` (portal accent-color +
  color-scheme with `kdeglobals` fallback, watched live, plus
  AnimationDurationFactor). `LibraryModel::removeById` backs Undo-on-delete
  (the row is hidden until the snackbar expires). Pages: nav rail; Library
  (paste/link pill, Continue-reading hero, filter chips, card grid); Reader
  (Flash/Page connected toggle replacing "Normal view", Contents side panel,
  floating toolbar with play morph + WPM stepper, wavy progress with chapter
  ticks and drag-to-seek, focus mode with auto-hiding chrome, keyboard
  shortcuts); Settings (connected list sections + live preview panel; the
  full-size position preview is now in-page, pixel-exact with the reader
  band, and never touches `Overlay` — see the dead-input bug below).
  `RSVP_TEST_STEPS` in `main.cpp` drives a scripted off-screen run
  (`testStep()` in Main.qml; `grab:<path>` screenshots via grabWindow).
  Qt ≥ 6.9 now required for the UI (RectangularShadow, per-corner radii);
  RPM requires updated, `kf6-kirigami` dropped.
  Verified: `ctest` 13/13 (new `ThemeBridgeTest`, extra `LibraryModelTest`
  case), `-Wall -Wextra` clean, `qmllint` clean of real errors, and
  scripted offscreen screenshots of every page in light/dark/black and two
  accents, delete+undo, both dialogs, motion factor 0. Built with
  `-DBUNDLE_GO_READABILITY=OFF` (no Go on this box). **Not** verified: a
  real Plasma window (portal reads, live accent changes, tray, focus-mode
  fullscreen under KWin, pointer feel).
- **Android (builds + lints; NOT run on a device):** new `ui/components/Expressive.kt`
  (ConnectedButtonGroup, WavyProgress, PlayPauseButton, FloatingToolbar,
  ExpressiveIconButton, ListSection/ListRow, FabMenu, KindTile,
  SegmentedProgress), `ContentsSheet.kt` (was ChapterDrawer; now a modal
  bottom sheet), `PageView.kt` (was DocumentView; inline in the reader),
  rewritten Library/Reader/Settings screens, Theme with expressive shapes/
  type and a cross-faded scheme. Preset-accent schemes come from
  `ui/theme/M3Schemes.kt`, **generated** by `kde/tools/android-schemes.cpp`
  (`cmake --build build --target android-schemes`) so presets match KDE.
  Routes reduced to library/reader/settings. ViewModel gained
  `seekToFraction` and `ReaderUiState.sessionId`. `PlaybackControls.kt`
  removed. Verified: `:app:assembleDebug` succeeds (versionCode still 13 /
  0.1.8 — not bumped), `:app:lintDebug` 0 errors / 14 warnings,
  `:engine:test` 75/75. Built with a scratch JDK 21 + SDK (platform 36,
  build-tools 36.0.0; the user OK'd accepting the SDK licence). **Not**
  verified: anything on a device or emulator — every screen, gesture, the
  FAB menu, the wave, sheets, focus mode and the scheme cross-fade are
  unseen at runtime.

**Android: reader word and time-left were black on dark/OLED (Nov 2026) —
in `0.1.9`, build + lint only.** The rebuilt screens have no Scaffold/
Surface above the reader band, so `Text` without a colour got
`LocalContentColor`'s default (black). `RsvpReaderTheme` now provides
`LocalContentColor = onBackground` at the root; the word and the time-left
label also set `onSurface` explicitly. Not run on a device.
Same round: `ExpressiveIconButton`'s ripple came from a `combinedClickable`
outside the Surface (which clips only its content), so the hover/press
highlight was a square; it is now clipped to the button's morphing shape.
KDE's `IconButton` was already right (StateLayer takes the parent radius).

**`v0.1.9` code review (Nov 2026):** a high-effort `/code-review` of
the branch found four bugs, all fixed before release. (1) KDE: since
`pause()` stopped emitting when already paused, a seek/skip/chapter jump
while paused was never saved; Main.qml now also saves on `chunkChanged`
when not playing (`Qt.callLater`, so load + seek saves once), checked
off-screen (row at word 300 after a paused seek; 0 without the fix).
(2) Android: Restart didn't stop read-aloud speech. (3) Android: read
aloud now also jumps to each segment's start, for TTS engines without
`onRangeStart`. (4) Android: removing the session open in the reader
detaches it, and Undo reattaches it and saves where the reader got to.

**Android: read aloud + library remove/delete → `0.1.9` (Nov 2026) —
build + lint + engine tests only, NOT run on a device.**

- Library: the "Continue reading" card had no delete at all (a one-item
  library couldn't be cleared); every card now has a ⋮ menu. Books get
  "Remove from library" (the file is untouched), articles and pasted text
  get "Delete", matching KDE; swipe still works; Undo either way.
- Batch select, as on KDE: header "Select" button, ⋮ → Select, or
  long-press a card; taps toggle; a floating bar has Select all/none and
  "Remove N" (one undo for the lot); back or ✕ leaves selection mode.
- Read aloud (`speech/ReadAloud.kt`, headphones button in the reader
  toolbar and Settings → Reading, persisted `RsvpSettings.readAloud`):
  Android TTS speaks sentence-aligned segments and `onRangeStart` drives
  the engine position (the timer is off meanwhile), so the flashed word
  follows the voice. Rate ≈ WPM/165. Manifest has the `TTS_SERVICE`
  `<queries>` entry Android 11+ needs to find the engine.
- The reader shows a spinner + message while a link/file loads, and a
  snackbar for errors raised while reading.
- **On-device AI was built and then removed at the user's request** (they
  don't want it; Gemini Nano is a ~3 GB AICore download). It was
  Gemini Nano via ML Kit `genai-prompt` (recap on resume, article
  summaries, article clutter removal, word lookup + ML Kit translation).
  The user ran that build, so their phone's Room DB is at **v4** with a
  `summary` column: the schema stays at v4 (`MIGRATION_3_4`) with the
  column kept but unused, so 0.1.9 opens it without a downgrade crash. Do
  not drop it without a 4→5 migration. Don't re-add AI features unasked.

**KDE feedback round on the M3E build (Nov 2026, KDE only) — in `0.1.9`.**
The user ran the rebuilt app under Plasma and reported eight issues; all fixed:

- **Lost reading position (real bug, pre-dated the rebuild):**
  `RsvpEngine::pause()` emitted `playingChanged` even when nothing was
  playing, and `seekTo()` paused *before* moving. Main.qml saves progress on
  `playingChanged`, so opening a library row wrote position 0 over the row's
  saved one, then seeked. The card then showed the whole book's time while
  the reader showed the true remainder (the "time left doesn't match"
  report). Fixed: `pause()` only emits on a real play→pause, `seekTo()`
  moves then pauses. Two new `RsvpSeekTest` cases; reproduced and confirmed
  fixed off-screen against a copy of the user's real library. Android
  doesn't have it (`openSession` persists the old session first).
  `estimateResume` also now resumes on `lastCharOffset > 0` like `openSession`.
- `M3E/Card`: its MouseArea covered the card's content, so the card's delete
  button was never clickable — moved under the content; added
  `contextRequested` / `clickModifiers`. `M3E/MSlider` ignores the wheel
  (the page scrolls). New `M3E/MMenu`; `PillButton kind: "error"`.
- Library: centred column and empty state; fixed-height cards (from
  FontMetrics) so nothing is cut off; ⋮ / right-click menu ("Remove from
  library" for books — the file is untouched — "Delete" for articles/pasted
  text); selection mode (Select button, Ctrl/Shift+click, Ctrl+A, Esc,
  Delete) with a floating Select all / Remove bar; every removal undoable.
  The hero card grows with a wrapped title.
- Settings column centred between rail and preview. Reader: hovering a
  chapter mark on the progress bar shows that chapter's title.
- go-readability bundled again (Go installed on this box).
- Scrolling: the guideline's `M3E/WheelScroll.qml` (left out of the first
  copy) is now in every Flickable/ListView. A wheel notch moves 20 px × the
  system's wheel lines (60 px by default) with a short glide, as Kirigami
  does, and a touchpad drags and flings. Before this, a notch flung the page.
  New test steps: `wheel:x,y,angle` (C++, a real QWheelEvent) and `scrolly`.

Verified: `ctest` 13/13, clean build with `BUNDLE_GO_READABILITY=ON`,
offscreen screenshots (light/dark) of library, menu, selection, delete +
undo snackbar, settings and the chapter tooltip. Wheel scrolling measured
off-screen: 60 px a notch on Library and Settings, notches add up, a notch
over a slider scrolls the page and leaves the value alone. Touchpad
flinging and the three ListViews were not exercised. **Not** verified in the
user's Plasma session: real hover/right-click/wheel feel.

Both halves now compile for real. The KDE app was built, run, and packaged
on a Fedora KDE machine (Qt 6.11, KF6 Kirigami 6.29); the user has run it
under a real Plasma session and confirmed it working. The Android app
builds a debug APK (AGP 8.11.2, Kotlin 2.2.21, JDK 21); the user has now
installed and run it on real hardware (see "KDE dead-input bug +
slider/preview follow-ups" below). Both apps are now at `v0.1.8` (see
"Library time-left mismatch fix" below; KDE skipped `0.1.7`, which was an
Android-only tag, so the shared tag matches both).

**Library time-left mismatch fix → `v0.1.8` (Oct 2026, both apps) — engine
unit tests only; neither app UI was built or run this session.** The user
reported a library row's time left didn't match the reader's on Android;
KDE had the identical bug. Both library rows estimated `wordsRemaining * 60
/ WPM` with words-read approximated as `lastChunkIndex * chunkSize`, while
the reader's footer sums the engine's real per-chunk delays
(`remainingMillis`) — so the row ignored every sentence/comma/paragraph/
long-word pause (an underestimate of tens of percent on normal prose) and
drifted further after a chunk-size change. KDE also rounded seconds where
the reader floors them. Fix, mirrored in both apps:

- **Android:** new `engine/ResumeEstimate.kt` — `RsvpEngine.seekToSavedPosition(session)`
  (the resume logic lifted out of `MainViewModel.openSession`, which now
  calls it) and `estimateResume(session, settings)`, which tokenizes the
  row's text in a scratch engine, resumes it the same way, and returns the
  engine's own `remainingMillis`/`wordsRemaining`/`totalWords`.
  `MainViewModel.libraryEstimates` computes these on `Dispatchers.Default`
  from `combine(library, settings)`, caching per (row, settings) so one
  row's progress write doesn't re-tokenize every book. `LibraryScreen`
  renders them through the reader's own `formatDuration` (now `internal`).
  New `ResumeEstimateTest` (4 tests).
- **KDE:** `RsvpEngine::estimateResume(text, lastChunkIndex, lastCharOffset,
  firstChapterStartWord)` (`Q_INVOKABLE`, same scratch-engine approach,
  mirroring `LibraryPage.qml`'s row-click resume path; cached per row
  position, cleared on `settingsChanged`) plus `seekToSavedPosition` moved
  from `Main.qml` into C++. `LibraryPage.qml`'s `_progressLabel` uses it and
  floors seconds like `ReaderPage._formatDuration`. Two new
  `RsvpSeekTest` cases.

Verification: Android `:engine:test` 75/75 green (10 suites, run standalone
from `android/engine/` — the root build couldn't configure because this
session's network policy blocks `dl.google.com`, so AGP and the Android SDK
were unavailable); KDE core `ctest` 12/12 green against Ubuntu's Qt 6.4.2
with `-DBUILD_QML_UI=OFF` (no KF6 Kirigami available), `-Wall -Wextra`
clean; `qmllint` parses the edited QML. **Not** verified: `:app:assembleDebug`
/ `lintDebug` (the `MainViewModel`/`LibraryScreen` changes were reviewed by
hand but never compiled), the full Kirigami build, and any on-screen run.
The `v0.1.8` release therefore went out **without** an APK or RPM attached
— build them on the Fedora box (`./gradlew :app:assembleDebug`, `cpack -G
RPM`) and upload them to the release.

**Android Material 3 Expressive + predictive back + animations pass →
shipped in `v0.1.7` (Sep 2026, Android only) — build/lint/unit-test
verified only, no device or emulator was available this session.** A UI-quality
pass across every screen, requested directly rather than surfaced by
code review:

- **Dependency bumps, deliberately short of a full AGP 9 migration.**
  Bumped compose-bom `2024.12.01` → `2026.06.01`, `navigation-compose`
  `2.8.5` → `2.9.8`, `lifecycle-*-compose` `2.8.7` → `2.10.0`,
  `activity-compose` `1.9.3` → `1.13.0`. Investigated going further —
  the newest compose-bom (`2026.09.00`), `navigation-compose` 2.10+ (for
  its split `predictivePopEnterTransition`/`predictivePopExitTransition`
  params), and material3 1.5.0-alpha (for public `MaterialExpressiveTheme`)
  — but all three transitively require `compose-ui`/`foundation` 1.12.0+,
  which needs compileSdk 37 / AGP 9.1+ (confirmed directly against Gradle's
  own dependency-resolution errors, not just release notes: AGP is
  already at a stable 9.4.0 and platform 37 is installable here, but
  AGP 9 also wants Gradle 9.6 — a real toolchain migration with its own
  KSP/Room-compatibility risk, out of scope for a UI pass with no device
  to validate the result). Stayed on material3 **1.4.0 stable** and the
  above compileSdk-36-compatible versions instead.
- **Material 3 Expressive, applied without `MaterialExpressiveTheme`.**
  Confirmed by reading the material3 1.4.0 sources (not just the version
  number) that both `MaterialExpressiveTheme` and the public `MotionScheme`
  type are still `internal` in this release — there is no supported way to
  opt into a theme-wide expressive motion scheme yet. Added
  `ui/theme/Motion.kt`'s `ExpressiveMotion` object, hand-mirroring the
  exact spring constants material3 ships internally
  (`androidx.compose.material3.tokens.ExpressiveMotionTokens`:
  default/fast/slow spatial specs at damping 0.8/0.6/0.8 and stiffness
  380/800/200, default effects spec at damping 1.0/stiffness 1600), and
  used it everywhere a hand-written animation needed a spring instead of a
  linear tween. `ui/theme/Theme.kt`'s doc comment records the exact
  version wall for whoever revisits this once material3 1.5.0 (or later)
  ships stable against a compileSdk-37-era toolchain.
- **Predictive back gesture.** The manifest already had
  `enableOnBackInvokedCallback="true"`; `navigation-compose` has driven
  `NavHost`'s pop transitions off the live system back-gesture progress
  (via compose-animation's `SeekableTransitionState`) since 2.8.0, so no
  new API was needed — just better transitions to drive. `MainActivity.kt`'s
  `popEnterTransition`/`popExitTransition` now scale the departing screen
  down to 85% while it fades (an `ExpressiveMotion` spatial spring),
  revealing the destination beneath — the Material 3 predictive-back
  shape — instead of the previous plain crossfade. This plays out live
  under a finger during an edge-swipe back gesture, and to completion on a
  tap of the back button or app-bar arrow. Forward navigation keeps its
  existing plain crossfade (deliberately not a slide — see the surrounding
  comment about a white-flash bug that fix avoided).
- **Custom animations, one per interaction that used to snap instantly:**
  `PlaybackControls.kt`'s play/pause icon now morphs (scale+fade) between
  states via `AnimatedContent` instead of an instant swap, and every
  button in the transport (`restart`, both skip buttons, play/pause)
  scales down ~12% while held, springing back on release. `ReaderScreen.kt`'s
  focus-mode toggle (top-bar title/back-button/overflow-menu visibility,
  the Fullscreen/FullscreenExit icon, and the footer's opacity) now fades
  instead of popping in/out. `LibraryScreen.kt` rows use
  `Modifier.animateItem()` for insert/remove/reorder, plus a new
  swipe-to-dismiss gesture (`SwipeToDismissBox`, stable in material3 1.4.0)
  that deletes with an "Undo" snackbar (`MainViewModel.restoreSession`,
  new — re-`upsert`s the session at its original row id) rather than the
  previous instant, unrecoverable tap-to-delete; the trailing trash button
  still exists and now goes through the same undoable path. `SettingsScreen.kt`'s
  accent-colour swatches grow and thicken their border on selection instead
  of snapping. `ChapterDrawer.kt`'s expand/collapse chevron rotates 90°
  instead of swapping icons, and its rows also use `animateItem()`.
  `DocumentView.kt`'s search-hit paragraph highlight now cross-fades. The
  actual RSVP word flashing in `WordDisplay.kt` was deliberately left
  untouched — animating it would blur legibility at speed, which is the
  one place motion actively hurts the core feature.
- **RTL-correctness fix found in passing:** four `Icons.Default.ArrowBack`/
  `Icons.Default.Article` usages (`ReaderScreen`, `SettingsScreen`,
  `ChapterDrawer`, `DocumentView`) were the non-mirroring icon variant,
  which doesn't flip in a right-to-left locale despite the manifest
  already declaring `android:supportsRtl="true"`. Switched all four to
  their `Icons.AutoMirrored.Filled.*` equivalents (surfaced as compiler
  deprecation warnings before the fix, silent otherwise).

Verification: `:engine:test` 71/71 green (unaffected — no engine-layer
code touched), `:app:lintDebug` 0 errors, `:app:assembleDebug` clean at
`versionCode 12` / `0.1.7`. **Not** verified: anything requiring a device
or emulator — no predictive-back swipe, animation, or `SwipeToDismissBox`
gesture in this list has been driven on a real screen. Pushed to `main`
(`980659f`) and released as `v0.1.7` with the debug APK attached (Android
only — KDE stays at `v0.1.6`, unchanged by this round).

**Stale-resume + GUI-thread-blocking fixes → shipped in `v0.1.6` (Sep
2026, both apps; local/unpushed until this commit).** These two were
deliberately skipped in the `v0.1.5` code-review `--fix` pass as
higher-risk than the rest of that round, then implemented on request:

- **Resume position went stale after a mid-book chunk-size change (both
  apps).** `lastChunkIndex` indexes into the tokenized chunk array, whose
  length depends on `chunkSize` — change chunk size, then resume, and the
  index lands on the wrong words. Both engines already had a
  chunk-size-independent position (`RsvpEngine.currentCharOffset`, a raw
  character offset into the source text) and its inverse
  (`seekToCharOffset`), already unit-tested (`RsvpSeekTest`) but never
  persisted. Added a `lastCharOffset` column/field/role end-to-end in both
  apps (KDE: guarded `ALTER TABLE` on `reading_sessions`, same pattern as
  the existing `chaptersJson` migration; Android: Room `MIGRATION_2_3`,
  version 2 → 3), with a `-1` sentinel so rows saved before this existed
  fall back to the old `lastChunkIndex` behaviour. Resume (KDE's
  `Main.qml`/`LibraryPage.qml`, Android's `MainViewModel.openSession`)
  prefers `seekToCharOffset` whenever a row has one. KDE: new/extended
  `LibraryModelTest` cases cover the migration backfill and the new role's
  signal emission. Android: relies on the pre-existing `RsvpSeekTest`
  round-trip coverage; no Room-migration-at-runtime test,
  consistent with `MIGRATION_1_2` never having one either (no
  `androidTest` infra in this project).
- **KDE only: `go-readability`/heuristic extraction blocked the GUI thread
  while fetching a web article.** `ArticleFetcher::fetch()` called
  `ExternalReadability::run()` (a blocking `QProcess`, up to two sequential
  10 s timeouts) directly inside the network-reply-finished lambda, on the
  GUI thread. Fixed by moving that work into a `QtConcurrent::run` worker
  with a `QFutureWatcher` (constructed on and parented to the GUI-thread
  `ArticleFetcher`) marshaling `succeeded`/`failed` back automatically —
  added `Qt6::Concurrent` to `CMakeLists.txt`. Neither
  `ExternalReadability::run` nor `ArticleExtractor::extract` touches any
  GUI/QML state, so both are safe off-thread. Backed by a brand-new
  `kde/tests/ArticleFetcherTest.cpp` (there wasn't one before) exercising
  the whole path over offline `file://` URLs, proving the thread hop
  actually delivers signals rather than just compiling.

Verification: KDE `ctest` 12/12 green (up from 11 — new
`ArticleFetcherTest`), full `cmake --build` clean, RPM repackaged
(`rsvp-reader-0.1.6-1.x86_64.rpm`). Android `:engine:test` 71/71 green
(unaffected — no engine-level test needed for a Room-only migration),
`:app:assembleDebug`/`lintDebug` clean (0 errors), fresh APK at
`versionCode 11` / `0.1.6`. **Not** re-verified on real hardware/Plasma —
this round shipped from code review + unit tests + rebuilds only, same
caveat as every prior round's un-click-tested paths.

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

**Post-testing feedback fixes (Sep 2026, both apps, local/unpushed)** — the
user installed the `v0.1.4` debug APK on real hardware and spot-checked the
KDE app under Plasma; this round fixes what that surfaced, applied to both
apps unless noted:

- **Sharing an article from Chrome silently did nothing (Android bug).**
  `MainViewModel.loadFromUrl()` called the blocking OkHttp fetch directly
  inside `viewModelScope.launch` (which defaults to `Dispatchers.Main`), so
  every shared URL threw `NetworkOnMainThreadException` — caught by
  `runCatching`, so no crash, just a `loadError` that nothing on screen ever
  displayed (`LibraryScreen` didn't even collect `uiState`). Fixed: wrapped
  the fetch in `withContext(Dispatchers.IO)`, and `LibraryScreen` now shows
  `loadError` in a `Snackbar` (`MainViewModel.clearLoadError()` dismisses
  it) so a future failure is at least visible.
- **Arrow buttons only stepped one chunk** (not useful for skimming at
  `chunkSize` 1). `RsvpEngine` gained `skipToNextSentence`/
  `skipToPreviousSentence`/`skipToNextParagraph`/`skipToPreviousParagraph`
  (walking `isSentenceEnd`/`isParagraphEnd`, "previous" jumps to the current
  unit's start or the prior unit's if already there — standard media-player
  back-button behaviour). Wired as short-tap = sentence, long-press =
  paragraph: Android's `PlaybackControls` via `combinedClickable`, KDE's
  `ReaderPage.qml` via a `TapHandler` per button (replacing the plain
  `onClicked`). New engine tests: `RsvpSkipTest.kt` (Android, hand-built
  chunks) and `tests/RsvpSkipTest.cpp` (KDE, a real `loadText()` document —
  note the two fixtures aren't identical: a paragraph's *last* word is
  always `isParagraphEnd`, so the KDE text needed its blank line placed one
  sentence later than the Android test's hand-picked flags to land on the
  same chunk indices).
- **No pivot-letter vs first-letter option (Android only — KDE already had
  `settingsStore.anchorFirstLetter` / `WordDisplay.qml`'s `anchorFirstLetter`,
  unused by Android's port).** Added `RsvpSettings.anchorFirstLetter`,
  wired through `SettingsRepository`, a "Hold in place" segmented control,
  and `WordDisplay.kt` (the anchored index — pivot or always 0 — now drives
  both the highlight and the fixed-column layout math, mirroring the KDE
  QML's `_anchorIndex`).
- **Accent colours didn't match between apps.** Android's presets were an
  unrelated Material-seed palette; replaced with KDE's exact list (Sky
  blue/Cyan/Green/Amber/Orange/Red/Pink/Violet/White as ARGB longs), in a
  horizontally-scrolling row (9 swatches + "Dynamic" no longer fit
  unscrolled), each swatch now always outlined (not just when selected —
  White was invisible otherwise on a light surface).
- **Reader/fallback font pickers didn't preview in their own typeface**
  (KDE's searchable reader-font list already did; its "Fallback font"
  combo and Android's whole font UI didn't). Android's "Reader font" and
  "Fallback family" segmented buttons now pass `fontFamily` on each
  `Text`; KDE's "Fallback font" `ComboBox` gained a custom `delegate` +
  `contentItem` styled per-family.
- **No "Reset to defaults."** Android: a confirm-dialog-gated button calling
  `updateSettings { RsvpSettings() }` — which is also why `accentArgb`'s
  *default* changed from a hardcoded amber to `0L` (follow Material You),
  matching KDE's own default (`accentColor == ""`) instead of contradicting
  it. KDE: a footer button opening a `Kirigami.PromptDialog` that resets
  every `rsvpEngine`/`settingsStore` property to its documented default.
- **Live settings preview.** Both apps' Settings screens now render an
  actual `WordDisplay`/`FocusFrame` pair (sample word "Reading", a static
  `orpIndex` matching `computeOrpIndex("Reading")` since there's no engine
  document loaded here) right above the font-size/pivot-column/vertical-
  position controls, so dragging them shows the effect immediately instead
  of requiring a trip to the reader. (Note for future edits: KDE's existing
  slider is labelled "Pivot column (%)", not "horizontal position" — kept
  consistent between apps and with the preview's own wording.)
- **Library rows showed a raw word count.** Both apps now show
  `"MM:SS (P%)"` — remaining reading time at the current WPM and percent
  left — approximating words-read as `lastChunkIndex * chunkSize` rather
  than re-tokenizing the whole document per row.
- **Launcher icon ignored Material You theming.** Added
  `res/drawable/ic_launcher_monochrome.xml` (the same glyph, single-color
  for the system to tint) and referenced it from both adaptive-icon XMLs —
  Android 13+ themed icons now work.

Verification: `:engine:test` (71 tests, 9 suites) and KDE's `ctest` (11
suites, adds `RsvpSkipTest`) all green; `:app:assembleDebug`/`lintDebug`
clean; KDE `cmake --build` clean and its Settings/Library QML changes
screenshotted via the `RSVP_TEST_SHOT_DIR`/`RSVP_TEST_OPEN_SETTINGS`
harness on the user's real display (preview, reset button, new accent
list, and font-per-entry all confirmed rendering correctly) before that
session ended. **Not** re-verified on the phone — a fresh debug APK still
needs installing over the one already tested.

**KDE dead-input bug + slider/preview follow-ups → shipped in `v0.1.5`
(Sep 2026, pushed to `main`)** — the user reported the `v0.1.4`-plus-fixes
KDE build had **no clickable buttons anywhere**, and asked for two more
things on Android once that was sorted:

- **Root cause, found via a from-scratch offline synthetic-click harness**
  (`QTest::mouseClick` + `QT_QPA_PLATFORM=offscreen`, since Wayland doesn't
  support in-process synthetic input and the user couldn't be asked to
  keep testing live): `SettingsPage.qml`'s `positionPreviewOverlay` Item
  was permanently parented into `applicationWindow().overlay`
  (`QQuickOverlay`). Overlay only expects transient `Popup`s tracked via
  open/close lifecycle signals — a plain, always-present `Item` parented
  into it (even while `visible: false`) makes it start intercepting every
  mouse press/release for the whole window, forever, with no visible
  symptom. Fixed by wrapping it in a `Loader` (`active: pivotSlider.pressed
  || verticalSlider.pressed`) so it's only ever created/parented while a
  position slider is actually being dragged. Confirmed via git-bisecting
  the diff file-by-file against `HEAD` (reverting only `SettingsPage.qml`
  fixed it on its own), then via the user's own screenshots of a fully
  working library + reader.
- **Android's WPM slider redone** to match the already-correct "word(s)
  per flash" slider: dropped the custom `Canvas`+`majorTickCount` dot
  overlay (buggy-looking across several rounds) for the native
  Material3 `steps` rendering, 10 dots at 100 WPM increments.
- **Android custom-WPM field.** Since native `steps` only offers 10 round
  presets, added a `WpmControl` composable: the 10-dot slider plus a
  narrow "Custom" `OutlinedTextField` accepting any exact value in the
  engine's real `60..1500` range, committing on IME Done / focus-loss (not
  per-keystroke) and resyncing from external changes (slider drags, Reset
  to defaults) via `LaunchedEffect`.
- **Position-preview vs. real-reader mismatch, both apps.** The Settings-
  page live preview (and KDE's full-window drag overlay) used different
  margin constants than the real reader, so a slider position didn't
  visually land in the same spot in both places. Fixed the horizontal
  margins exactly (KDE: 0; Android: 24dp) and the vertical margin constant
  to match (`Kirigami.Units.gridUnit` / 24dp); vertical still isn't
  pixel-exact in either app since the real reader's available height is
  reduced by a footer (chapter/time labels + playback controls) whose
  height isn't a fixed constant — documented as a known residual gap in
  code comments, not silently left as a claimed-perfect fix.

Verification: KDE `ctest` 11/11 green, full `cmake --build` clean, RPM
repackaged (`rsvp-reader-0.1.5-1.x86_64.rpm`). Android `:engine:test` 71
green, `:app:assembleDebug`/`lintDebug` clean (0 errors), fresh APK built
at `versionCode 10` / `0.1.5`. The click-fix was confirmed working by the
user on real hardware via screenshots; the WPM/custom-field/position-
preview changes shipped in the same APK build but were **not** individually
re-confirmed by the user before this release.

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

### 1. Build & verify the Android app — ⚙️ BUILDS + LINTS clean as of `v0.1.7` (Sep 2026; `v0.1.8` app changes uncompiled); not yet run

```
cd android
export JAVA_HOME=<a JDK 21>          # AGP 8.11 wants 17-21; JDK 21 used here
export ANDROID_HOME=<sdk>            # needs platforms;android-36, build-tools;36.0.0
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk (versionCode 13 / 0.1.8)
./gradlew :app:lintDebug           # 0 errors
./gradlew :engine:test             # 75 green across 10 suites
```

Material 3 Expressive + predictive back + animations pass (`v0.1.7`, see
"Current status" — build/lint/unit-test only, **entirely
runtime-unverified**, no device or emulator was available:
- Edge-swipe back from the Reader (or Settings/Chapters/Normal view) scales
  the departing screen down while it fades, tracking the finger live and
  revealing the screen beneath, rather than an instant crossfade; a tap on
  a back button/arrow plays the same transition to completion.
- Play/pause in the Reader morphs its icon instead of swapping instantly;
  every transport button (restart, both skips, play/pause) visibly presses
  down and springs back. Focus mode's top-bar chrome and footer fade instead
  of popping. The fullscreen icon rotates/fades between its two states.
- A Library row can be swiped either direction to delete, showing a red
  "Undo" background and snackbar; the trailing trash button does the same
  thing. Library rows animate in/out/reorder. Chapters' expand/collapse
  chevron rotates instead of swapping icons.
- Settings' accent-colour swatches grow and thicken their border when
  selected instead of snapping.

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
sudo dnf install cmake gcc-c++ rpm-build golang \
  qt6-qtbase-devel qt6-qtdeclarative-devel     # Qt 6.9+; no Kirigami since the M3E rebuild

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

### 4. GitHub release — ✅ `v0.1.0`, `v0.1.3`, `v0.1.4`, `v0.1.5`, `v0.1.6`, `v0.1.7`, `v0.1.8` cut

`v0.1.0` has `rsvp-reader-0.1.0-1.x86_64.rpm` and `app-debug.apk` attached;
`v0.1.3` — EPUB & DOCX support — `rsvp-reader-0.1.3-1.x86_64.rpm` + APK.
`v0.1.4` — the KDE reader-UX overhaul — shipped RPM only at the time; its
Android counterpart landed in `v0.1.5` instead. `v0.1.5` — the KDE
dead-input fix plus the WPM-slider/custom-field/position-preview follow-ups
(see "KDE dead-input bug + slider/preview follow-ups" above) — has both
`rsvp-reader-0.1.5-1.x86_64.rpm` and `app-debug.apk` (`versionCode 10` /
`0.1.5`) attached. `v0.1.6` — the stale chunk-index resume fix and the KDE
GUI-thread-blocking article-extraction fix (see "Stale-resume +
GUI-thread-blocking fixes" above) — has `rsvp-reader-0.1.6-1.x86_64.rpm`
and `app-debug.apk` (`versionCode 11` / `0.1.6`) attached. `v0.1.7` —
Android's Material 3 Expressive/predictive-back/animations pass (see
"Android Material 3 Expressive + predictive back + animations pass"
above) — is Android-only: `app-debug.apk` (`versionCode 12` / `0.1.7`)
attached, no RPM (KDE is unchanged, still at `v0.1.6`). `v0.1.8` — the
library time-left fix, both apps (`versionCode 13` / `0.1.8`, KDE
`0.1.8`) — was cut from a session that couldn't build either app, so it
has **no binaries attached yet**. Release notes
flag the same runtime-unverified caveats as the "Build & verify the
Android app" section above for anything not directly confirmed by the
user. No CI/release-automation workflow in this repo (yet).

## Notes for whoever does this

- The Android APK above is **debug-signed** — installs fine for
  sideloading, not suitable for Play Store distribution as-is. Since
  `v0.1.8` the debug key is the committed `android/app/debug.keystore`
  (standard `android`/`androiddebugkey` credentials, wired in
  `app/build.gradle.kts`), not the machine's `~/.android/debug.keystore`.
  Releases up to `v0.1.7` were signed by a per-machine key that was lost
  when the build box was reset, so `v0.1.8` can't install over `v0.1.7`
  (uninstall first, which wipes the library); every later release must
  keep using the committed key, or it breaks updates again. If you want a real release-signed build instead,
  that means generating a signing keystore and wiring it into
  `app/build.gradle.kts`'s `signingConfigs` — nothing here currently
  assumes one exists, so treat that as a deliberate, separate decision
  before publishing anywhere beyond direct APK distribution.
- Don't invent verification you didn't actually do — if a step above
  wasn't checked on real hardware, say so rather than assuming the written
  code is correct just because it compiles.
