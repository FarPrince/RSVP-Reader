cmake_minimum_required(VERSION 3.16)
project(rsvpreader VERSION 0.1.11 LANGUAGES CXX C)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_AUTOMOC ON)
set(CMAKE_AUTORCC ON)
set(CMAKE_AUTOUIC ON)

include(GNUInstallDirs)

# BUILD_QML_UI=OFF builds only the plain-Qt6 core library and its QtTest suite.
# This is the mode used to build/test this project without Fedora's KDE Frameworks 6
# packages installed (see README.md) -- the QML desktop shell needs Qt Quick.
option(BUILD_QML_UI "Build the Material 3 Expressive Qt Quick desktop UI" ON)
option(BUILD_TESTING_RSVP "Build the QtTest unit test suite for the core library" ON)

find_package(Qt6 6.4 REQUIRED COMPONENTS Core Concurrent Network Sql DBus)

# ---------------------------------------------------------------------------
# rsvpcore: RSVP engine, settings, library persistence, article extraction.
# Depends only on Qt6 Core/Network/Sql/DBus, so it builds anywhere Qt6 does.
# ---------------------------------------------------------------------------
add_library(rsvpcore STATIC
    src/RsvpChunk.h
    src/RsvpSettings.h
    src/Chapter.h
    src/RsvpTokenizer.h
    src/RsvpTokenizer.cpp
    src/RsvpEngine.h
    src/RsvpEngine.cpp
    src/HtmlText.h
    src/HtmlText.cpp
    src/ArticleExtractor.h
    src/ArticleExtractor.cpp
    src/ArticleFetcher.h
    src/ArticleFetcher.cpp
    src/ExternalReadability.h
    src/ExternalReadability.cpp
    src/DocumentExtractor.h
    src/DocumentExtractor.cpp
    src/SettingsStore.h
    src/SettingsStore.cpp
    src/ReadingSession.h
    src/LibraryModel.h
    src/LibraryModel.cpp
    src/SingleInstanceGuard.h
    src/SingleInstanceGuard.cpp
    src/NotificationHelper.h
    src/NotificationHelper.cpp
    src/ScreenInhibitor.h
    src/ScreenInhibitor.cpp
    src/third_party/miniz.h
    src/third_party/miniz.c
    src/M3Scheme.h
    src/M3Scheme.cpp
    src/ThemeBridge.h
    src/ThemeBridge.cpp
)
target_include_directories(rsvpcore PUBLIC src)

# material-color-utilities (Apache-2.0), the subset M3Scheme needs: HCT and the
# TonalSpot / Vibrant / Expressive dynamic schemes. See its README.md.
set(MCU_DIR src/third_party/mcu/cpp)
add_library(mcu STATIC
    ${MCU_DIR}/cam/cam.cc
    ${MCU_DIR}/cam/hct.cc
    ${MCU_DIR}/cam/hct_solver.cc
    ${MCU_DIR}/cam/viewing_conditions.cc
    ${MCU_DIR}/contrast/contrast.cc
    ${MCU_DIR}/dislike/dislike.cc
    ${MCU_DIR}/dynamiccolor/dynamic_color.cc
    ${MCU_DIR}/dynamiccolor/dynamic_scheme.cc
    ${MCU_DIR}/dynamiccolor/material_dynamic_colors.cc
    ${MCU_DIR}/palettes/tones.cc
    ${MCU_DIR}/scheme/scheme_expressive.cc
    ${MCU_DIR}/scheme/scheme_tonal_spot.cc
    ${MCU_DIR}/scheme/scheme_vibrant.cc
    ${MCU_DIR}/utils/utils.cc
)
target_include_directories(mcu PUBLIC src/third_party/mcu)
target_compile_options(mcu PRIVATE -w)
set_target_properties(mcu PROPERTIES POSITION_INDEPENDENT_CODE ON AUTOMOC OFF)
target_link_libraries(rsvpcore PRIVATE mcu)
target_link_libraries(rsvpcore PUBLIC Qt6::Core Qt6::Concurrent Qt6::Network Qt6::Sql Qt6::DBus)

# Vendored third-party C: don't hold it to this project's warning flags.
set_source_files_properties(src/third_party/miniz.c PROPERTIES COMPILE_OPTIONS "-w")

# Dev tool, not installed: regenerates the Android app's preset colour schemes
# from the same code (see tools/android-schemes.cpp).
add_executable(android-schemes EXCLUDE_FROM_ALL tools/android-schemes.cpp)
target_link_libraries(android-schemes PRIVATE rsvpcore)

