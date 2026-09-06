# RSVP Reader

An RSVP (Rapid Serial Visual Presentation) speed-reading app — in the
spirit of the Reedy app — for **Android** and **Fedora KDE (Plasma)**.

Both flash text one chunk at a time at a speed you control, with the same
feature set (speed/chunk-size control, ORP pivot-letter highlighting, pause
tuning, font/appearance settings, a reading library) and deep OS
integration for how text gets *into* the app — but they're two independent,
idiomatically-native codebases, not a shared cross-platform port:

| | Android | Fedora KDE |
|---|---|---|
| Stack | Kotlin, Jetpack Compose, Material 3 Expressive | C++20, Qt6, Kirigami (KDE Frameworks 6) |
| "Share into the app" | Android sharesheet (`ACTION_SEND`) + text-selection toolbar (`ACTION_PROCESS_TEXT`) | Drag & drop, CLI arg, "Open With" from Dolphin, clipboard-read from the tray |
| Styling | Material 3 Expressive, Material You dynamic color | Real Kirigami/Breeze widgets — Plasma theming comes for free |
| Details | [`android/README.md`](android/README.md) | [`kde/README.md`](kde/README.md) |

## Why two separate codebases

The KDE app could have been a Kotlin/Compose-Multiplatform port sharing
code with Android, at the cost of only approximating Plasma's look. Native
C++/Qt6/Kirigami was chosen instead so it actually *is* a Plasma app —
real Breeze theming, real Kirigami components — not a Kotlin app wearing a
KDE-flavored skin. The tradeoff is that the RSVP engine, settings model,
and article-extraction heuristic are implemented twice (once in Kotlin
under `android/engine/`, once in C++ under `kde/src/`), kept intentionally
close in design so the two apps behave the same way, but with no shared
code.

## Verification status (read this before assuming it works)

This was built inside a sandboxed Ubuntu container with no Android SDK, no
KDE Frameworks 6, and network access that blocked Google's Maven repo
(`dl.google.com`). Given those constraints, here's what was **actually**
compiled and unit tested versus what was written and reviewed but not
build-verified:

- ✅ **`android/engine/`** — the pure-Kotlin RSVP engine, tokenizer, and
  article extractor. Real `gradle test`, 26 passing assertions, zero
  warnings.
- ✅ **`kde/` core library** (`RsvpEngine`, `RsvpTokenizer`, `ArticleExtractor`,
  `LibraryModel`, `SettingsStore`, `SingleInstanceGuard`, `NotificationHelper`)
  — real `cmake --build` + `ctest`, 4 QtTest suites, all passing, clean
  under `-Wall -Wextra`. Buildable with `-DBUILD_QML_UI=OFF` wherever Qt6 is
  available, KDE Frameworks or not.
- ⚠️ **`android/app/`** (the actual Android app: Compose UI, Room, DataStore,
  the manifest) — written and reviewed, **not compiled**, because the
  Android Gradle Plugin and every AndroidX package live on Google's Maven
  repo, which this environment's network policy blocked outright.
- ⚠️ **`kde/qml/` + `kde/src/main.cpp`** (the Kirigami desktop shell) —
  written against the current KF6 Kirigami QML API and reviewed carefully,
  **not compiled or run**, because this container's Ubuntu base only has
  KF5's Kirigami2 available, not KF6, and there's no real Plasma session
  here to check the visuals against anyway.

Each subproject's README has the exact commands to build and verify the
unverified half yourself (an Android SDK + network to Google's Maven for
the app; `kf6-kirigami-devel` and friends on real Fedora for the desktop
shell). **[`CLAUDE.md`](CLAUDE.md)** has the concrete step-by-step for
finishing that verification and cutting a release (APK + RPM) from a
machine that actually has that tooling.

## License

MIT — see [`LICENSE`](LICENSE).
