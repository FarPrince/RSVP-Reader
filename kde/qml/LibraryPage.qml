import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Dialogs as Dialogs
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

Kirigami.ScrollablePage {
    id: page
    title: "RSVP Reader"

    actions: [
        Kirigami.Action {
            icon.name: "document-open"
            text: "Open file…"
            onTriggered: fileDialog.open()
        },
        Kirigami.Action {
            icon.name: "settings-configure"
            text: "Settings"
            // Redundant once the reader is open -- it has its own Settings action.
            visible: !applicationWindow().readerOpen
            onTriggered: applicationWindow().openSettings()
        }
    ]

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
        onAccepted: applicationWindow().ingestSharedText(selectedFile.toString())
    }

    Kirigami.PlaceholderMessage {
        anchors.centerIn: parent
        width: parent.width - Kirigami.Units.gridUnit * 4
        visible: listView.count === 0
        icon.name: "text-x-generic"
        text: "Nothing yet"
        explanation: "Drop a link or some text onto this window, use “Open With” from your file manager, or paste text below to start reading."
    }

    /**
     * "h:mm:ss (P%)" -- time left to finish the book and the percentage still
     * unread, exactly as the reader's footer will show it on reopening the row
     * (RsvpEngine::estimateResume re-tokenizes with the current settings, so
     * punctuation/paragraph pauses count). Formatted like ReaderPage's
     * _formatDuration (floored seconds) so the two read identically.
     */
    function _progressLabel(m) {
        // Referencing a settings property subscribes this binding to
        // settingsChanged, so rows refresh when WPM/pauses/chunk size change.
        rsvpEngine.wordsPerMinute;
        const e = rsvpEngine.estimateResume(m.text, m.lastChunkIndex, m.lastCharOffset,
                                            m.firstChapterStartWord);
        const s = Math.max(0, Math.floor(e.remainingMillis / 1000));
        const hours = Math.floor(s / 3600);
        const minutes = Math.floor((s % 3600) / 60);
        const seconds = s % 60;
        const duration = hours + ":" + String(minutes).padStart(2, "0") + ":" + String(seconds).padStart(2, "0");
        return duration + " (" + e.percentLeft + "%)";
    }

    ListView {
        id: listView
        model: libraryModel
        visible: count > 0
        spacing: Kirigami.Units.smallSpacing

        delegate: Controls.ItemDelegate {
            id: libraryRow
            width: listView.width
            padding: Kirigami.Units.largeSpacing
            hoverEnabled: true

            required property int index
            required property var model

            onClicked: {
                applicationWindow().setCurrentSession(libraryRow.model.id);
                let chapters = [];
                try {
                    chapters = JSON.parse(libraryRow.model.chaptersJson || "[]");
                } catch (e) {
                    chapters = [];
                }
                if (libraryRow.model.lastChunkIndex > 0) {
                    // Resume where we left off -- ignore the front-matter skip.
                    rsvpEngine.loadDocument(libraryRow.model.text, chapters, 0);
                    applicationWindow().seekToSavedPosition(libraryRow.model.lastCharOffset, libraryRow.model.lastChunkIndex);
                } else {
                    rsvpEngine.loadDocument(libraryRow.model.text, chapters,
                                            libraryRow.model.firstChapterStartWord);
                }
            }

            contentItem: RowLayout {
                spacing: Kirigami.Units.smallSpacing

                Controls.Label {
                    Layout.fillWidth: true
                    text: libraryRow.model.title
                    elide: Text.ElideRight
                }
                Controls.Label {
                    text: page._progressLabel(libraryRow.model)
                    opacity: 0.6
                }
                // Its own fixed-size column, so it never overlaps the word
                // count. Dimmed at rest, full strength when pointed at.
                Controls.ToolButton {
                    id: deleteButton
                    Layout.preferredWidth: Kirigami.Units.iconSizes.smallMedium + Kirigami.Units.smallSpacing * 3
                    Layout.preferredHeight: Kirigami.Units.iconSizes.smallMedium + Kirigami.Units.smallSpacing * 3
                    Layout.rightMargin: Kirigami.Units.smallSpacing
                    padding: Kirigami.Units.smallSpacing
                    opacity: hovered ? 1.0 : 0.65
                    Controls.ToolTip.text: "Delete"
                    Controls.ToolTip.visible: hovered
                    onClicked: libraryModel.removeAt(libraryRow.index)

                    // Kirigami.Icon resolves theme icons more reliably than the
                    // button's icon.name and lets us tint it. Sized to match a
                    // standard list-item action icon.
                    contentItem: Kirigami.Icon {
                        source: "edit-delete"
                        implicitWidth: Kirigami.Units.iconSizes.smallMedium
                        implicitHeight: Kirigami.Units.iconSizes.smallMedium
                        color: deleteButton.hovered || deleteButton.down
                            ? Kirigami.Theme.negativeTextColor
                            : Kirigami.Theme.textColor
                    }

                    background: Rectangle {
                        radius: height / 4
                        border.width: 1
                        border.color: Qt.rgba(Kirigami.Theme.textColor.r, Kirigami.Theme.textColor.g,
                                              Kirigami.Theme.textColor.b, 0.20)
                        color: deleteButton.down
                            ? Qt.rgba(Kirigami.Theme.negativeTextColor.r, Kirigami.Theme.negativeTextColor.g,
                                      Kirigami.Theme.negativeTextColor.b, 0.32)
                            : deleteButton.hovered
                                ? Qt.rgba(Kirigami.Theme.negativeTextColor.r, Kirigami.Theme.negativeTextColor.g,
                                          Kirigami.Theme.negativeTextColor.b, 0.18)
                                : Qt.rgba(Kirigami.Theme.textColor.r, Kirigami.Theme.textColor.g,
                                          Kirigami.Theme.textColor.b, 0.09)
                    }
                }
            }
        }
    }

    footer: RowLayout {
        width: page.width
        Controls.TextField {
            id: pasteField
            Layout.fillWidth: true
            Layout.margins: Kirigami.Units.smallSpacing
            placeholderText: "Paste a link or some text…"
            onAccepted: readButton.clicked()
        }
        Controls.Button {
            id: readButton
            text: "Read"
            enabled: pasteField.text.length > 0
            onClicked: {
                applicationWindow().ingestSharedText(pasteField.text);
                pasteField.text = "";
            }
        }
    }
}
