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

    ListView {
        id: listView
        model: libraryModel
        visible: count > 0
        spacing: Kirigami.Units.smallSpacing

        delegate: Kirigami.SwipeListItem {
            width: listView.width

            contentItem: RowLayout {
                Controls.Label {
                    Layout.fillWidth: true
                    text: model.title
                    elide: Text.ElideRight
                }
                Controls.Label {
                    text: model.wordCount + " words"
                    opacity: 0.6
                }
            }

            actions: [
                Kirigami.Action {
                    icon.name: "edit-delete"
                    text: "Delete"
                    onTriggered: libraryModel.removeAt(index)
                }
            ]

            onClicked: {
                applicationWindow().setCurrentSession(model.id);
                rsvpEngine.loadText(model.text);
                if (model.lastChunkIndex > 0) {
                    rsvpEngine.seekTo(model.lastChunkIndex);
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
