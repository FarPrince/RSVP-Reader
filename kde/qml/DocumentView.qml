pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import M3E

// Page view: the whole document as paragraphs, in the reader font. The paragraph being read sits in a tinted block
// with its current word marked; find steps through matching paragraphs. Tapping a paragraph reads from there. All
// position mapping goes through RsvpEngine (seekToCharOffset); this view only works in character offsets.
Item {
    id: view
    readonly property var cs: Theme.scheme
    property bool active: false
    readonly property bool typing: findField.activeFocus
    signal readFrom(int charOffset)

    readonly property string _src: rsvpEngine.sourceText
    // Paragraphs (blank-line separated, the split the tokenizer uses) and each one's offset in _src.
    readonly property var _paragraphs: {
        const parts = view._src.split(/\r?\n\s*\r?\n/)
        const out = []
        for (let i = 0; i < parts.length; ++i) {
            const t = parts[i].trim()
            if (t.length > 0) out.push(t)
        }
        return out
    }
    readonly property var _offsets: {
        const out = []
        let cursor = 0
        for (let i = 0; i < view._paragraphs.length; ++i) {
            const found = view._src.indexOf(view._paragraphs[i], cursor)
            const at = found >= 0 ? found : cursor
            out.push(at)
            cursor = at + view._paragraphs[i].length
        }
        return out
    }
    function paragraphAt(offset) {
        let lo = 0, hi = view._offsets.length - 1, ans = 0
        while (lo <= hi) {
            const mid = (lo + hi) >> 1
            if (view._offsets[mid] <= offset) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
    readonly property int currentParagraph: paragraphAt(rsvpEngine.currentCharOffset)

    // find
    property string query: ""
    readonly property var hits: {
        const q = view.query.trim().toLowerCase()
        if (q.length < 2) return []
        const out = []
        for (let i = 0; i < view._paragraphs.length; ++i)
            if (view._paragraphs[i].toLowerCase().indexOf(q) !== -1) out.push(i)
        return out
    }
    property int hitCursor: -1
    readonly property int hitParagraph: hitCursor >= 0 && hitCursor < hits.length ? hits[hitCursor] : -1
    onHitsChanged: {
        // the first hit at or after the reading position
        let k = hits.findIndex(i => i >= view.currentParagraph)
        hitCursor = hits.length === 0 ? -1 : (k < 0 ? 0 : k)
        if (hitParagraph >= 0) list.positionViewAtIndex(hitParagraph, ListView.Center)
    }
    function step(d) {
        if (hits.length === 0) return
        hitCursor = ((hitCursor + d) % hits.length + hits.length) % hits.length
        list.positionViewAtIndex(hitParagraph, ListView.Center)
    }
    function testFind(q) { findField.text = q }
    function focusFind() { findField.forceActiveFocus(); findField.selectAll() }

    // Built the first time the view comes up (a book is thousands of paragraphs), then kept. Each time it comes up
    // it opens at the reading position.
    property bool loaded: false
    onActiveChanged: if (active) {
        loaded = true
        Qt.callLater(() => list.positionViewAtIndex(view.currentParagraph, ListView.Center))
    }

    function esc(s) { return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;") }
    function mark(text, start, end, bg, fg) {
        return esc(text.slice(0, start)) + "<span style=\"background-color:" + bg + ";color:" + fg + ";\">"
             + esc(text.slice(start, end)) + "</span>" + esc(text.slice(end))
    }

    ColumnLayout {
        anchors.fill: parent
        spacing: 12

        // ── find ──
        Rectangle {
            Layout.fillWidth: true
            Layout.maximumWidth: 760
            Layout.alignment: Qt.AlignHCenter
            Layout.preferredHeight: 52
            radius: height / 2
            color: view.cs.surfaceContainerHigh
            border.width: findField.activeFocus ? 2 : 0
            border.color: view.cs.primary
            RowLayout {
                anchors.fill: parent
                anchors.leftMargin: 20
                anchors.rightMargin: 6
                spacing: 8
                Icon { icon: Icons.search; color: view.cs.fgSurfaceVariant; size: 22 }
                MTextField {
                    id: findField
                    Layout.fillWidth: true
                    placeholderText: "Find in this document"
                    onTextChanged: view.query = text
                    onAccepted: view.step(1)
                    Keys.onEscapePressed: { text = ""; view.forceActiveFocus() }
                    Keys.onUpPressed: view.step(-1)
                    Keys.onDownPressed: view.step(1)
                }
                Text {
                    visible: view.query.trim().length >= 2
                    text: view.hits.length === 0 ? "No matches" : (view.hitCursor + 1) + " of " + view.hits.length
                    color: view.cs.fgSurfaceVariant
                    font.pixelSize: Theme.labelLarge
                }
                IconButton { icon: Icons.expandLess; tip: "Previous match"; enabled_: view.hits.length > 0; onClicked: view.step(-1) }
                IconButton { icon: Icons.expandMore; tip: "Next match"; enabled_: view.hits.length > 0; onClicked: view.step(1) }
            }
        }

        ListView {
            id: list
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            model: view.loaded ? view._paragraphs : []
            spacing: 4
            boundsBehavior: Flickable.StopAtBounds
            cacheBuffer: 2000
            ScrollBar.vertical: MScrollBar {}
            WheelScroll { view: list; reducedMotion: Theme.motionScale === 0 }

            delegate: Item {
                id: para
                required property string modelData
                required property int index
                readonly property bool reading: index === view.currentParagraph
                readonly property bool hit: index === view.hitParagraph
                width: ListView.view.width
                height: label.implicitHeight + 32
                readonly property real column: Math.min(width - 32, 760)

                Rectangle {
                    x: (para.width - para.column) / 2 - 16
                    width: para.column + 32
                    height: parent.height
                    radius: Theme.lgPlus
                    color: para.hit ? view.cs.tertiaryContainer
                         : para.reading ? view.cs.surfaceContainerHigh : "transparent"
                    Behavior on color { ColorAnimation { duration: Theme.effects } }
                    StateLayer { tint: view.cs.fgSurface; hovered: tap.containsMouse; pressed: tap.pressed }
                }
                Text {
                    id: label
                    x: (para.width - para.column) / 2
                    y: 16
                    width: para.column
                    wrapMode: Text.Wrap
                    color: para.hit ? view.cs.fgTertiaryContainer : view.cs.fgSurface
                    font.family: settingsStore.readerFontFamily.length > 0 ? settingsStore.readerFontFamily
                                 : settingsStore.fontFamily === "serif" ? "serif"
                                 : settingsStore.fontFamily === "monospace" ? "monospace" : "sans-serif"
                    font.pixelSize: 18
                    lineHeight: 1.45
                    textFormat: para.reading || para.hit ? Text.RichText : Text.PlainText
                    text: {
                        const t = para.modelData
                        if (para.hit) {
                            const q = view.query.trim().toLowerCase()
                            const at = t.toLowerCase().indexOf(q)
                            if (at >= 0) return view.mark(t, at, at + q.length, view.cs.tertiary, view.cs.fgTertiary)
                        }
                        if (para.reading) {
                            const local = Math.max(0, rsvpEngine.currentCharOffset - view._offsets[para.index])
                            const m = /\S+/.exec(t.slice(local))
                            if (m) {
                                const start = local + m.index
                                return view.mark(t, start, start + m[0].length, view.cs.primaryContainer, view.cs.fgPrimaryContainer)
                            }
                            return view.esc(t)
                        }
                        return t
                    }
                }
                MouseArea {
                    id: tap
                    anchors.fill: parent
                    hoverEnabled: true
                    cursorShape: Qt.PointingHandCursor
                    onClicked: view.readFrom(view._offsets[para.index])
                    ToolTip.visible: containsMouse
                    ToolTip.text: "Read from here"
                    ToolTip.delay: 900
                }
            }

            Text {
                anchors.centerIn: parent
                visible: list.count === 0
                text: "Nothing loaded"
                color: view.cs.fgSurfaceVariant
                font.pixelSize: Theme.titleMedium
            }
        }
    }
}
