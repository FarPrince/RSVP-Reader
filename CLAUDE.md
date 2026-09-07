# RSVP Reader — project notes for Claude Code

Two independent, idiomatically-native RSVP (speed-reading) apps sharing a
design, not code:

- `android/` — Kotlin + Jetpack Compose + Material 3 Expressive.
- `kde/` — C++20 + Qt6 + Kirigami (KDE Frameworks 6).

Full context (feature set, architecture rationale, per-app details) is in
the root `README.md`, `android/README.md`, and `kde/README.md` — read
those first.

## Current status

Both halves now compile for real. The KDE app was built, run, and packaged
on a Fedora KDE machine (Qt 6.11, KF6 Kirigami 6.29). The Android app now
builds a debug APK (AGP 8.11.2, Kotlin 2.2.21, JDK 21) but has not been
installed or run on a device/emulator.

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
  instead of a hardcoded `qrc:/qt/qml/…` path. With this project's
  `cmake_minimum_required(3.16)` the Qt `QTP0001` policy is OLD, so
  `qt_add_qml_module` puts resources under `qrc:/io/github/farprince/…`,
  not `qrc:/qt/qml/…` — the old hardcoded path 404'd and the app exited -1.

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

### 1. Build & verify the Android app — ⚙️ BUILDS, not yet run

```
cd android
export JAVA_HOME=<a JDK 21>          # AGP 8.11 wants 17-21; JDK 21 used here
export ANDROID_HOME=<sdk>            # needs platforms;android-36, build-tools;36.0.0
./gradlew :app:assembleDebug        # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:lintDebug           # 0 errors / 12 benign warnings as of now
./gradlew :engine:test             # 26 green
```

Still to do — install on a device/emulator and check:
- Sharing a URL or text from a browser into RSVP Reader shows up correctly
  (`ACTION_SEND`).
- Selecting text anywhere and choosing "RSVP Reader" from the
  text-selection toolbar works (`ACTION_PROCESS_TEXT`).
- Speed/chunk-size/font/theme settings actually change playback and persist
  across restarts (Room + DataStore).
- Material You dynamic color looks right, light and dark. (Note: the theme
  now uses the stable `MaterialTheme`, not `MaterialExpressiveTheme` —
  see the fixes list above.)

If a dependency needs another bump, the constraint chain is: Room needs
KSP, KSP tracks Kotlin and currently tops out at `2.2.21-2.0.5`, so the
app's Kotlin can't move past 2.2.21 until KSP catches up.

### 2. Build & verify the KDE app — ✅ DONE (Fedora 44, Sep 2026)

```
sudo dnf install cmake extra-cmake-modules gcc-c++ rpm-build \
  qt6-qtbase-devel qt6-qtdeclarative-devel kf6-kirigami-devel

cd kde
cmake -B build
cmake --build build -j$(nproc)
./build/rsvp-reader
```

Builds clean and runs (see "Current status" above for exactly what was and
wasn't checked through the GUI). Still worth doing on the next pass, ideally
click-tested under Plasma:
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

### 4. GitHub release — ✅ `v0.1.0` cut, both artifacts attached

`v0.1.0` has `rsvp-reader-0.1.0-1.x86_64.rpm` and `app-debug.apk` attached.
Release notes flag that neither has been runtime-tested on real hardware
yet. Re-cut or edit the notes once that's done. No CI/release-automation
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
