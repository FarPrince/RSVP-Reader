import QtQuick
import QtQuick.Controls as Controls
import org.kde.kirigami as Kirigami

// The full document as scrollable paragraphs. Tap a paragraph to jump the
// reader there; search jumps to the next matching paragraph. All position
// mapping goes through RsvpEngine.seekToCharOffset / seekToChapter -- this
// page only ever works in character offsets against sourceText.
Kirigami.ScrollablePage {
    id: page
    title: "Normal view"

    readonly property string _src: rsvpEngine.sourceText

    // Paragraphs (blank-line separated, same split the tokenizer uses) plus the
    // character offset of each within _src, found by a forward-only scan.
    readonly property var _paragraphs: {
        const parts = page._src.split(/\r?\n\s*\r?\n/);
        const out = [];
        for (let i = 0; i < parts.length; ++i) {
            const t = parts[i].trim();
            if (t.length > 0)
                out.push(t);
        }
        return out;
    }
    readonly property var _offsets: {
        const out = [];
        let cursor = 0;
        for (let i = 0; i < page._paragraphs.length; ++i) {
            const found = page._src.indexOf(page._paragraphs[i], cursor);
            const at = found >= 0 ? found : cursor;
            out.push(at);
            cursor = at + page._paragraphs[i].length;
        }
        return out;
    }

    property string _query: ""
    property int _hitIndex: -1

    // Paragraph index whose char range contains `offset`.
    function _paragraphAt(offset) {
        let target = 0;
        for (let i = 0; i < page._offsets.length; ++i) {
            if (page._offsets[i] <= offset)
                target = i;
            else
                break;
        }
        return target;
    }

    // On open, jump to and highlight wherever the RSVP reader currently is.
    function _syncToReader() {
        const i = page._paragraphAt(rsvpEngine.currentCharOffset);
        page._hitIndex = i;
        paragraphList.positionViewAtIndex(i, ListView.Center);
    }
    Component.onCompleted: Qt.callLater(page._syncToReader)

    function _findNext(fromIndex) {
        const q = page._query.trim().toLowerCase();
        if (q.length === 0)
            return;
        const n = page._paragraphs.length;
        for (let k = 1; k <= n; ++k) {
            const i = ((fromIndex + k) % n + n) % n;
            if (page._paragraphs[i].toLowerCase().indexOf(q) !== -1) {
                page._hitIndex = i;
                paragraphList.positionViewAtIndex(i, ListView.Center);
                return;
            }
        }
        applicationWindow().showPassiveNotification("No match for “" + page._query.trim() + "”");
    }

    actions: [
        Kirigami.Action {
            icon.name: "media-playback-start"
            text: "Resume reading"
            onTriggered: applicationWindow().openReader()
        },
        Kirigami.Action {
            icon.name: "view-table-of-contents-ltr"
            text: "Chapters"
            visible: rsvpEngine.chapters.length > 0
            onTriggered: applicationWindow().openChapters()
        }
    ]

    header: Kirigami.SearchField {
        id: searchField
        placeholderText: "Find in document…"
        onTextChanged: page._query = text
        onAccepted: page._findNext(page._hitIndex >= 0 ? page._hitIndex : -1)
    }

    ListView {
        id: paragraphList
        model: page._paragraphs
        spacing: Kirigami.Units.largeSpacing
        currentIndex: -1

        delegate: Controls.Control {
            id: paragraphDelegate
            required property string modelData
            required property int index
            width: ListView.view.width
            padding: Kirigami.Units.largeSpacing
            hoverEnabled: true

            background: Rectangle {
                radius: Kirigami.Units.smallSpacing
                color: paragraphDelegate.index === page._hitIndex
                    ? Qt.rgba(Kirigami.Theme.highlightColor.r, Kirigami.Theme.highlightColor.g,
                              Kirigami.Theme.highlightColor.b, 0.25)
                    : (paragraphDelegate.hovered
                        ? Qt.rgba(Kirigami.Theme.textColor.r, Kirigami.Theme.textColor.g,
                                  Kirigami.Theme.textColor.b, 0.06)
                        : "transparent")
            }

            contentItem: Controls.Label {
                text: paragraphDelegate.modelData
                wrapMode: Text.Wrap
                textFormat: Text.PlainText
            }

            TapHandler {
                onTapped: {
                    rsvpEngine.seekToCharOffset(page._offsets[paragraphDelegate.index]);
                    applicationWindow().openReader();
                }
            }
        }

        Kirigami.PlaceholderMessage {
            anchors.centerIn: parent
            width: parent.width - Kirigami.Units.gridUnit * 4
            visible: paragraphList.count === 0
            icon.name: "text-x-generic"
            text: "Nothing loaded"
        }
    }
}
