pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Layouts
import QtQml.Models
import QtQuick.Controls.Basic
import M3E
import "Format.js" as Fmt

// The library: a paste/link bar, a "Continue reading" hero for the last book, filter chips and a grid of cards.
// Removing hides a row at once and only deletes it from the database when its Undo snackbar runs out. Removing
// never touches a book's file on disk; a saved article or pasted text only ever lived in the library, so it goes.
// Selection mode (the Select button, Ctrl/Shift+click, Ctrl+A) removes several at once.
Item {
    id: page
    readonly property var cs: Theme.scheme
    property alias scroller: scroller // for the off-screen test driver

    // "all" | "book" | "article" | "text"
    property string filter: "all"
    // ids hidden while their Undo snackbar is up
    property var pending: []
    property var counts: ({ all: 0, book: 0, article: 0, text: 0 })
    property int revision: 0   // bumped by refilter(), so the hero re-reads the model

    // ── selection ──
    property bool selecting: false
    property var selected: ({})      // id -> true
    property int selectedCount: 0
    property int selRev: 0           // bumped on every change, for bindings that read `selected`
    property double anchorId: 0      // the last card clicked, for Shift ranges
    function isSelected(id) { return page.selected[id] === true }
    function setSelected(id, on) {
        const next = Object.assign({}, page.selected)
        if (on) next[id] = true; else delete next[id]
        page.selected = next
        page.selectedCount = Object.keys(next).length
        page.selRev++
    }
    function toggle(id) { setSelected(id, !isSelected(id)); page.anchorId = id }
    function shownIds() {
        const out = []
        for (let i = 0; i < shownGroup.count; i++) out.push(shownGroup.get(i).model.id)
        return out
    }
    function selectRange(toId) {
        const ids = shownIds()
        const a = ids.indexOf(page.anchorId), b = ids.indexOf(toId)
        if (a < 0 || b < 0) { toggle(toId); return }
        const next = Object.assign({}, page.selected)
        for (let i = Math.min(a, b); i <= Math.max(a, b); i++) next[ids[i]] = true
        page.selected = next
        page.selectedCount = Object.keys(next).length
        page.selRev++
    }
    function selectAll() {
        const next = {}
        for (const id of shownIds()) next[id] = true
        page.selected = next
        page.selectedCount = Object.keys(next).length
        page.selRev++
        page.selecting = true
    }
    function clearSelection() {
        page.selected = {}
        page.selectedCount = 0
        page.selRev++
    }
    function endSelecting() { page.selecting = false; clearSelection() }
    // A card click: toggles in selection mode, Ctrl/Shift+click starts it, otherwise opens the row.
    function cardClicked(id, modifiers) {
        if (modifiers & Qt.ShiftModifier && (page.selecting || page.anchorId > 0)) {
            page.selecting = true
            selectRange(id)
        } else if (page.selecting || modifiers & Qt.ControlModifier) {
            page.selecting = true
            toggle(id)
        } else {
            page.anchorId = id
            applicationWindow().openSession(id)
        }
    }

    // "h:mm:ss" left and the fraction read, exactly as the reader will show them on reopening the row
    // (RsvpEngine::estimateResume re-tokenizes with the current settings, so punctuation pauses count).
    function estimate(m) {
        rsvpEngine.wordsPerMinute // subscribe: rows refresh when WPM / pauses / chunk size change
        return rsvpEngine.estimateResume(m.text, m.lastChunkIndex, m.lastCharOffset, m.firstChapterStartWord)
    }

    function refilter() {
        const c = { all: 0, book: 0, article: 0, text: 0 }
        for (let i = 0; i < visual.items.count; i++) {
            const it = visual.items.get(i)
            const m = it.model
            const hidden = page.pending.indexOf(m.id) >= 0
            const k = Fmt.kind(m.sourceUrl, m.chaptersJson)
            if (!hidden) { c.all++; c[k]++ }
            it.inShown = !hidden && (page.filter === "all" || page.filter === k)
        }
        page.counts = c
        page.revision++
        // a selection only ever covers cards you can see
        if (page.selectedCount > 0) {
            const shown = shownIds()
            const next = {}
            for (const id of Object.keys(page.selected)) if (shown.indexOf(Number(id)) >= 0) next[id] = true
            if (Object.keys(next).length !== page.selectedCount) {
                page.selected = next
                page.selectedCount = Object.keys(next).length
                page.selRev++
            }
        }
    }
    onFilterChanged: refilter()

    function shortTitle(t) { return t.length > 40 ? t.slice(0, 40) + "…" : t }
    // Remove rows (an array of ids), undoable until the snackbar goes.
    function removeMany(ids) {
        ids = ids.filter(id => page.pending.indexOf(id) < 0)
        if (ids.length === 0) return
        let message
        if (ids.length === 1) {
            const s = libraryModel.sessionById(ids[0])
            message = Fmt.kind(s.sourceUrl, s.chaptersJson) === "book"
                ? "Removed “" + shortTitle(s.title) + "” from the library"
                : "Deleted “" + shortTitle(s.title) + "”"
        } else {
            message = "Removed " + ids.length + " items from the library"
        }
        page.pending = page.pending.concat(ids)
        page.endSelecting()
        page.refilter()
        const forget = () => {
            page.pending = page.pending.filter(x => ids.indexOf(x) < 0)
            page.refilter()
        }
        applicationWindow().notify(message, "Undo", forget, () => {
            for (const id of ids) {
                if (applicationWindow().currentSessionId === id) applicationWindow().currentSessionId = 0
                libraryModel.removeById(id)
            }
            forget()
        })
    }
    function removeSelected() { removeMany(Object.keys(page.selected).map(Number)) }

    function testDeleteFirst() {
        const ids = shownIds()
        if (ids.length > 0) removeMany([ids[0]])
    }
    function testSelect(n) {
        page.selecting = true
        const ids = shownIds()
        for (let i = 0; i < Math.min(n, ids.length); i++) setSelected(ids[i], true)
    }
    function testMenu() { const c = grid.itemAtIndex(0); if (c) c.openMenu(40, 60) }

    Shortcut {
        enabled: page.visible && page.selecting
        sequence: "Escape"
        onActivated: page.endSelecting()
    }
    Shortcut {
        enabled: page.visible && page.selecting && page.selectedCount > 0
        sequences: [StandardKey.Delete]
        onActivated: page.removeSelected()
    }
    Shortcut {
        enabled: page.visible && page.counts.all > 0 && !pasteField.activeFocus
        sequences: [StandardKey.SelectAll]
        onActivated: page.selectAll()
    }

    function applicationWindow() { return page.Window.window }

    // The row the hero offers: the session last read, else the newest one.
    readonly property var hero: {
        page.revision
        const last = settingsStore.lastSessionId
        let s = last > 0 && page.pending.indexOf(last) < 0 ? libraryModel.sessionById(last) : null
        if (!s || !s.id) {
            for (let i = 0; i < visual.items.count; i++) {
                const m = visual.items.get(i).model
                if (page.pending.indexOf(m.id) < 0) { s = libraryModel.sessionById(m.id); break }
            }
        }
        return s && s.id ? s : null
    }

    DelegateModel {
        id: visual
        model: libraryModel
        groups: [DelegateModelGroup { id: shownGroup; name: "shown"; includeByDefault: false }]
        filterOnGroup: "shown"
        delegate: BookCard {}
    }
    Connections {
        target: visual.items
        function onChanged() { Qt.callLater(page.refilter) }
    }
    Component.onCompleted: refilter()
    // the hero reads the model directly; re-read it when coming back from the reader
    onVisibleChanged: if (visible) revision++; else leave()
    // called by Main.go() too: the page fades rather than hiding, so visibility alone can lag
    function leave() { endSelecting(); menu.close() }

    Flickable {
        id: scroller
        anchors.fill: parent
        contentWidth: width
        contentHeight: column.y + column.height + 24
        clip: true
        boundsBehavior: Flickable.StopAtBounds
        ScrollBar.vertical: MScrollBar {}
        WheelScroll { view: scroller; reducedMotion: Theme.motionScale === 0 }

        ColumnLayout {
            id: column
            // centred in the page, at most 1240 wide; at least the page's height so the empty state can centre
            width: Math.min(scroller.width - 64, 1240)
            x: Math.round((scroller.width - width) / 2)
            y: 24
            height: page.counts.all === 0 ? Math.max(implicitHeight, scroller.height - 48) : implicitHeight
            spacing: 20

            // ── title ──
            RowLayout {
                Layout.fillWidth: true
                ColumnLayout {
                    spacing: 2
                    Text {
                        text: "Library"
                        color: page.cs.fgSurface
                        font.pixelSize: Theme.displaySmall
                        font.weight: Font.Bold
                        font.letterSpacing: -0.25
                    }
                    Text {
                        text: page.counts.all === 0 ? "Nothing here yet"
                              : page.counts.all + (page.counts.all === 1 ? " item" : " items")
                        color: page.cs.fgSurfaceVariant
                        font.pixelSize: Theme.body
                    }
                }
                Item { Layout.fillWidth: true }
                PillButton {
                    visible: page.counts.all > 0
                    Layout.alignment: Qt.AlignVCenter
                    kind: page.selecting ? "tonal" : "text"
                    icon: Icons.checklist
                    text: page.selecting ? "Done" : "Select"
                    onClicked: page.selecting ? page.endSelecting() : (page.selecting = true)
                }
            }

            // ── paste a link or text ──
            Rectangle {
                Layout.fillWidth: true
                Layout.preferredHeight: 64
                radius: height / 2
                color: page.cs.surfaceContainerHigh
                border.width: pasteField.activeFocus ? 2 : 0
                border.color: page.cs.primary
                RowLayout {
                    anchors.fill: parent
                    anchors.leftMargin: 24
                    anchors.rightMargin: 8
                    spacing: 12
                    Icon { icon: Icons.link; color: page.cs.fgSurfaceVariant }
                    MTextField {
                        id: pasteField
                        Layout.fillWidth: true
                        placeholderText: "Paste a link or some text to read…"
                        onAccepted: readBtn.clicked()
                        Accessible.name: "Link or text to read"
                    }
                    IconButton {
                        icon: Icons.contentPaste
                        tip: "Paste from the clipboard"
                        onClicked: { pasteField.selectAll(); pasteField.paste(); pasteField.forceActiveFocus() }
                    }
                    PillButton {
                        id: readBtn
                        text: "Read"
                        icon: Icons.autoStories
                        h: 48
                        enabled_: pasteField.text.trim().length > 0
                        onClicked: {
                            if (!enabled_) return
                            page.applicationWindow().ingestSharedText(pasteField.text)
                            pasteField.text = ""
                        }
                    }
                }
            }

            // ── continue reading ──
            Item {
                id: heroBox
                Layout.fillWidth: true
                // grows with a title that wraps to two lines in a narrow window
                Layout.preferredHeight: Math.max(196, heroText.implicitHeight + 56)
                visible: page.hero !== null
                readonly property var s: page.hero
                readonly property var e: s ? page.estimate(s) : null
                readonly property real read: e && e.totalWords > 0 ? 1 - e.wordsRemaining / e.totalWords : 0
                readonly property string chapter: {
                    if (!s || !e) return ""
                    const ch = Fmt.parseChapters(s.chaptersJson)
                    const at = e.totalWords - e.wordsRemaining
                    let t = ""
                    for (let i = 0; i < ch.length; i++) if (ch[i].startWord <= at) t = ch[i].title
                    return t
                }
                readonly property string kind: s ? Fmt.kind(s.sourceUrl, s.chaptersJson) : "text"

                Card {
                    anchors.fill: parent
                    color: page.cs.primaryContainer
                    radius: Theme.xl
                    onClicked: page.applicationWindow().openSession(heroBox.s.id)

                    RowLayout {
                        anchors.fill: parent
                        anchors.margins: 28
                        spacing: 28
                        // the book's shape, large
                        Rectangle {
                            Layout.preferredWidth: 120
                            Layout.preferredHeight: 140
                            Layout.alignment: Qt.AlignVCenter
                            radius: Theme.lg
                            color: page.cs.primary
                            rotation: -4
                            Icon {
                                anchors.centerIn: parent
                                icon: heroBox.kind === "article" ? Icons.article : heroBox.kind === "book" ? Icons.menuBook : Icons.notes
                                size: 56
                                color: page.cs.fgPrimary
                            }
                        }
                        ColumnLayout {
                            id: heroText
                            Layout.fillWidth: true
                            Layout.alignment: Qt.AlignVCenter
                            spacing: 6
                            Text {
                                text: "CONTINUE READING"
                                color: page.cs.fgPrimaryContainer
                                opacity: 0.8
                                font.pixelSize: Theme.labelMedium
                                font.weight: Font.Bold
                                font.letterSpacing: 1
                            }
                            Text {
                                Layout.fillWidth: true
                                text: heroBox.s ? heroBox.s.title : ""
                                color: page.cs.fgPrimaryContainer
                                font.pixelSize: Theme.headlineMedium
                                font.weight: Font.Bold
                                font.letterSpacing: -0.25
                                elide: Text.ElideRight
                                maximumLineCount: 2
                                wrapMode: Text.Wrap
                            }
                            Text {
                                Layout.fillWidth: true
                                text: [heroBox.chapter,
                                       Math.round(heroBox.read * 100) + "% read",
                                       heroBox.e ? Fmt.duration(heroBox.e.remainingMillis / 1000) + " left" : ""]
                                      .filter(x => x.length > 0).join("  ·  ")
                                color: page.cs.fgPrimaryContainer
                                opacity: 0.85
                                font.pixelSize: Theme.body
                                elide: Text.ElideRight
                            }
                            RowLayout {
                                Layout.fillWidth: true
                                Layout.topMargin: 8
                                spacing: 20
                                WavySlider {
                                    Layout.fillWidth: true
                                    max: 1
                                    value: heroBox.read
                                    playing: page.visible && heroBox.visible
                                    interactive: false
                                }
                                PillButton {
                                    text: "Resume"
                                    icon: Icons.playArrow
                                    h: 48
                                    onClicked: page.applicationWindow().openSession(heroBox.s.id)
                                }
                            }
                        }
                    }
                }
            }

            // ── filter chips ──
            Flow {
                Layout.fillWidth: true
                spacing: 8
                visible: page.counts.all > 0
                Repeater {
                    model: [
                        { key: "all", label: "All" },
                        { key: "book", label: "Books" },
                        { key: "article", label: "Articles" },
                        { key: "text", label: "Text" }
                    ]
                    delegate: Chip {
                        required property var modelData
                        text: modelData.label + "  " + page.counts[modelData.key]
                        selected: page.filter === modelData.key
                        visible: modelData.key === "all" || page.counts[modelData.key] > 0
                        onClicked: page.filter = modelData.key
                    }
                }
            }

            // ── the cards ──
            GridView {
                id: grid
                Layout.fillWidth: true
                Layout.preferredHeight: contentHeight
                interactive: false
                model: visual
                readonly property int columns: Math.max(1, Math.floor((width + 16) / 300))
                cellWidth: width / columns
                cellHeight: page.cardHeight + 16
                add: Transition {
                    NumberAnimation { properties: "opacity"; from: 0; to: 1; duration: Theme.effects }
                    NumberAnimation { properties: "scale"; from: 0.9; to: 1; duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot }
                }
                displaced: Transition {
                    NumberAnimation { properties: "x,y"; duration: Theme.spatial; easing.type: Easing.OutBack; easing.overshoot: Theme.overshoot }
                }
                remove: Transition {
                    NumberAnimation { properties: "opacity"; to: 0; duration: Theme.fastEffects }
                    NumberAnimation { properties: "scale"; to: 0.85; duration: Theme.fastEffects }
                }
            }

            // ── empty ──
            // fills what's left of the page, its content centred both ways
            Item {
                Layout.fillWidth: true
                Layout.fillHeight: true
                Layout.minimumHeight: emptyCol.implicitHeight + 48
                visible: page.counts.all === 0
                ColumnLayout {
                    id: emptyCol
                    anchors.centerIn: parent
                    width: Math.min(parent.width, 520)
                    spacing: 12
                    Rectangle {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.preferredWidth: 112; Layout.preferredHeight: 112
                        radius: Theme.xxl
                        color: page.cs.tertiaryContainer
                        rotation: 8
                        Icon { anchors.centerIn: parent; icon: Icons.autoStories; size: 56; color: page.cs.fgTertiaryContainer; rotation: -8 }
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        text: "Nothing to read yet"
                        color: page.cs.fgSurface
                        font.pixelSize: Theme.titleLarge
                        font.weight: Font.Bold
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.maximumWidth: 460
                        horizontalAlignment: Text.AlignHCenter
                        wrapMode: Text.Wrap
                        text: "Paste a link or some text above, open an EPUB, DOCX or text file, or drop one onto this window."
                        color: page.cs.fgSurfaceVariant
                        font.pixelSize: Theme.body
                    }
                    PillButton {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.topMargin: 8
                        kind: "tonal"
                        text: "Open a file"
                        icon: Icons.fileOpen
                        onClicked: page.applicationWindow().openFile()
                    }
                }
            }
        }
    }


    // ── selection toolbar: floats at the bottom while selecting ──
    FloatingToolbar {
        id: selectionBar
        anchors.horizontalCenter: parent.horizontalCenter
        y: page.selecting ? page.height - height - 24 : page.height + 16
        Behavior on y { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutBack; easing.overshoot: Theme.overshoot } }
        visible: y < page.height
        z: 5
        spacing: 8
        IconButton {
            anchors.verticalCenter: parent.verticalCenter
            icon: Icons.close
            tip: "Stop selecting (Esc)"
            onClicked: page.endSelecting()
        }
        Text {
            anchors.verticalCenter: parent.verticalCenter
            width: Math.max(implicitWidth, 96)
            text: page.selectedCount === 0 ? "Select items" : page.selectedCount + " selected"
            color: page.cs.fgSurface
            font.pixelSize: Theme.titleSmall
            font.weight: Font.DemiBold
        }
        PillButton {
            anchors.verticalCenter: parent.verticalCenter
            readonly property bool all: page.selectedCount > 0 && page.selectedCount === shownGroup.count
            kind: "tonal"
            h: 44
            icon: all ? Icons.deselect : Icons.selectAll
            text: all ? "Select none" : "Select all"
            onClicked: all ? page.clearSelection() : page.selectAll()
        }
        PillButton {
            anchors.verticalCenter: parent.verticalCenter
            kind: "error"
            h: 44
            icon: Icons.playlistRemove
            text: "Remove"
            enabled_: page.selectedCount > 0
            onClicked: if (enabled_) page.removeSelected()
        }
    }

    // card geometry: everything in it is a fixed height, so the grid's rows are even and nothing is cut off
    FontMetrics { id: titleFm; font.pixelSize: Theme.titleMedium; font.weight: Font.DemiBold }
    FontMetrics { id: smallFm; font.pixelSize: Theme.bodySmall }
    FontMetrics { id: labelFm; font.pixelSize: Theme.labelMedium; font.weight: Font.DemiBold }
    readonly property real cardPad: 20
    readonly property real titleHeight: Math.ceil(titleFm.lineSpacing * 2)
    readonly property real cardHeight: Math.ceil(cardPad + 44 + 14 + titleHeight + 4 + smallFm.lineSpacing
                                                 + 20 + 6 + 10 + labelFm.lineSpacing + cardPad)

    component BookCard: Item {
        id: cardRoot
        required property var model
        required property int index
        readonly property string kind: Fmt.kind(model.sourceUrl, model.chaptersJson)
        readonly property var e: page.estimate(model)
        readonly property real read: e.totalWords > 0 ? 1 - e.wordsRemaining / e.totalWords : 0
        readonly property int chapterCount: Fmt.parseChapters(model.chaptersJson).length
        readonly property bool selected: page.selRev >= 0 && page.isSelected(model.id)
        width: grid.cellWidth
        height: grid.cellHeight

        function openMenu(x, y) {
            const id = cardRoot.model.id
            const items = page.selecting && cardRoot.selected && page.selectedCount > 1
                ? [
                    { text: "Remove " + page.selectedCount + " selected", icon: Icons.playlistRemove, danger: true,
                      action: () => page.removeSelected() }
                  ]
                : [
                    { text: cardRoot.read > 0 && cardRoot.read < 0.995 ? "Continue reading" : "Read", icon: Icons.autoStories,
                      action: () => page.applicationWindow().openSession(id) },
                    { text: cardRoot.selected ? "Deselect" : "Select", icon: Icons.checklist,
                      action: () => { page.selecting = true; page.toggle(id) } },
                    { text: "-" },
                    cardRoot.kind === "book"
                        ? { text: "Remove from library", icon: Icons.playlistRemove, danger: true,
                            action: () => page.removeMany([id]) }
                        : { text: "Delete", icon: Icons.deleteIcon, danger: true,
                            action: () => page.removeMany([id]) }
                  ]
            menu.items = items
            menu.openAt(card, x, y)
        }

        Card {
            id: card
            anchors.fill: parent
            anchors.margins: 8
            color: cardRoot.selected ? page.cs.secondaryContainer : page.cs.surfaceContainer
            Behavior on color { ColorAnimation { duration: Theme.effects } }
            radius: cardRoot.selected ? Theme.xlPlus + 4 : Theme.xl
            Behavior on radius { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutCubic } }
            onClicked: page.cardClicked(cardRoot.model.id, card.clickModifiers)
            onContextRequested: (x, y) => cardRoot.openMenu(x, y)
            Accessible.role: page.selecting ? Accessible.CheckBox : Accessible.Button
            Accessible.name: cardRoot.model.title
            Accessible.checkable: page.selecting
            Accessible.checked: cardRoot.selected

            Rectangle { // selection outline
                anchors.fill: parent
                radius: card.radius
                color: "transparent"
                border.width: 2
                border.color: page.cs.primary
                opacity: cardRoot.selected ? 1 : 0
                Behavior on opacity { NumberAnimation { duration: Theme.fastEffects } }
            }

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: page.cardPad
                spacing: 0
                RowLayout {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 44
                    spacing: 8
                    // the source's shape: a book is a rounded square, an article a circle, pasted text a soft pill
                    Rectangle {
                        Layout.preferredWidth: 44; Layout.preferredHeight: 44
                        radius: cardRoot.kind === "article" ? 22 : cardRoot.kind === "book" ? Theme.md : Theme.lg
                        // (on a selected card, which is secondaryContainer itself, the article tile steps up a tone)
                        color: cardRoot.kind === "book" ? page.cs.tertiaryContainer
                             : cardRoot.kind === "article" ? (cardRoot.selected ? page.cs.surfaceContainerHighest : page.cs.secondaryContainer)
                             : page.cs.primaryContainer
                        Icon {
                            anchors.centerIn: parent
                            icon: cardRoot.kind === "book" ? Icons.menuBook : cardRoot.kind === "article" ? Icons.article : Icons.notes
                            color: cardRoot.kind === "book" ? page.cs.fgTertiaryContainer
                                 : cardRoot.kind === "article" ? page.cs.fgSecondaryContainer : page.cs.fgPrimaryContainer
                        }
                    }
                    Item { Layout.fillWidth: true }
                    // selecting: a check mark; otherwise the card's menu
                    Item {
                        Layout.preferredWidth: 40
                        Layout.preferredHeight: 40
                        Layout.rightMargin: -8
                        Layout.alignment: Qt.AlignTop
                        Icon {
                            anchors.centerIn: parent
                            visible: page.selecting
                            icon: cardRoot.selected ? Icons.checkCircle : Icons.radioUnchecked
                            color: cardRoot.selected ? page.cs.primary : page.cs.fgSurfaceVariant
                            scale: cardRoot.selected ? 1 : 0.9
                            Behavior on scale { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                        }
                        IconButton {
                            id: moreBtn
                            anchors.fill: parent
                            visible: !page.selecting
                            icon: Icons.moreVert
                            tip: "More"
                            onClicked: cardRoot.openMenu(moreBtn.x + card.width - page.cardPad - 32, page.cardPad + 40)
                        }
                    }
                }
                Item { Layout.preferredHeight: 14 }
                Text {
                    Layout.fillWidth: true
                    Layout.preferredHeight: page.titleHeight
                    verticalAlignment: Text.AlignTop
                    text: cardRoot.model.title
                    color: cardRoot.selected ? page.cs.fgSecondaryContainer : page.cs.fgSurface
                    font.pixelSize: Theme.titleMedium
                    font.weight: Font.DemiBold
                    wrapMode: Text.Wrap
                    maximumLineCount: 2
                    elide: Text.ElideRight
                }
                Text {
                    Layout.fillWidth: true
                    Layout.topMargin: 4
                    text: cardRoot.kind === "article" ? (Fmt.host(cardRoot.model.sourceUrl) || "Web article")
                                                        + " · " + Fmt.count(cardRoot.model.wordCount) + " words"
                        : cardRoot.kind === "book" ? (cardRoot.chapterCount > 0 ? cardRoot.chapterCount + " chapters" : "Document")
                                                     + " · " + Fmt.count(cardRoot.model.wordCount) + " words"
                        : "Pasted text · " + Fmt.count(cardRoot.model.wordCount) + " words"
                    color: page.cs.fgSurfaceVariant
                    font.pixelSize: Theme.bodySmall
                    elide: Text.ElideRight
                }
                Item { Layout.fillHeight: true; Layout.minimumHeight: 20 }
                // progress: the M3 linear indicator -- active part, a gap, then the track
                Item {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 6
                    readonly property real gap: cardRoot.read > 0 && cardRoot.read < 1 ? 4 : 0
                    Rectangle {
                        visible: cardRoot.read > 0
                        width: Math.max(6, parent.width * cardRoot.read - parent.gap / 2)
                        height: parent.height
                        radius: 3
                        color: page.cs.primary
                    }
                    Rectangle {
                        visible: cardRoot.read < 1
                        x: cardRoot.read > 0 ? Math.max(6, parent.width * cardRoot.read - parent.gap / 2) + parent.gap : 0
                        width: Math.max(0, parent.width - x)
                        height: parent.height
                        radius: 3
                        color: cardRoot.selected ? page.cs.surfaceContainerHighest : page.cs.secondaryContainer
                    }
                }
                Item { Layout.preferredHeight: 10 }
                RowLayout {
                    Layout.fillWidth: true
                    Text {
                        text: cardRoot.read >= 0.995 ? "Finished"
                              : cardRoot.read > 0 ? Fmt.duration(cardRoot.e.remainingMillis / 1000) + " left"
                              : Fmt.duration(cardRoot.e.remainingMillis / 1000)
                        color: page.cs.fgSurfaceVariant
                        font.pixelSize: Theme.labelMedium
                        font.weight: Font.DemiBold
                    }
                    Item { Layout.fillWidth: true }
                    Text {
                        text: cardRoot.read > 0 ? Math.round(cardRoot.read * 100) + "%" : "New"
                        color: cardRoot.read > 0 ? page.cs.primary : page.cs.fgSurfaceVariant
                        font.pixelSize: Theme.labelMedium
                        font.weight: Font.Bold
                    }
                }
            }
        }
    }

    MMenu { id: menu; parent: page }
}
