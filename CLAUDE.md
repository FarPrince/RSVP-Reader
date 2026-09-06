# RSVP Reader — project notes for Claude Code

Two independent, idiomatically-native RSVP (speed-reading) apps sharing a
design, not code:

- `android/` — Kotlin + Jetpack Compose + Material 3 Expressive.
- `kde/` — C++20 + Qt6 + Kirigami (KDE Frameworks 6).

Full context (feature set, architecture rationale, per-app details) is in
the root `README.md`, `android/README.md`, and `kde/README.md` — read
those first.

## Current status

The KDE/Fedora half is now built, run, and packaged for real on a Fedora
KDE machine (Qt 6.11, KF6 Kirigami 6.29). The Android half still hasn't
been compiled.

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
  article extractor — `cd android/engine && gradle test`, 26 passing
  assertions (verified in the original cloud sandbox).
- ⚠️ **Written, reviewed, never compiled**: `android/app/` (the actual
  Android app — Compose UI, Room, DataStore, the manifest). Needs a real
  Android SDK + network to Google's Maven.

### Fixes made while getting the KDE app to build (already committed)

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

### Known cosmetic issue (not blocking)

`Main.qml:*: QML …Page: Created graphical object was not placed in the
graphics scene.` prints to stderr on startup for the `pageStack`
`initialPage` (and any pushed page). It's Kirigami PageRow noise during
page instantiation — the pages render fine (see screenshots) and the app
is fully usable. Left alone rather than chasing a Kirigami-internal
warning.

## What's left — do this in a local session with real tooling

If you're picking this up in a local Claude Code session (or a human is,
following these same steps), here's the concrete path to a real release
with a working APK and RPM attached:

### 1. Build & verify the Android app

```
cd android
./gradlew assembleDebug
./gradlew :app:lint          # optional, catches manifest/resource issues
```

Needs an Android SDK (`ANDROID_HOME` set; `sdkmanager` can provision
`platforms;android-36` and `build-tools;36.0.0` per `app/build.gradle.kts`'s
`compileSdk`/`targetSdk`) and normal internet access to Google's Maven.
If a dependency version in `android/build.gradle.kts` or
`android/app/build.gradle.kts` fails to resolve, it's pinned to what was
current at write time — bump it to the latest per
[developer.android.com/jetpack/androidx/versions](https://developer.android.com/jetpack/androidx/versions).

Then actually install it on a device/emulator and check:
- Sharing a URL or text from a browser into RSVP Reader shows up correctly
  (`ACTION_SEND`).
- Selecting text anywhere and choosing "RSVP Reader" from the
  text-selection toolbar works (`ACTION_PROCESS_TEXT`).
- Speed/chunk-size/font/theme settings actually change playback and persist
  across restarts.
- The Material 3 Expressive theme and Material You dynamic color look
  right, light and dark.

The debug APK lands at `android/app/build/outputs/apk/debug/app-debug.apk`
— that's what should be attached to the release (see "Debug-signed" note
below; nothing further to do to make it installable).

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

### 4. Create the GitHub release

A **KDE-only `v0.1.0` release** (RPM attached, APK noted as "to follow")
is cut from this same local pass. When the APK exists, attach it to that
same release:

```
gh release upload v0.1.0 android/app/build/outputs/apk/debug/app-debug.apk
```

There's no CI/release-automation workflow in this repo (yet).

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
