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

    function ingestSharedText(rawText) {
        const trimmed = rawText.trim()
        if (trimmed.length === 0) {
            return
        }
        const urlPattern = /^https?:\/\/\S+$/i
        if (urlPattern.test(trimmed)) {
            articleFetcher.fetch(trimmed)
        } else {
            libraryModel.addSession("Shared text", trimmed, "")
            rsvpEngine.loadText(trimmed)
        }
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
            libraryModel.addSession(title.length > 0 ? title : sourceUrl.toString(), text, sourceUrl.toString())
            rsvpEngine.loadText(text)
        }
        function onFailed(errorMessage) {
            console.warn("Failed to fetch article:", errorMessage)
        }
    }

    // Drag a link or a text selection from the browser (or a .txt file from
    // Dolphin) onto the window to start reading it.
    DropArea {
        anchors.fill: parent
        keys: ["text/uri-list", "text/plain"]
        onDropped: (drop) => {
            if (drop.hasUrls && drop.urls.length > 0) {
                root.ingestSharedText(drop.urls[0].toString())
            } else if (drop.hasText) {
                root.ingestSharedText(drop.text)
            }
        }
    }
}
