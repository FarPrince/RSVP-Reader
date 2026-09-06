# RSVP Reader — project notes for Claude Code

Two independent, idiomatically-native RSVP (speed-reading) apps sharing a
design, not code:

- `android/` — Kotlin + Jetpack Compose + Material 3 Expressive.
- `kde/` — C++20 + Qt6 + Kirigami (KDE Frameworks 6).

Full context (feature set, architecture rationale, per-app details) is in
the root `README.md`, `android/README.md`, and `kde/README.md` — read
those first.

## Current status

Everything was built and pushed from a cloud sandbox (Ubuntu 24.04, no
Android SDK, no KF6, and outbound network to Google's Maven repo
(`dl.google.com`/`maven.google.com`) blocked by that sandbox's network
policy). Given those constraints:

- ✅ **Verified**: `android/engine/` (pure-Kotlin RSVP engine/tokenizer/
  article extractor — `cd android/engine && gradle test`, 26 passing
  assertions) and `kde/`'s core library (`RsvpEngine`, `RsvpTokenizer`,
  `ArticleExtractor`, `LibraryModel`, `SettingsStore`,
  `SingleInstanceGuard`, `NotificationHelper` — `cmake -B build
  -DBUILD_QML_UI=OFF && cmake --build build && ctest --test-dir build`, 4
  QtTest suites, all passing, clean under `-Wall -Wextra`).
- ✅ **Smoke-tested but not the real thing**: `kde/CMakeLists.txt`'s CPack
  RPM config (`cpack -G RPM` after a build) was verified end-to-end against
  a throwaway executable in that same sandbox (real `rpmbuild`, valid
  `.rpm` produced with correct metadata) — confirming the CPack/RPM
  *mechanism* works, not that the real app packages correctly, since that
  needs the KF6 build below to succeed first.
- ⚠️ **Written, reviewed, never compiled**: `android/app/` (the actual
  Android app — Compose UI, Room, DataStore, the manifest) and
  `kde/qml/` + `kde/src/main.cpp` (the Kirigami desktop shell). These need
  a real Android SDK / real Fedora KF6 install respectively, neither of
  which existed in the sandbox that wrote them.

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

### 2. Build & verify the KDE app

On real Fedora:

```
sudo dnf install cmake extra-cmake-modules gcc-c++ rpm-build \
  qt6-qtbase-devel qt6-qtdeclarative-devel kf6-kirigami-devel

cd kde
cmake -B build
cmake --build build -j$(nproc)
./build/rsvp-reader
```

Check under real Plasma:
- The window actually renders with Kirigami/Breeze styling (colors track
  your Plasma color scheme automatically — no manual dark/light toggle
  needed, so there shouldn't be one).
- Drag a link or some selected text onto the window and it starts reading.
- `./build/rsvp-reader some/file.txt` and a second concurrent launch both
  forward to the one running window instead of opening a duplicate
  (`SingleInstanceGuard`).
- The tray icon shows up (Show / Read Clipboard / Quit) and a notification
  fires when a session finishes.
- Settings page sliders (speed, chunk size, pause tuning, font/size) update
  playback live and persist (`~/.config/rsvp-reader.ini` by default).

If something in `kde/qml/*.qml` doesn't compile against your KF6 version,
the C++ core (already unit-tested, see above) is the trustworthy half to
debug from — the bug is almost certainly in the QML, not the engine.

### 3. Package the RPM

Once the app builds and runs correctly above:

```
cd kde/build
cpack -G RPM
```

Produces `rsvp-reader-0.1.0-1.x86_64.rpm` (or similar — see
`CPACK_RPM_FILE_NAME` in `kde/CMakeLists.txt`). Sanity-check it:

```
rpm -qip rsvp-reader-*.rpm      # metadata looks right
rpm -qlp rsvp-reader-*.rpm      # binary, .desktop, appdata.xml, icon all present
sudo dnf install ./rsvp-reader-*.rpm   # actually install and run it
```

### 4. Create the GitHub release

Tag a version (e.g. `v0.1.0`) and create a GitHub release attaching both:

- `android/app/build/outputs/apk/debug/app-debug.apk`
- `kde/build/rsvp-reader-*.rpm`

Whatever's available locally — `gh release create v0.1.0 <apk> <rpm> --title
"v0.1.0" --generate-notes`, the GitHub web UI, or the GitHub MCP tools —
is fine; there's no CI/release-automation workflow in this repo (yet) to
defer to.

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
