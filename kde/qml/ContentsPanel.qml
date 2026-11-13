pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import M3E

// The table of contents as a side panel. Flat rsvpEngine.chapters is grouped into two levels: a "Part"/"Book" entry
// becomes a section that folds open, with the numbered chapters under it; everything else (front and back matter)
// stays at the top level. The current chapter is a filled pill; chapters already passed read "Read".
Rectangle {
    id: panel
    readonly property var cs: Theme.scheme
    signal jumped(int startWord)
    signal closeRequested()
    radius: Theme.xl
    color: cs.surfaceContainerLow

    // Every node: {nodeIndex, title, startWord, chapterIndex, depth, isParent, parentNode}
    property var _all: []
    property var _expanded: ({})
    property string query: ""
    readonly property var rows: {
        const q = panel.query.trim().toLowerCase()
        const out = []
        for (let i = 0; i < panel._all.length; ++i) {
            const n = panel._all[i]
            if (q.length > 0) {
                if (!n.isParent && n.title.toLowerCase().indexOf(q) >= 0) out.push(n)
            } else if (n.depth === 0 || panel._expanded[n.parentNode]) {
                out.push(n)
            }
        }
        return out
    }

    function rebuild() {
        const src = rsvpEngine.chapters
        const partRe = /^(part|book)\b/i
        const childRe = /^(\d+[.:)]|chapter\b)/i
        const nodes = []
        let curParent = -1
        for (let i = 0; i < src.length; ++i) {
            const title = (src[i].title || "").trim() || ("Chapter " + (i + 1))
            const startWord = src[i].startWord
            if (partRe.test(title)) {
                curParent = nodes.length
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord, chapterIndex: i,
                             depth: 0, isParent: true, parentNode: -1 })
            } else if (curParent >= 0 && childRe.test(title)) {
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord, chapterIndex: i,
                             depth: 1, isParent: false, parentNode: curParent })
            } else {
                curParent = -1 // out of the part: back matter etc.
                nodes.push({ nodeIndex: nodes.length, title: title, startWord: startWord, chapterIndex: i,
                             depth: 0, isParent: false, parentNode: -1 })
            }
        }
        // A "Part" with nothing under it is just a leaf.
        for (let j = 0; j < nodes.length; ++j)
            if (nodes[j].isParent && !nodes.some(n => n.parentNode === j))
                nodes[j].isParent = false
        panel._all = nodes
        panel.openCurrent()
    }
    // Fold everything but the part holding the current chapter.
    function openCurrent() {
        const e = {}
        for (let i = 0; i < panel._all.length; ++i) {
            const n = panel._all[i]
            if (n.chapterIndex !== rsvpEngine.currentChapter) continue
            if (n.parentNode >= 0) e[n.parentNode] = true
            if (n.isParent) e[n.nodeIndex] = true
        }
        panel._expanded = e
    }
    function toggle(nodeIndex) {
        const e = Object.assign({}, panel._expanded)
        e[nodeIndex] = !e[nodeIndex]
        panel._expanded = e
    }
    Connections {
        target: rsvpEngine
        function onChaptersChanged() { panel.rebuild() }
    }
    Component.onCompleted: rebuild()
    onVisibleChanged: if (visible) { panel.openCurrent(); Qt.callLater(() => list.positionViewAtIndex(Math.max(0, panel.rows.findIndex(r => r.chapterIndex === rsvpEngine.currentChapter)), ListView.Center)) }

    ColumnLayout {
        anchors.fill: parent
        anchors.topMargin: 20
        anchors.bottomMargin: 12
        spacing: 8

        RowLayout {
            Layout.fillWidth: true
            Layout.leftMargin: 24
            Layout.rightMargin: 12
            ColumnLayout {
                Layout.fillWidth: true
                spacing: 2
                Text {
                    text: "Contents"
                    color: panel.cs.fgSurface
                    font.pixelSize: Theme.headlineSmall
                    font.weight: Font.Bold
                }
                Text {
                    text: rsvpEngine.chapters.length + " chapters · " + Math.round(rsvpEngine.progress * 100) + "% read"
                    color: panel.cs.fgSurfaceVariant
                    font.pixelSize: Theme.bodySmall
                }
            }
            IconButton { icon: Icons.close; tip: "Close contents"; onClicked: panel.closeRequested() }
        }

        Rectangle {
            Layout.fillWidth: true
            Layout.leftMargin: 12
            Layout.rightMargin: 12
            Layout.preferredHeight: 48
            radius: 24
            color: panel.cs.surfaceContainerHighest
            border.width: jump.activeFocus ? 2 : 0
            border.color: panel.cs.primary
            RowLayout {
                anchors.fill: parent
                anchors.leftMargin: 16
                anchors.rightMargin: 8
                spacing: 10
                Icon { icon: Icons.search; color: panel.cs.fgSurfaceVariant; size: 20 }
                MTextField {
                    id: jump
                    Layout.fillWidth: true
                    placeholderText: "Jump to a chapter"
                    font.pixelSize: Theme.body
                    onTextChanged: panel.query = text
                    onAccepted: if (panel.rows.length > 0 && !panel.rows[0].isParent) panel.jumped(panel.rows[0].startWord)
                    Keys.onEscapePressed: text = ""
                }
            }
        }

        ListView {
            id: list
            Layout.fillWidth: true
            Layout.fillHeight: true
            Layout.leftMargin: 8
            Layout.rightMargin: 8
            clip: true
            spacing: 2
            model: panel.rows
            boundsBehavior: Flickable.StopAtBounds
            ScrollBar.vertical: MScrollBar {}
            WheelScroll { view: list; reducedMotion: Theme.motionScale === 0 }

            delegate: Item {
                id: row
                required property var modelData
                readonly property bool current: modelData.chapterIndex === rsvpEngine.currentChapter && !modelData.isParent
                readonly property bool passed: !modelData.isParent && modelData.chapterIndex < rsvpEngine.currentChapter
                readonly property bool open: !!panel._expanded[modelData.nodeIndex]
                width: ListView.view.width
                height: 52

                Rectangle {
                    anchors.fill: parent
                    anchors.leftMargin: row.modelData.depth > 0 && !row.current ? 20 : 0
                    radius: row.current ? height / 2 : Theme.md
                    color: row.current ? panel.cs.secondaryContainer : "transparent"
                    Behavior on radius { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                    StateLayer { tint: panel.cs.fgSurface; hovered: area.containsMouse; pressed: area.pressed }
                }
                RowLayout {
                    anchors.fill: parent
                    anchors.leftMargin: row.modelData.depth > 0 ? 36 : 12
                    anchors.rightMargin: 16
                    spacing: 10
                    Icon {
                        visible: row.modelData.isParent
                        icon: Icons.chevronRight
                        size: 22
                        color: panel.cs.fgSurfaceVariant
                        rotation: row.open ? 90 : 0
                        Behavior on rotation { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                    }
                    Icon {
                        visible: row.current
                        icon: Icons.autoStories
                        size: 20
                        color: panel.cs.fgSecondaryContainer
                    }
                    Text {
                        Layout.fillWidth: true
                        text: row.modelData.title
                        elide: Text.ElideRight
                        color: row.current ? panel.cs.fgSecondaryContainer : row.passed ? panel.cs.fgSurfaceVariant : panel.cs.fgSurface
                        font.pixelSize: Theme.body
                        font.weight: row.modelData.isParent || row.current ? Font.Bold : Font.Medium
                    }
                    Text {
                        text: row.passed ? "Read"
                              : rsvpEngine.totalWords > 0 ? Math.round(100 * row.modelData.startWord / rsvpEngine.totalWords) + "%" : ""
                        color: row.current ? panel.cs.fgSecondaryContainer : panel.cs.fgSurfaceVariant
                        font.pixelSize: Theme.labelMedium
                        font.weight: Font.DemiBold
                    }
                }
                MouseArea {
                    id: area
                    anchors.fill: parent
                    hoverEnabled: true
                    cursorShape: Qt.PointingHandCursor
                    onClicked: row.modelData.isParent ? panel.toggle(row.modelData.nodeIndex) : panel.jumped(row.modelData.startWord)
                }
            }
        }
    }
}
