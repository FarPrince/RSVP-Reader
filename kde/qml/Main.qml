import QtQuick
import QtQuick.Window
import QtQuick.Controls.Basic
import QtQuick.Dialogs as Dialogs
import M3E
import "Format.js" as Fmt

// The window: a Material 3 Expressive navigation rail (open-file FAB, Library, Reading, Settings) beside the three
// pages, which fade through each other. Colours come from ThemeBridge (the Plasma accent and light/dark setting)
// unless Settings overrides them; focus mode hides everything but the reader and goes full screen.
ApplicationWindow {
    id: root

    title: rsvpEngine.chunkCount > 0 && root.currentTitle.length > 0 ? root.currentTitle + " — RSVP Reader" : "RSVP Reader"
    width: 1280
    height: 820
    minimumWidth: 640
    minimumHeight: 480
    color: Theme.scheme.surface
    font.pixelSize: Theme.body
    // The Basic style's tooltips and text selection, in scheme colours.
    palette.toolTipBase: Theme.scheme.inverseSurface
    palette.toolTipText: Theme.scheme.fgInverseSurface
    palette.highlight: Theme.scheme.primary
    palette.highlightedText: Theme.scheme.fgPrimary
    palette.text: Theme.scheme.fgSurface
    palette.windowText: Theme.scheme.fgSurface

    // ── colour ──────────────────────────────────────────────────────────────
    // themeName: system | light | dark | black; accentColor "" = follow the desktop accent.
    readonly property bool darkTheme: settingsStore.themeName === "dark" || settingsStore.themeName === "black"
                                      || (settingsStore.themeName === "system" && themeBridge.prefersDark)
    readonly property string seedColor: settingsStore.accentColor.length > 0 ? settingsStore.accentColor
                                                                              : themeBridge.accentColor
    Binding {
        target: Theme
        property: "schemeJson"
        value: themeBridge.schemeJson(root.seedColor, root.darkTheme, settingsStore.themeName === "black")
    }
    Binding { target: Theme; property: "motionScale"; value: themeBridge.motionScale }

    // ── navigation ──────────────────────────────────────────────────────────
    // library | reader | settings
    property string page: "library"
    property bool focusMode: false
    readonly property bool hasDocument: rsvpEngine.chunkCount > 0

    function go(p) {
        if (p === "reader" && !root.hasDocument) return
        if (p !== "reader" && root.focusMode) root.setFocusMode(false)
        if (p !== "library") libraryPage.leave()
        root.page = p
    }
    function openReader() { root.go("reader") }
    function openSettings() { root.go("settings") }
    function openDocumentView() { root.go("reader"); readerPage.viewMode = "page" }
    function openChapters() { root.go("reader"); readerPage.contentsOpen = true }
    function openFile() { fileDialog.open() }

    // ── session bookkeeping (unchanged from the Kirigami UI) ─────────────────
    // Library id of the session open in the reader (0 = none). Its progress is written back on pause / finish /
    // close, and it is what a plain relaunch reopens.
    property double currentSessionId: 0
    property string currentTitle: ""

    function setCurrentSession(id) {
        root.currentSessionId = id
        settingsStore.lastSessionId = id
        const s = libraryModel.sessionById(id)
        root.currentTitle = s && s.title ? s.title : ""
    }
    function saveProgress() {
        if (root.currentSessionId > 0)
            libraryModel.updateProgress(root.currentSessionId, rsvpEngine.currentIndex, rsvpEngine.currentCharOffset)
    }
    // charOffset is chunk-size-independent; -1 = a row saved before it existed (falls back to the chunk index).
    function seekToSavedPosition(charOffset, chunkIndex) {
        rsvpEngine.seekToSavedPosition(charOffset, chunkIndex)
    }
    // Open a library row: resume where it was left, or start past an EPUB's front matter.
    function openSession(id) {
        const s = libraryModel.sessionById(id)
        if (!s || !s.text) return
        root.saveProgress()
        root.setCurrentSession(id)
        const chapters = Fmt.parseChapters(s.chaptersJson)
        if (s.lastChunkIndex > 0 || s.lastCharOffset > 0) {
            rsvpEngine.loadDocument(s.text, chapters, 0)
            root.seekToSavedPosition(s.lastCharOffset, s.lastChunkIndex)
        } else {
            rsvpEngine.loadDocument(s.text, chapters, s.firstChapterStartWord)
        }
    }

    // Hand any raw input -- a URL, a file path/URL, or a block of text -- to the C++ DocumentLoader, which works out
    // what it is and emits succeeded()/failed().
    function ingestSharedText(rawText) {
        const trimmed = rawText.trim()
        if (trimmed.length > 0) documentLoader.open(trimmed)
    }
    function acceptArticle(title, text, sourceUrl, chapters, startWordIndex) {
        if (!text || text.trim().length === 0) {
            root.showError("Nothing readable in that document.")
            return
        }
        root.saveProgress()
        const src = sourceUrl ? sourceUrl.toString() : ""
        const shownTitle = title && title.length > 0 ? title : (src.length > 0 ? src : "Shared text")
        const chapterList = chapters || []
        root.setCurrentSession(libraryModel.addSession(shownTitle, text, src, JSON.stringify(chapterList),
                                                       startWordIndex || 0))
        rsvpEngine.loadDocument(text, chapterList, startWordIndex || 0)
    }
    function showError(message) {
        console.warn("RSVP Reader:", message)
        snackbar.show(message)
    }
    function notify(message, action, onAction, onTimeout) {
        snackbar.show(message, action, onAction, onTimeout)
    }

    // ── window geometry: remember size/position, else open maximized ────────
    property bool _restoringGeometry: true
    // Set while focus mode drives the window fullscreen and back, so the transient geometry never overwrites the
    // user's saved state.
    property bool _suppressGeomSave: false
    function _saveWindowState() {
        if (_suppressGeomSave) return
        settingsStore.windowMaximized = (root.visibility === Window.Maximized)
        if (root.visibility === Window.Windowed)
            settingsStore.windowGeometry = Qt.rect(root.x, root.y, root.width, root.height)
    }
    Component.onCompleted: {
        const g = settingsStore.windowGeometry
        if (!settingsStore.windowMaximized && g.width > 0 && g.height > 0) {
            root.x = g.x; root.y = g.y; root.width = g.width; root.height = g.height
            root.visibility = Window.Windowed
        } else {
            root.visibility = Window.Maximized
        }
        _restoringGeometry = false
        // KWin's focus-stealing prevention can leave a fresh window visible but unfocused.
        root.requestActivate()

        if (startupResumeId > 0) {
            const s = libraryModel.sessionById(startupResumeId)
            if (s && s.text && s.text.length > 0) {
                root.setCurrentSession(startupResumeId)
                rsvpEngine.loadDocument(s.text, Fmt.parseChapters(s.chaptersJson), 0)
                root.seekToSavedPosition(s.lastCharOffset, s.lastChunkIndex)
            }
        }
    }
    onVisibilityChanged: if (!_restoringGeometry && !_suppressGeomSave) _saveWindowState()
    onXChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    onYChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    onWidthChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    onHeightChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    Timer {
        id: _geomSaveTimer
        interval: 400
        onTriggered: if (!root._suppressGeomSave) root._saveWindowState()
    }

    // ── focus mode: the reader alone, full screen ───────────────────────────
    Timer {
        id: _focusSettleTimer
        interval: 700 // ignore the compositor's resize churn, then resume persistence
        onTriggered: root._suppressGeomSave = false
    }
    function setFocusMode(on) {
        if (on === root.focusMode) return
        root.focusMode = on
        if (on) {
            if (root.page !== "reader") root.page = "reader"
            _suppressGeomSave = true
            _focusSettleTimer.stop()
            root.showFullScreen()
        } else {
            // KWin won't go straight from fullscreen to maximized; it passes through the normal state. Point that
            // normal geometry at the full work area first, so the intermediate frame is invisible.
            root.x = Screen.virtualX
            root.y = Screen.virtualY
            root.width = Screen.desktopAvailableWidth
            root.height = Screen.desktopAvailableHeight
            root.showNormal()
            root.showMaximized()
            settingsStore.windowMaximized = true
            _focusSettleTimer.restart()
        }
    }
    function debugToggleFocus() { root.setFocusMode(!root.focusMode) }

    Connections {
        target: rsvpEngine
        function onTextLoaded() { root.go("reader") }
        function onPlayingChanged() {
            if (rsvpEngine.isPlaying) {
                screenInhibitor.inhibit()
            } else {
                screenInhibitor.release()
                root.saveProgress()
            }
        }
        function onFinished() {
            screenInhibitor.release()
            root.saveProgress()
        }
        // A move while paused (seek, skip, chapter jump) is saved too. pause() only signals a real play -> pause,
        // so this is the only save for those. callLater coalesces a load + seek into one save at the final spot.
        function onChunkChanged() {
            if (!rsvpEngine.isPlaying) Qt.callLater(root.saveProgress)
        }
    }
    Connections {
        target: articleFetcher
        function onSucceeded(title, text, sourceUrl) { root.acceptArticle(title, text, sourceUrl) }
        function onFailed(errorMessage) { root.showError("Couldn't fetch the article: " + errorMessage) }
    }
    Connections {
        target: documentLoader
        function onSucceeded(title, text, sourceUrl, chapters, startWordIndex) {
            root.acceptArticle(title, text, sourceUrl, chapters, startWordIndex)
        }
        function onFailed(errorMessage) { root.showError(errorMessage) }
    }

    // setQuitOnLastWindowClosed(false) keeps the process alive in the tray, so closing the window is a real exit
    // point for the reading position (and for a delete still waiting on its Undo).
    onClosing: {
        snackbar.dismiss()
        root.saveProgress()
        root._saveWindowState()
        if (root.focusMode) root.setFocusMode(false)
    }

    Dialogs.FileDialog {
        id: fileDialog
        title: "Open a document"
        nameFilters: [
            "Readable documents (*.epub *.docx *.txt *.md *.html *.htm)",
            "EPUB books (*.epub)",
            "Word documents (*.docx)",
            "Text files (*.txt *.md)",
            "Web pages (*.html *.htm)",
            "All files (*)"
        ]
        onAccepted: root.ingestSharedText(selectedFile.toString())
    }

    // ── keyboard ────────────────────────────────────────────────────────────
    Shortcut { sequences: [StandardKey.Open]; onActivated: root.openFile() }
    Shortcut { sequence: "Ctrl+,"; onActivated: root.go("settings") }
    Shortcut { sequence: "Ctrl+1"; onActivated: root.go("library") }
    Shortcut { sequence: "Ctrl+2"; onActivated: root.go("reader") }
    Shortcut { sequence: "Ctrl+3"; onActivated: root.go("settings") }
    Shortcut { sequence: "F11"; enabled: root.hasDocument; onActivated: root.setFocusMode(!root.focusMode) }
    Shortcut { sequence: "Escape"; enabled: root.focusMode; onActivated: root.setFocusMode(false) }

    // ── test driver (RSVP_TEST_STEPS in main.cpp; never called in normal use) ──
    function testStep(cmd, arg) {
        console.warn("[step]", cmd, arg)
        switch (cmd) {
        case "go": root.go(arg); break
        case "focus": root.setFocusMode(arg === "1"); break
        case "view": readerPage.viewMode = arg; break
        case "contents": readerPage.contentsOpen = arg === "1"; break
        case "play": rsvpEngine.play(); break
        case "pause": rsvpEngine.pause(); break
        case "theme": settingsStore.themeName = arg; break
        case "accent": settingsStore.accentColor = arg; break
        case "open": root.ingestSharedText(arg); break
        case "session": root.openSession(parseInt(arg)); break
        case "find": readerPage.viewMode = "page"; readerPage.testFind(arg); break
        case "delete": libraryPage.testDeleteFirst(); break
        case "filter": libraryPage.filter = arg; break
        case "select": libraryPage.testSelect(parseInt(arg)); break
        case "menu": libraryPage.testMenu(); break
        case "chaptertip": readerPage.hoveredChapter = parseInt(arg); break
        case "dialog": settingsPage.testOpen(arg); break
        case "seekword": rsvpEngine.seekToWord(parseInt(arg)); break
        case "est": {
            const s = libraryModel.sessionById(parseInt(arg))
            const e = rsvpEngine.estimateResume(s.text, s.lastChunkIndex, s.lastCharOffset, s.firstChapterStartWord)
            console.warn("[est]", "row", s.lastChunkIndex, s.lastCharOffset, e.remainingMillis, e.wordsRemaining,
                         "reader", rsvpEngine.currentIndex, rsvpEngine.currentCharOffset, rsvpEngine.remainingMillis, rsvpEngine.wordsRemaining)
            break
        }
        case "size": root.visibility = Window.Windowed; root.width = parseInt(arg.split("x")[0]); root.height = parseInt(arg.split("x")[1]); break
        case "scrolly": {
            const f = root.page === "settings" ? settingsPage.scroller : libraryPage.scroller
            console.warn("[scrolly]", root.page, Math.round(f.contentY), "of", Math.round(f.contentHeight - f.height))
            break
        }
        case "dump": console.warn("[dump]", "page=" + root.page, "focus=" + root.focusMode, "chunks=" + rsvpEngine.chunkCount,
                                  "idx=" + rsvpEngine.currentIndex, "wpm=" + rsvpEngine.wordsPerMinute,
                                  "primary=" + Theme.scheme.primary, "surface=" + Theme.scheme.surface,
                                  "rows=" + libraryModel.rowCount(), "motion=" + Theme.motionScale); break
        }
    }

    // ── layout ──────────────────────────────────────────────────────────────
    // A real surface behind everything (grabToImage leaves Window.color out).
    Rectangle { anchors.fill: parent; color: Theme.scheme.surface }
    NavRail {
        id: rail
        anchors.top: parent.top
        anchors.bottom: parent.bottom
        x: root.focusMode ? -width : 0
        Behavior on x { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutCubic } }
        visible: x > -width
        fabIcon: Icons.fileOpen
        fabTip: "Open a file"
        current: root.page
        items: [
            { key: "library", icon: Icons.libraryBooks, label: "Library" },
            { key: "reader", icon: Icons.autoStories, label: "Reading", enabled: root.hasDocument },
            { key: "settings", icon: Icons.settings, label: "Settings" }
        ]
        onActivated: (key) => root.go(key)
        onFabClicked: root.openFile()
    }

    Item {
        id: content
        anchors.left: rail.right
        anchors.right: parent.right
        anchors.top: parent.top
        anchors.bottom: parent.bottom

        // One page shown at a time: the old one fades out fast, then the new one fades in and rises.
        component PageSlot: Item {
            id: slot
            property bool active: false
            anchors.fill: parent
            opacity: active ? 1 : 0
            visible: opacity > 0
            enabled: active
            Behavior on opacity {
                SequentialAnimation {
                    PauseAnimation { duration: slot.active ? Theme.ms(90) : 0 }
                    NumberAnimation {
                        duration: slot.active ? Theme.ms(260) : Theme.ms(90)
                        easing.type: slot.active ? Easing.OutCubic : Easing.InCubic
                    }
                }
            }
            transform: Translate { y: slot.active ? (1 - slot.opacity) * 12 : 0 }
        }

        PageSlot {
            active: root.page === "library"
            LibraryPage { id: libraryPage; anchors.fill: parent }
        }
        PageSlot {
            active: root.page === "reader"
            ReaderPage { id: readerPage; anchors.fill: parent }
        }
        PageSlot {
            active: root.page === "settings"
            SettingsPage { id: settingsPage; anchors.fill: parent }
        }
    }

    Snackbar {
        id: snackbar
        anchors.horizontalCenter: content.horizontalCenter
        anchors.bottom: parent.bottom
        anchors.bottomMargin: root.page === "reader" ? 104 : 24
        z: 10
    }

    // Drag a link, a text selection, or an .epub/.docx/.txt file from Dolphin onto the window to read it.
    DropArea {
        anchors.fill: parent
        keys: ["text/uri-list", "text/plain"]
        onDropped: (drop) => {
            if (drop.hasUrls && drop.urls.length > 0)
                documentLoader.open(drop.urls[0].toString())
            else if (drop.hasText)
                documentLoader.open(drop.text)
        }
    }
}
