pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Layouts
import M3E
import "Format.js" as Fmt

// The reader. Two views of the same position: Flash (RSVP, one chunk at a time) and Page (the whole text, with
// find). A Contents panel slides in from the left; a floating toolbar holds the transport and the speed; the wavy
// progress bar under the word shows chapter ticks and can be dragged to seek. Focus mode hides everything but the
// word, and brings the controls back while the pointer moves.
Item {
    id: page
    readonly property var cs: Theme.scheme
    readonly property var win: page.Window.window

    // "flash" | "page"
    property string viewMode: "flash"
    property bool contentsOpen: false
    readonly property bool focusMode: win ? win.focusMode : false
    readonly property bool typing: docView.typing

    // In focus mode the controls fade out while playing and come back on pointer movement.
    property bool chromeAwake: true
    readonly property bool showChrome: !focusMode || chromeAwake || !rsvpEngine.isPlaying
    Timer { id: sleepTimer; interval: 2500; onTriggered: page.chromeAwake = false }
    function wake() { page.chromeAwake = true; sleepTimer.restart() }
    onFocusModeChanged: { if (focusMode) wake(); else page.chromeAwake = true }

    // index into rsvpEngine.chapters of the progress-bar mark under the pointer, or -1
    property int hoveredChapter: -1
    readonly property string chapterTitle: {
        const ch = rsvpEngine.chapters
        const ci = rsvpEngine.currentChapter
        return ci >= 0 && ci < ch.length ? ch[ci].title : ""
    }

    function testFind(q) { docView.testFind(q) }
    function setWpm(v) { rsvpEngine.wordsPerMinute = Math.max(60, Math.min(1500, Math.round(v))) }
    function readFrom(charOffset) {
        rsvpEngine.seekToCharOffset(charOffset)
        page.viewMode = "flash"
    }

    // ── keyboard (only while this page is up and no field has the keys) ──
    readonly property bool keysOn: visible && !typing
    Shortcut { enabled: page.keysOn; sequence: "Space"; onActivated: rsvpEngine.togglePlayPause() }
    Shortcut { enabled: page.keysOn; sequence: "Left"; onActivated: rsvpEngine.skipToPreviousSentence() }
    Shortcut { enabled: page.keysOn; sequence: "Right"; onActivated: rsvpEngine.skipToNextSentence() }
    Shortcut { enabled: page.keysOn; sequence: "Shift+Left"; onActivated: rsvpEngine.skipToPreviousParagraph() }
    Shortcut { enabled: page.keysOn; sequence: "Shift+Right"; onActivated: rsvpEngine.skipToNextParagraph() }
    Shortcut { enabled: page.keysOn; sequence: "Up"; onActivated: page.setWpm(rsvpEngine.wordsPerMinute + 25) }
    Shortcut { enabled: page.keysOn; sequence: "Down"; onActivated: page.setWpm(rsvpEngine.wordsPerMinute - 25) }
    Shortcut { enabled: page.keysOn; sequence: "Home"; onActivated: rsvpEngine.restart() }
    Shortcut { enabled: page.visible; sequence: "F"; onActivated: if (!page.typing && page.win) page.win.setFocusMode(!page.focusMode) }
    Shortcut { enabled: page.visible; sequence: "Ctrl+F"; onActivated: { page.viewMode = "page"; docView.focusFind() } }
    Shortcut { enabled: page.visible && rsvpEngine.chapters.length > 0; sequence: "C"; onActivated: if (!page.typing) page.contentsOpen = !page.contentsOpen }

    Rectangle { anchors.fill: parent; color: page.cs.surface }

    HoverHandler {
        enabled: page.focusMode
        onPointChanged: page.wake()
    }

    // ── top bar ──
    Item {
        id: topBar
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.leftMargin: 8
        anchors.rightMargin: 24
        y: page.focusMode ? -height : 12
        height: 64
        opacity: page.focusMode ? 0 : 1
        visible: opacity > 0
        Behavior on y { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutCubic } }
        Behavior on opacity { NumberAnimation { duration: Theme.effects } }

        RowLayout {
            anchors.fill: parent
            spacing: 12
            IconButton {
                icon: Icons.toc
                tip: page.contentsOpen ? "Hide contents (C)" : "Contents (C)"
                toggled: page.contentsOpen
                visible: rsvpEngine.chapters.length > 0
                onClicked: page.contentsOpen = !page.contentsOpen
                w: 48; h: 48
            }
            ColumnLayout {
                Layout.fillWidth: true
                spacing: 0
                Text {
                    Layout.fillWidth: true
                    text: page.win ? page.win.currentTitle : ""
                    color: page.cs.fgSurface
                    font.pixelSize: Theme.titleLarge
                    font.weight: Font.Bold
                    elide: Text.ElideRight
                }
                Text {
                    Layout.fillWidth: true
                    visible: text.length > 0
                    text: page.chapterTitle
                    color: page.cs.fgSurfaceVariant
                    font.pixelSize: Theme.body
                    elide: Text.ElideRight
                }
            }
            ConnectedButtonGroup {
                h: 40
                selected: page.viewMode
                segments: [
                    { value: "flash", label: "Flash", icon: Icons.speed },
                    { value: "page", label: "Page", icon: Icons.subject }
                ]
                onChanged: (v) => page.viewMode = v
            }
            IconButton {
                icon: Icons.fullscreen
                tip: "Focus mode (F)"
                onClicked: page.win.setFocusMode(true)
                w: 48; h: 48
            }
        }
    }

    // ── body: contents panel + the view ──
    Item {
        id: body
        anchors.top: topBar.bottom
        anchors.topMargin: page.focusMode ? -64 : 8
        anchors.bottom: bottomArea.top
        anchors.left: parent.left
        anchors.right: parent.right
        Behavior on anchors.topMargin { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutCubic } }

        ContentsPanel {
            id: contents
            readonly property bool shown: page.contentsOpen && !page.focusMode && rsvpEngine.chapters.length > 0
            anchors.top: parent.top
            anchors.bottom: parent.bottom
            anchors.bottomMargin: 8
            x: shown ? 12 : -width - 12
            width: 340
            opacity: shown ? 1 : 0
            visible: opacity > 0.01
            Behavior on x { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutBack; easing.overshoot: Theme.overshoot } }
            Behavior on opacity { NumberAnimation { duration: Theme.effects } }
            onJumped: (startWord) => { rsvpEngine.seekToWord(startWord); page.viewMode = "flash" }
            onCloseRequested: page.contentsOpen = false
        }

        Item {
            id: viewArea
            anchors.top: parent.top
            anchors.bottom: parent.bottom
            anchors.right: parent.right
            anchors.left: parent.left
            anchors.leftMargin: contents.shown ? contents.width + 24 : 0
            Behavior on anchors.leftMargin { NumberAnimation { duration: Theme.spatial; easing.type: Easing.OutCubic } }

            // ── Flash ──
            Item {
                id: band
                anchors.fill: parent
                opacity: page.viewMode === "flash" ? 1 : 0
                visible: opacity > 0
                Behavior on opacity { NumberAnimation { duration: Theme.effects } }
                clip: true

                readonly property real pivotX: width * settingsStore.pivotFraction
                // 0 = word at the top, 0.5 = centred, 1 = bottom; kept clear of the edges by half the word height
                // plus a margin, so 0 and 1 still show the whole word.
                readonly property real wordCenterY: {
                    const f = Math.max(0, Math.min(1, settingsStore.readerVerticalFraction))
                    const lo = wordDisplay.wordHeight / 2 + 24
                    const hi = height - wordDisplay.wordHeight / 2 - 24
                    return hi > lo ? lo + (hi - lo) * f : height / 2
                }

                MouseArea {
                    anchors.fill: parent
                    onClicked: rsvpEngine.togglePlayPause()
                    onDoubleClicked: if (page.win) page.win.setFocusMode(!page.focusMode)
                    cursorShape: page.focusMode && !page.showChrome ? Qt.BlankCursor : Qt.ArrowCursor
                }
                FocusFrame {
                    anchors.fill: parent
                    visible: !rsvpEngine.isFinished
                    pivotX: band.pivotX
                    wordCenterY: band.wordCenterY
                    wordHeight: wordDisplay.wordHeight
                }
                WordDisplay {
                    id: wordDisplay
                    anchors.fill: parent
                    visible: !rsvpEngine.isFinished
                    text: rsvpEngine.currentText
                    orpIndex: rsvpEngine.orpIndex
                    highlightOrp: settingsStore.highlightOrp
                    anchorFirstLetter: settingsStore.anchorFirstLetter
                    fontFamily: settingsStore.fontFamily
                    readerFontFamily: settingsStore.readerFontFamily
                    fontSizePx: settingsStore.fontSizeSp
                    pivotColumnX: band.pivotX
                    wordCenterY: band.wordCenterY
                    trailingText: rsvpEngine.trailingContext
                }
                ColumnLayout {
                    anchors.centerIn: parent
                    visible: rsvpEngine.isFinished
                    spacing: 16
                    Rectangle {
                        Layout.alignment: Qt.AlignHCenter
                        Layout.preferredWidth: 96; Layout.preferredHeight: 96
                        radius: Theme.xxl
                        color: page.cs.tertiaryContainer
                        Icon { anchors.centerIn: parent; icon: Icons.check; size: 48; color: page.cs.fgTertiaryContainer }
                    }
                    Text {
                        Layout.alignment: Qt.AlignHCenter
                        text: "Finished"
                        color: page.cs.fgSurface
                        font.pixelSize: Theme.headlineMedium
                        font.weight: Font.Bold
                    }
                    PillButton {
                        Layout.alignment: Qt.AlignHCenter
                        kind: "tonal"
                        text: "Read again"
                        icon: Icons.restartAlt
                        onClicked: rsvpEngine.restart()
                    }
                }
            }

            // ── Page ──
            DocumentView {
                id: docView
                anchors.fill: parent
                anchors.rightMargin: 24
                active: page.viewMode === "page" && page.visible
                opacity: page.viewMode === "page" ? 1 : 0
                visible: opacity > 0
                Behavior on opacity { NumberAnimation { duration: Theme.effects } }
                onReadFrom: (offset) => page.readFrom(offset)
            }
        }
    }

    // ── progress + toolbar ──
    Item {
        id: bottomArea
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.bottom: parent.bottom
        height: 148
        opacity: page.showChrome ? 1 : 0
        Behavior on opacity { NumberAnimation { duration: Theme.slowEffects } }

        RowLayout {
            id: progressRow
            anchors.left: parent.left
            anchors.right: parent.right
            anchors.leftMargin: 32
            anchors.rightMargin: 32
            y: 4
            height: 40
            spacing: 20
            Text {
                text: Math.round(rsvpEngine.progress * 100) + "%"
                color: page.cs.fgSurfaceVariant
                font.pixelSize: Theme.labelLarge
                font.weight: Font.DemiBold
                Layout.preferredWidth: 40
            }
            Item {
                Layout.fillWidth: true
                Layout.fillHeight: true
                WavySlider {
                    id: progressBar
                    anchors.left: parent.left
                    anchors.right: parent.right
                    anchors.verticalCenter: parent.verticalCenter
                    max: Math.max(1, rsvpEngine.chunkCount - 1)
                    value: rsvpEngine.currentIndex
                    playing: rsvpEngine.isPlaying && page.visible
                    onReleased: (v) => rsvpEngine.seekTo(Math.round(v))
                }
                // chapter starts, as small marks under the track; hovering one names its chapter
                Repeater {
                    model: rsvpEngine.totalWords > 0 ? rsvpEngine.chapters : []
                    delegate: Item {
                        id: tick
                        required property var modelData
                        required property int index
                        readonly property real cx: progressBar.width * modelData.startWord / rsvpEngine.totalWords
                        visible: modelData.startWord > 0
                        // a hover target a little wider than the mark, reaching up over the track
                        width: 14
                        height: 28
                        x: cx - width / 2
                        y: progressBar.y + progressBar.height / 2 - 10
                        HoverHandler {
                            id: tickHover
                            onHoveredChanged: {
                                if (hovered) page.hoveredChapter = tick.index
                                else if (page.hoveredChapter === tick.index) page.hoveredChapter = -1
                            }
                        }
                        Rectangle {
                            x: (tick.width - width) / 2
                            y: 18
                            width: tickHover.hovered ? 4 : 2
                            height: tickHover.hovered ? 8 : 6
                            radius: width / 2
                            color: tickHover.hovered ? page.cs.primary : page.cs.outline
                            Behavior on width { NumberAnimation { duration: Theme.fastEffects } }
                            Behavior on height { NumberAnimation { duration: Theme.fastEffects } }
                        }
                    }
                }
                // the hovered chapter's title, in a plain tooltip above its mark
                Rectangle {
                    id: chapterTip
                    property int shownIndex: -1
                    readonly property var ch: shownIndex >= 0 && shownIndex < rsvpEngine.chapters.length
                                              ? rsvpEngine.chapters[shownIndex] : null
                    readonly property real cx: ch && rsvpEngine.totalWords > 0
                                               ? progressBar.width * ch.startWord / rsvpEngine.totalWords : 0
                    Connections {
                        target: page
                        function onHoveredChapterChanged() { if (page.hoveredChapter >= 0) chapterTip.shownIndex = page.hoveredChapter }
                    }
                    z: 20
                    width: Math.min(tipText.implicitWidth + 24, Math.max(160, parent.width))
                    height: 32
                    radius: Theme.xs
                    color: page.cs.inverseSurface
                    x: Math.max(0, Math.min(parent.width - width, cx - width / 2))
                    y: progressBar.y + progressBar.height / 2 - 14 - height
                    opacity: page.hoveredChapter >= 0 && !progressBar.dragging ? 1 : 0
                    visible: opacity > 0
                    Behavior on opacity { NumberAnimation { duration: Theme.fastEffects } }
                    Text {
                        id: tipText
                        anchors.fill: parent
                        anchors.leftMargin: 12
                        anchors.rightMargin: 12
                        verticalAlignment: Text.AlignVCenter
                        text: chapterTip.ch ? chapterTip.ch.title : ""
                        color: page.cs.fgInverseSurface
                        font.pixelSize: Theme.bodySmall
                        elide: Text.ElideRight
                    }
                }
            }
            ColumnLayout {
                spacing: 0
                Text {
                    Layout.alignment: Qt.AlignRight
                    text: Fmt.duration(rsvpEngine.remainingMillis / 1000) + " left"
                    color: page.cs.fgSurface
                    font.pixelSize: Theme.labelLarge
                    font.weight: Font.DemiBold
                }
                Text {
                    Layout.alignment: Qt.AlignRight
                    text: Fmt.count(rsvpEngine.wordsRemaining) + " words"
                    color: page.cs.fgSurfaceVariant
                    font.pixelSize: Theme.labelMedium
                }
            }
        }

        FloatingToolbar {
            id: toolbar
            anchors.horizontalCenter: parent.horizontalCenter
            anchors.bottom: parent.bottom
            anchors.bottomMargin: 20
            height: 72
            spacing: 6

            IconButton {
                anchors.verticalCenter: parent.verticalCenter
                icon: Icons.restartAlt
                tip: "Restart (Home)"
                w: 48; h: 48
                onClicked: rsvpEngine.restart()
            }
            IconButton {
                anchors.verticalCenter: parent.verticalCenter
                icon: Icons.skipPrevious
                tip: "Previous sentence (←) · hold: paragraph (Shift+←)"
                w: 48; h: 48
                onClicked: rsvpEngine.skipToPreviousSentence()
                onHeld: rsvpEngine.skipToPreviousParagraph()
            }
            PlayPauseButton {
                anchors.verticalCenter: parent.verticalCenter
                playing: rsvpEngine.isPlaying
                enabled_: rsvpEngine.chunkCount > 0
                size: 56
                onClicked: rsvpEngine.togglePlayPause()
                Accessible.role: Accessible.Button
                Accessible.name: playing ? "Pause" : "Play"
            }
            IconButton {
                anchors.verticalCenter: parent.verticalCenter
                icon: Icons.skipNext
                tip: "Next sentence (→) · hold: paragraph (Shift+→)"
                w: 48; h: 48
                onClicked: rsvpEngine.skipToNextSentence()
                onHeld: rsvpEngine.skipToNextParagraph()
            }
            Rectangle {
                anchors.verticalCenter: parent.verticalCenter
                width: 1; height: 32
                color: page.cs.outlineVariant
            }
            // speed stepper: − 300 wpm +
            Rectangle {
                anchors.verticalCenter: parent.verticalCenter
                width: stepper.implicitWidth + 8
                height: 48
                radius: 24
                color: page.cs.secondaryContainer
                Row {
                    id: stepper
                    anchors.centerIn: parent
                    IconButton {
                        icon: Icons.remove
                        tip: "Slower (↓)"
                        fg: page.cs.fgSecondaryContainer
                        onClicked: page.setWpm(rsvpEngine.wordsPerMinute - 25)
                    }
                    Item {
                        width: 84; height: 40
                        Column {
                            anchors.centerIn: parent
                            Text {
                                anchors.horizontalCenter: parent.horizontalCenter
                                text: rsvpEngine.wordsPerMinute
                                color: page.cs.fgSecondaryContainer
                                font.pixelSize: Theme.titleMedium
                                font.weight: Font.Bold
                                font.features: { "tnum": 1 }
                            }
                            Text {
                                anchors.horizontalCenter: parent.horizontalCenter
                                text: "wpm"
                                color: page.cs.fgSecondaryContainer
                                opacity: 0.8
                                font.pixelSize: Theme.labelSmall
                            }
                        }
                        WheelHandler {
                            onWheel: (e) => page.setWpm(rsvpEngine.wordsPerMinute + (e.angleDelta.y > 0 ? 10 : -10))
                        }
                    }
                    IconButton {
                        icon: Icons.add
                        tip: "Faster (↑)"
                        fg: page.cs.fgSecondaryContainer
                        onClicked: page.setWpm(rsvpEngine.wordsPerMinute + 25)
                    }
                }
            }
            IconButton {
                anchors.verticalCenter: parent.verticalCenter
                visible: page.focusMode
                icon: Icons.fullscreenExit
                tip: "Leave focus mode (Esc)"
                w: 48; h: 48
                onClicked: page.win.setFocusMode(false)
            }
        }
    }
}
