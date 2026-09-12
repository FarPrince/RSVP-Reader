import QtQuick
import QtQuick.Window
import org.kde.kirigami as Kirigami

Kirigami.ApplicationWindow {
    id: root

    title: "RSVP Reader"
    width: 1100
    height: 750
    minimumWidth: Kirigami.Units.gridUnit * 20
    minimumHeight: Kirigami.Units.gridUnit * 18

    pageStack.initialPage: libraryPage

    // --- Window geometry: remember size/position, else open maximized ---------
    property bool _restoringGeometry: true
    // Set while focus mode drives the window fullscreen and back, so the
    // transient geometry never overwrites the user's saved state.
    property bool _suppressGeomSave: false

    function _saveWindowState() {
        if (_suppressGeomSave)
            return
        settingsStore.windowMaximized = (root.visibility === Window.Maximized)
        if (root.visibility === Window.Windowed)
            settingsStore.windowGeometry = Qt.rect(root.x, root.y, root.width, root.height)
    }
    Component.onCompleted: {
        const g = settingsStore.windowGeometry
        if (!settingsStore.windowMaximized && g.width > 0 && g.height > 0) {
            root.x = g.x; root.y = g.y; root.width = g.width; root.height = g.height
        } else {
            root.visibility = Window.Maximized
        }
        _restoringGeometry = false
        // Without this, KWin's focus-stealing prevention can leave a freshly
        // launched window visible but unfocused -- it *looks* open and ready,
        // but pointer/keyboard input doesn't reach it (the header actions,
        // reader controls, everything) until something else (alt-tab, a
        // taskbar click) explicitly activates it.
        root.requestActivate()

        if (startupResumeId > 0) {
            const s = libraryModel.sessionById(startupResumeId)
            if (s && s.text && s.text.length > 0) {
                root.setCurrentSession(startupResumeId)
                let ch = []
                try { ch = JSON.parse(s.chaptersJson || "[]") } catch (e) { ch = [] }
                rsvpEngine.loadDocument(s.text, ch, 0)
                root.seekToSavedPosition(s.lastCharOffset, s.lastChunkIndex)
            }
        }
    }
    function _logWin(tag) {
        if (uiTestMode)
            console.warn("[win " + Date.now() % 100000 + "] " + tag
                + " vis=" + visibility + " " + Math.round(width) + "x" + Math.round(height)
                + " @" + Math.round(x) + "," + Math.round(y) + " suppress=" + _suppressGeomSave)
    }
    function debugToggleFocus() {
        for (let i = 0; i < pageStack.depth; ++i) {
            const it = pageStack.get(i)
            if (it && it.objectName === "readerPage") {
                it.focusMode ? it._exitFocusMode() : it._enterFocusMode()
                return
            }
        }
    }

    onVisibilityChanged: {
        _logWin("visibilityChanged")
        if (!_restoringGeometry && !_suppressGeomSave) _saveWindowState()
    }
    onXChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    onYChanged: if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart()
    onWidthChanged: { _logWin("widthChanged"); if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart() }
    onHeightChanged: { _logWin("heightChanged"); if (!_restoringGeometry && !_suppressGeomSave && visibility === Window.Windowed) _geomSaveTimer.restart() }
    Timer {
        id: _geomSaveTimer
        interval: 400
        onTriggered: if (!root._suppressGeomSave) root._saveWindowState()
    }

    // --- Focus mode window handling (called from ReaderPage) -----------------
    // Focus mode goes fullscreen; leaving it always returns to maximized.
    Timer {
        id: _focusSettleTimer
        interval: 700 // ignore the compositor's resize churn, then resume persistence
        onTriggered: root._suppressGeomSave = false
    }
    function enterFocusWindow() {
        _logWin("enterFocusWindow")
        _suppressGeomSave = true
        _focusSettleTimer.stop()
        root.showFullScreen()
    }
    function exitFocusWindow() {
        _logWin("exitFocusWindow")
        // KWin won't take a direct fullscreen -> maximized change; it has to pass
        // through the normal state. If focus was entered from a windowed window,
        // that normal geometry is the small windowed size, and KWin sometimes
        // paints it for a beat before the maximize lands -- the "windowed then
        // maximizes" flash. Assigning a size to a still-fullscreen window sets
        // its *restore* geometry, so point that at the full work area first:
        // showNormal() then paints at maximized size and the intermediate frame
        // is invisible whether or not KWin coalesces the two changes.
        root.x = Screen.virtualX
        root.y = Screen.virtualY
        root.width = Screen.desktopAvailableWidth
        root.height = Screen.desktopAvailableHeight
        root.showNormal()
        root.showMaximized()
        settingsStore.windowMaximized = true
        _focusSettleTimer.restart()
    }

    // Library id of the session currently open in the reader (0 = none). Its
    // progress is written back to the library on pause / finish / close, and it
    // is what a plain relaunch reopens.
    property double currentSessionId: 0

    // The window root carries no Kirigami.Theme override, so these are the true
    // system colours -- the reader reads them for its "system" theme without
    // risking a self-referential binding.
    readonly property color systemBackgroundColor: Kirigami.Theme.backgroundColor
    readonly property color systemTextColor: Kirigami.Theme.textColor
    readonly property color systemHighlightColor: Kirigami.Theme.highlightColor

    // True while a reader page is anywhere on the stack -- lets the library hide
    // its (now redundant) Settings action.
    property bool readerOpen: false
    function _recomputeReaderOpen() {
        let open = false
        for (let i = 0; i < pageStack.depth; ++i) {
            const it = pageStack.get(i)
            if (it && it.objectName === "readerPage") { open = true; break }
        }
        root.readerOpen = open
    }
    Connections {
        target: root.pageStack
        function onDepthChanged() { root._recomputeReaderOpen() }
        function onCurrentIndexChanged() { root._recomputeReaderOpen() }
    }

    function openReader() {
        if (pageStack.currentItem && pageStack.currentItem.objectName === "readerPage")
            return
        while (pageStack.depth > 1)
            pageStack.pop()
        pageStack.push(readerPageComponent)
    }

    // The scrollable full-document view. Pushed on top of the reader; the
    // reader's own "Resume reading" action (or tapping a paragraph) pops back.
    function openDocumentView() {
        if (pageStack.currentItem && pageStack.currentItem.objectName === "documentView")
            return
        pageStack.push(documentViewComponent)
    }

    function openSettings() {
        settingsSheet.open()
    }

    function openChapters() {
        chapterDrawer.open()
    }

    function setCurrentSession(id) {
        root.currentSessionId = id
        settingsStore.lastSessionId = id
    }

    function saveProgress() {
        if (root.currentSessionId > 0)
            libraryModel.updateProgress(root.currentSessionId, rsvpEngine.currentIndex, rsvpEngine.currentCharOffset)
    }

    // charOffset is chunk-size-independent (unlike a raw chunk index), so a
    // resume lands in the right place even if "word(s) per flash" changed
    // since the position was saved. -1 = a row saved before this existed --
    // fall back to the old (chunk-size-dependent) behaviour for it.
    function seekToSavedPosition(charOffset, chunkIndex) {
        if (charOffset >= 0) {
            rsvpEngine.seekToCharOffset(charOffset)
        } else {
            rsvpEngine.seekTo(chunkIndex)
        }
    }

    // Hand any raw input -- a URL, a file path/URL, or a block of text -- to the
    // C++ DocumentLoader, which works out what it is and emits succeeded()/failed().
    function ingestSharedText(rawText) {
        const trimmed = rawText.trim()
        if (trimmed.length === 0) {
            return
        }
        documentLoader.open(trimmed)
    }

    function acceptArticle(title, text, sourceUrl, chapters, startWordIndex) {
        if (!text || text.trim().length === 0) {
            root.showError("Nothing readable in that document.")
            return
        }
        const src = sourceUrl ? sourceUrl.toString() : ""
        const shownTitle = title && title.length > 0
            ? title
            : (src.length > 0 ? src : "Shared text")
        const chapterList = chapters || []
        const startWord = startWordIndex || 0
        root.setCurrentSession(libraryModel.addSession(
            shownTitle, text, src, JSON.stringify(chapterList), startWord))
        rsvpEngine.loadDocument(text, chapterList, startWord)
    }

    function showError(message) {
        console.warn("RSVP Reader:", message)
        root.showPassiveNotification(message)
    }

    LibraryPage {
        id: libraryPage
    }

    Component {
        id: readerPageComponent
        ReaderPage { objectName: "readerPage" }
    }

    Component {
        id: documentViewComponent
        DocumentView { objectName: "documentView" }
    }

    // Settings is a centred modal sheet, not a column-view page.
    SettingsPage {
        id: settingsSheet
    }

    // Shared collapsible table of contents, opened from the reader and the
    // normal view.
    ChapterDrawer {
        id: chapterDrawer
    }

    Connections {
        target: rsvpEngine
        function onTextLoaded() {
            root.openReader()
        }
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
    }

    // setQuitOnLastWindowClosed(false) keeps the process alive in the tray, so
    // closing the window is a real exit point for the reading position.
    onClosing: {
        root.saveProgress()
        root._saveWindowState()
    }

    Connections {
        target: articleFetcher
        function onSucceeded(title, text, sourceUrl) {
            root.acceptArticle(title, text, sourceUrl)
        }
        function onFailed(errorMessage) {
            root.showError("Couldn't fetch article: " + errorMessage)
        }
    }

    Connections {
        target: documentLoader
        function onSucceeded(title, text, sourceUrl, chapters, startWordIndex) {
            root.acceptArticle(title, text, sourceUrl, chapters, startWordIndex)
        }
        function onFailed(errorMessage) {
            root.showError(errorMessage)
        }
    }

    // Drag a link, a text selection, or an .epub/.docx/.txt file from Dolphin
    // onto the window to start reading it.
    DropArea {
        anchors.fill: parent
        keys: ["text/uri-list", "text/plain"]
        onDropped: (drop) => {
            if (drop.hasUrls && drop.urls.length > 0) {
                documentLoader.open(drop.urls[0].toString())
            } else if (drop.hasText) {
                documentLoader.open(drop.text)
            }
        }
    }
}