# ---------------------------------------------------------------------------
# Material 3 Expressive desktop shell: plain Qt Quick (no Kirigami) with the
# M3E component module in qml/M3E, adapted from
# github.com/FarPrince/material-3-expressive-qt. Needs Qt Quick, Quick
# Controls, Shapes and Dialogs, Qt 6.9 or newer (Fedora: qt6-qtdeclarative-devel).
# ---------------------------------------------------------------------------
if(BUILD_QML_UI)
    # 6.9: RectangularShadow (elevation) and per-corner Rectangle radii.
    find_package(Qt6 6.9 REQUIRED COMPONENTS Widgets Qml Quick QuickControls2)

    # QTP0001 NEW: put the compiled-in QML module under qrc:/qt/qml/<URI>, which
    # is on QML's default import path. With the OLD default (implied by
    # cmake_minimum_required(3.16)) the module lands at qrc:/io/github/... --
    # found only via the build-tree qmldir that CMake writes to disk, so an
    # *installed* binary can't resolve `loadFromModule(...)` and exits -1.
    qt_policy(SET QTP0001 NEW)
    qt_policy(SET QTP0004 NEW)

    add_library(rsvptray STATIC src/TrayIcon.h src/TrayIcon.cpp)
    target_link_libraries(rsvptray PUBLIC Qt6::Widgets rsvpcore)

    qt_add_executable(rsvp-reader
        src/main.cpp
        src/DocumentLoader.h
        src/DocumentLoader.cpp
    )
    target_compile_definitions(rsvp-reader PRIVATE RSVP_VERSION="${PROJECT_VERSION}")

    # Embed the app icon so an uninstalled build still has a Task Manager icon
    # (QIcon::fromTheme fallback in main.cpp). BASE strips the packaging/ dir so
    # the resource path is :/io.github.farprince.rsvpreader.svg.
    qt_add_resources(rsvp-reader "appicon"
        PREFIX "/"
        BASE "packaging"
        FILES packaging/io.github.farprince.rsvpreader.svg
    )

    target_link_libraries(rsvp-reader PRIVATE
        rsvpcore
        rsvptray
        Qt6::Widgets
        Qt6::Qml
        Qt6::Quick
        Qt6::QuickControls2
    )

    # -----------------------------------------------------------------------
    # go-readability: built from source (readeck/go-readability v2, MIT) and
    # installed to <prefix>/libexec/rsvp-reader/. ArticleFetcher runs it as
    # the primary web-article extractor, falling back to the C++ heuristic.
    # Needs a Go toolchain + network at build time; the resulting binary is
    # static and adds no runtime RPM dependency. Turn off with
    # -DBUNDLE_GO_READABILITY=OFF (the app still works, heuristic-only).
    # -----------------------------------------------------------------------
    option(BUNDLE_GO_READABILITY "Build and bundle readeck/go-readability for web-article extraction" ON)
    if(BUNDLE_GO_READABILITY)
        set(GO_READABILITY_VERSION "v2.1.2" CACHE STRING
            "Version of codeberg.org/readeck/go-readability/v2 to bundle (a tag like v2.1.2, or 'latest')")
        find_program(GO_EXECUTABLE go)
        if(NOT GO_EXECUTABLE)
            message(FATAL_ERROR
                "Go toolchain not found. Install it (Fedora: sudo dnf install golang), "
                "or reconfigure with -DBUNDLE_GO_READABILITY=OFF.")
        endif()
        set(GO_READABILITY_BIN ${CMAKE_BINARY_DIR}/go-readability)
        add_custom_command(
            OUTPUT ${GO_READABILITY_BIN}
            COMMAND ${CMAKE_COMMAND} -E env
                    GOBIN=${CMAKE_BINARY_DIR}
                    GOFLAGS=
                    ${GO_EXECUTABLE} install
                    codeberg.org/readeck/go-readability/v2/cmd/go-readability@${GO_READABILITY_VERSION}
            COMMENT "Building bundled go-readability (${GO_READABILITY_VERSION}) -- needs Go + network"
            VERBATIM
        )
        add_custom_target(go-readability-bin ALL DEPENDS ${GO_READABILITY_BIN})
        add_dependencies(rsvp-reader go-readability-bin)
        install(PROGRAMS ${GO_READABILITY_BIN}
                DESTINATION ${CMAKE_INSTALL_LIBEXECDIR}/rsvp-reader)
    endif()

    # The M3E component module (tokens, scheme, buttons, sliders, ...). Its
    # own QML module so the app imports it as `import M3E`, like the guideline.
    set_source_files_properties(qml/M3E/Theme.qml qml/M3E/Icons.qml
        PROPERTIES QT_QML_SINGLETON_TYPE TRUE)
    qt_add_qml_module(m3e
        URI M3E
        VERSION 1.0
        STATIC
        RESOURCE_PREFIX /qt/qml
        OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/M3E
        QML_FILES
            qml/M3E/Theme.qml
            qml/M3E/Icons.qml
            qml/M3E/Scheme.qml
            qml/M3E/StateLayer.qml
            qml/M3E/Icon.qml
            qml/M3E/PillButton.qml
            qml/M3E/IconButton.qml
            qml/M3E/ConnectedButtonGroup.qml
            qml/M3E/PlayPauseButton.qml
            qml/M3E/MSwitch.qml
            qml/M3E/MSlider.qml
            qml/M3E/WavySlider.qml
            qml/M3E/FadeThrough.qml
            qml/M3E/Card.qml
            qml/M3E/Chip.qml
            qml/M3E/Snackbar.qml
            qml/M3E/NavRail.qml
            qml/M3E/FloatingToolbar.qml
            qml/M3E/ListGroup.qml
            qml/M3E/ListRow.qml
            qml/M3E/MDialog.qml
            qml/M3E/MTextField.qml
            qml/M3E/MScrollBar.qml
            qml/M3E/WheelScroll.qml
            qml/M3E/MMenu.qml
        RESOURCES
            qml/M3E/fonts/MaterialIconsRound-Regular.otf
    )
    # AOT-compiled QML references private Qt symbols, which makes RPM require
    # Qt_X.Y_PRIVATE_API and blocks every Qt minor upgrade. Bytecode only avoids that.
    set_target_properties(m3e PROPERTIES QT_QMLCACHEGEN_ARGUMENTS "--only-bytecode")

    qt_add_qml_module(rsvp-reader
        URI io.github.farprince.rsvpreader
        VERSION 1.0
        QML_FILES
            qml/Main.qml
            qml/ReaderPage.qml
            qml/LibraryPage.qml
            qml/SettingsPage.qml
            qml/WordDisplay.qml
            qml/FocusFrame.qml
            qml/DocumentView.qml
            qml/ContentsPanel.qml
            qml/FontPicker.qml
            qml/Format.js
    )
    # AOT-compiled QML references private Qt symbols, which makes RPM require
    # Qt_X.Y_PRIVATE_API and blocks every Qt minor upgrade. Bytecode only avoids that.
    set_target_properties(rsvp-reader PROPERTIES QT_QMLCACHEGEN_ARGUMENTS "--only-bytecode")
    target_link_libraries(rsvp-reader PRIVATE m3eplugin)

    install(TARGETS rsvp-reader DESTINATION ${CMAKE_INSTALL_BINDIR})
    install(FILES packaging/io.github.farprince.rsvpreader.desktop
            DESTINATION ${CMAKE_INSTALL_DATADIR}/applications)
    install(FILES packaging/io.github.farprince.rsvpreader.appdata.xml
            DESTINATION ${CMAKE_INSTALL_DATADIR}/metainfo)
    install(FILES packaging/io.github.farprince.rsvpreader.svg
            DESTINATION ${CMAKE_INSTALL_DATADIR}/icons/hicolor/scalable/apps)

    # ---------------------------------------------------------------------
    # `cpack -G RPM` (after a normal build) produces rsvp-reader-<version>.rpm
    # from the install() rules above. Needs `rpmbuild` (Fedora: `rpm-build`).
    # ---------------------------------------------------------------------
    set(CPACK_PACKAGE_NAME "rsvp-reader")
    set(CPACK_PACKAGE_VENDOR "FarPrince")
    set(CPACK_PACKAGE_VERSION ${PROJECT_VERSION})
    set(CPACK_PACKAGE_DESCRIPTION_SUMMARY "Read text and articles fast with RSVP")
    set(CPACK_RPM_PACKAGE_DESCRIPTION
"RSVP Reader flashes text one chunk at a time at a speed you control, with ORP
pivot-letter highlighting, pause tuning, a SQLite reading library, and heuristic
article extraction from a URL. Native C++/Qt6 Quick in Material 3 Expressive;
colours follow your Plasma accent and light/dark setting.")
    set(CPACK_PACKAGE_HOMEPAGE_URL "https://github.com/FarPrince/RSVP-Reader")
    set(CPACK_PACKAGING_INSTALL_PREFIX "/usr")
    set(CPACK_GENERATOR "RPM")
    set(CPACK_RPM_FILE_NAME "RPM-DEFAULT")
    set(CPACK_RPM_PACKAGE_LICENSE "GPL-3.0-or-later")
    set(CPACK_RPM_PACKAGE_GROUP "Applications/Text")
    set(CPACK_RPM_PACKAGE_AUTOREQPROV YES)
    set(CPACK_RPM_PACKAGE_REQUIRES "qt6-qtbase >= 6.9, qt6-qtdeclarative >= 6.9")
    include(CPack)
endif()

# ---------------------------------------------------------------------------
# QtTest suite for rsvpcore. Uses QTEST_GUILESS_MAIN so it runs headlessly
# (no X11/Wayland display needed), which is what makes it runnable in CI/
# sandboxed containers.
# ---------------------------------------------------------------------------
if(BUILD_TESTING_RSVP)
    enable_testing()
    find_package(Qt6 REQUIRED COMPONENTS Test)

    foreach(test_name IN ITEMS
        RsvpTokenizerTest
        RsvpEngineTest
        RsvpMetricsTest
        RsvpSeekTest
        RsvpSkipTest
        ArticleExtractorTest
        ArticleFetcherTest
        DocumentExtractorTest
        ChapterModelTest
        LibraryModelTest
        ScreenInhibitorTest
        SettingsStoreTest
        ThemeBridgeTest
    )
        add_executable(${test_name} tests/${test_name}.cpp)
        target_link_libraries(${test_name} PRIVATE rsvpcore Qt6::Test)
        add_test(NAME ${test_name} COMMAND ${test_name})
    endforeach()
endif()
