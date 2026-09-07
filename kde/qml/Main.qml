import QtQuick
import org.kde.kirigami as Kirigami

Kirigami.ApplicationWindow {
    id: root

    title: "RSVP Reader"
    width: 480
    height: 720

    pageStack.initialPage: libraryPageComponent

    function openReader() {
        pageStack.push(readerPageComponent)
    }

    function openSettings() {
        pageStack.push(settingsPageComponent)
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
        libraryModel.addSession(shownTitle, text, src)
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
        ReaderPage {}
    }

    Component {
        id: settingsPageComponent
        SettingsPage {}
    }

    Connections {
        target: rsvpEngine
        function onTextLoaded() {
            root.openReader()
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
