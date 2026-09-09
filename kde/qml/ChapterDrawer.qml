import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

// A collapsible table-of-contents panel. Flat rsvpEngine.chapters is grouped
// into two levels: any "Part"/"Book" entry becomes an expandable section whose
// numbered chapters nest under it; everything else (front and back matter)
// stays at the top level. Tapping a leaf jumps the reader there.
Kirigami.OverlayDrawer {
    id: drawer
    edge: Qt.LeftEdge
    modal: true

    width: Math.min(applicationWindow().width * 0.9, Kirigami.Units.gridUnit * 22)
    topPadding: 0
    bottomPadding: 0
    leftPadding: 0
    rightPadding: 0

    // Plain panel: the modal scrim already sets the drawer apart, so drop
    // Kirigami's default edge separator (it doubled up against the scrollbar).
    background: Rectangle {
        color: Kirigami.Theme.backgroundColor
    }

    // Every node: {nodeIndex, title, startWord, chapterIndex, depth, isParent, parentNode}
    property var _all: []
    // Which parent nodeIndexes are expanded (default: all).
    property var _expanded: ({})
    property var _visible: []

    onAboutToShow: drawer._rebuild()

    function _rebuild() {
        const src = rsvpEngine.chapters;
        const partRe = /^(part|book)\b/i;
        const childRe = /^(\d+[.:)]|chapter\b)/i;
        const nodes = [];
        const expanded = {};
        let curParent = -1;
        for (let i = 0; i < src.length; ++i) {
            const title = (src[i].title || "").trim() || ("Chapter " + (i + 1));
            const startWord = src[i].startWord;
            if (partRe.test(title)) {
                curParent = nodes.length;
                expanded[curParent] = true;
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord,
                             chapterIndex: i, depth: 0, isParent: true, parentNode: -1 });
            } else if (curParent >= 0 && childRe.test(title)) {
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord,
                             chapterIndex: i, depth: 1, isParent: false, parentNode: curParent });
            } else {
                curParent = -1; // out of the part -- back matter etc.
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord,
                             chapterIndex: i, depth: 0, isParent: false, parentNode: -1 });
            }
        }
        // A "Part" with nothing under it is just a leaf.
        for (let j = 0; j < nodes.length; ++j)
            if (nodes[j].isParent && !nodes.some(function (n) { return n.parentNode === j; }))
                nodes[j].isParent = false;
        drawer._all = nodes;
        drawer._expanded = expanded;
        drawer._rebuildVisible();
    }

    function _rebuildVisible() {
        const out = [];
        for (let i = 0; i < drawer._all.length; ++i) {
            const n = drawer._all[i];
            if (n.depth === 0 || drawer._expanded[n.parentNode])
                out.push(n);
        }
        drawer._visible = out;
    }

    function _toggle(nodeIndex) {
        const e = drawer._expanded;
        e[nodeIndex] = !e[nodeIndex];
        drawer._expanded = e;
        drawer._rebuildVisible();
    }

    function _jump(startWord) {
        rsvpEngine.seekToWord(startWord);
        applicationWindow().openReader();
        drawer.close();
    }

    contentItem: ColumnLayout {
        spacing: 0

        RowLayout {
            Layout.fillWidth: true
            Layout.margins: Kirigami.Units.largeSpacing
            Kirigami.Heading {
                Layout.fillWidth: true
                text: "Contents"
                level: 2
            }
            Controls.Label {
                visible: rsvpEngine.chapters.length > 0
                opacity: 0.6
                text: rsvpEngine.chapters.length + " entries"
            }
        }
        Kirigami.Separator { Layout.fillWidth: true }

        ListView {
            id: list
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            model: drawer._visible
            boundsBehavior: Flickable.StopAtBounds

            Controls.ScrollBar.vertical: Controls.ScrollBar {
                id: vbar
                policy: list.contentHeight > list.height
                    ? Controls.ScrollBar.AlwaysOn : Controls.ScrollBar.AlwaysOff
            }

            delegate: Controls.ItemDelegate {
                id: row
                required property var modelData
                required property int index
                // Leave room for the scrollbar so no row draws under it.
                width: list.width - (vbar.visible ? vbar.width : 0)
                highlighted: row.modelData.chapterIndex === rsvpEngine.currentChapter

                onClicked: row.modelData.isParent
                    ? drawer._toggle(row.modelData.nodeIndex)
                    : drawer._jump(row.modelData.startWord)

                contentItem: RowLayout {
                    spacing: Kirigami.Units.smallSpacing

                    Item {
                        Layout.preferredWidth: row.modelData.depth * Kirigami.Units.largeSpacing
                    }
                    Kirigami.Icon {
                        Layout.preferredWidth: Kirigami.Units.iconSizes.small
                        Layout.preferredHeight: Kirigami.Units.iconSizes.small
                        visible: row.modelData.isParent
                        source: drawer._expanded[row.modelData.nodeIndex] ? "arrow-down" : "arrow-right"
                    }
                    Item {
                        visible: !row.modelData.isParent
                        Layout.preferredWidth: Kirigami.Units.iconSizes.small
                    }
                    Controls.Label {
                        Layout.fillWidth: true
                        text: row.modelData.title
                        elide: Text.ElideRight
                        font.bold: row.modelData.isParent
                            || row.modelData.chapterIndex === rsvpEngine.currentChapter
                    }
                    Controls.Label {
                        opacity: 0.6
                        text: rsvpEngine.totalWords > 0
                            ? Math.round(100 * row.modelData.startWord / rsvpEngine.totalWords) + "%"
                            : ""
                    }
                }
            }

            Kirigami.PlaceholderMessage {
                anchors.centerIn: parent
                width: parent.width - Kirigami.Units.gridUnit * 4
                visible: list.count === 0
                icon.name: "view-table-of-contents-ltr"
                text: "No chapters"
                explanation: "This document has no table of contents."
            }
        }
    }
}
