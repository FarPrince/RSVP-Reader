import QtQuick
import org.kde.kirigami as Kirigami

Kirigami.ApplicationWindow {
    id: root

    title: "RSVP Reader"
    width: 480
    height: 720

    pageStack.initialPage: libraryPageComponent

    // Library id of the session currently open in the reader (0 = none). Its
    // progress is written back to the library on pause / finish / close, and it
    // is what a plain relaunch reopens.
    property double currentSessionId: 0

    function openReader() {
        if (pageStack.currentItem && pageStack.currentItem.objectName === "readerPage")
            return
        while (pageStack.depth > 1)
            pageStack.pop()
        pageStack.push(readerPageComponent)
    }

    function openSettings() {
        if (pageStack.currentItem && pageStack.currentItem.objectName === "settingsPage")
            return
        pageStack.push(settingsPageComponent)
    }

    function setCurrentSession(id) {
        root.currentSessionId = id
        settingsStore.lastSessionId = id
    }

    function saveProgress() {
        if (root.currentSessionId > 0)
            libraryModel.updateProgress(root.currentSessionId, rsvpEngine.currentIndex)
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

    function acceptArticle(title, text, sourceUrl) {
        if (!text || text.trim().length === 0) {
            root.showError("Nothing readable in that document.")
            return
        }
        const src = sourceUrl ? sourceUrl.toString() : ""
        const shownTitle = title && title.length > 0
            ? title
            : (src.length > 0 ? src : "Shared text")
        root.setCurrentSession(libraryModel.addSession(shownTitle, text, src))
        rsvpEngine.loadText(text)
    }

    function showError(message) {
        console.warn("RSVP Reader:", message)
        root.showPassiveNotification(message)
    }

    Component {
        id: libraryPageComponent
        LibraryPage {}
    }

    Component {
        id: readerPageComponent
        ReaderPage { objectName: "readerPage" }
    }

    Component {
        id: settingsPageComponent
        SettingsPage { objectName: "settingsPage" }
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
    onClosing: root.saveProgress()

    Component.onCompleted: {
        if (startupResumeId > 0) {
            const s = libraryModel.sessionById(startupResumeId)
            if (s && s.text && s.text.length > 0) {
                root.setCurrentSession(startupResumeId)
                rsvpEngine.loadText(s.text)
                rsvpEngine.seekTo(s.lastChunkIndex)
            }
        }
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
        function onSucceeded(title, text, sourceUrl) {
            root.acceptArticle(title, text, sourceUrl)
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
