pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import M3E
import "Format.js" as Fmt

// Settings: connected list sections on the left (Speed, Appearance, Position and pauses, Web articles) and a live
// preview on the right. While a position slider is dragged the whole page becomes the reading band at its real size,
// so the word lands exactly where it will in the reader (the reader page fills the same area as this one).
Item {
    id: page
    readonly property var cs: Theme.scheme
    property alias scroller: scroller // for the off-screen test driver

    readonly property var accentPresets: [
        { label: "Sky blue", value: "#3DAEE9" },
        { label: "Cyan", value: "#1ABC9C" },
        { label: "Green", value: "#27AE60" },
        { label: "Amber", value: "#F5C211" },
        { label: "Orange", value: "#E67E22" },
        { label: "Red", value: "#DA4453" },
        { label: "Pink", value: "#E64980" },
        { label: "Violet", value: "#9B59B6" },
        { label: "White", value: "#FFFFFF" }
    ]
    readonly property bool positioning: hSlider.pressed || vSlider.pressed

    function testOpen(which) { if (which === "reset") resetDialog.open(); else fontPicker.open() }
    function resetAll() {
        rsvpEngine.wordsPerMinute = 300
        rsvpEngine.chunkSize = 1
        rsvpEngine.sentenceEndPauseMultiplier = 2.5
        rsvpEngine.commaPauseMultiplier = 1.5
        rsvpEngine.paragraphPauseMultiplier = 3.0
        rsvpEngine.longWordThreshold = 7
        settingsStore.themeName = "system"
        settingsStore.accentColor = ""
        settingsStore.fontFamily = "sans"
        settingsStore.readerFontFamily = ""
        settingsStore.fontSizeSp = 42
        settingsStore.highlightOrp = true
        settingsStore.anchorFirstLetter = false
        settingsStore.pivotFraction = 0.35
        settingsStore.readerVerticalFraction = 0.5
        settingsStore.useExternalReadability = true
    }

    Rectangle { anchors.fill: parent; color: page.cs.surface }

    RowLayout {
        anchors.fill: parent
        anchors.margins: 24
        anchors.leftMargin: 8
        spacing: 24
        opacity: page.positioning ? 0 : 1
        Behavior on opacity { NumberAnimation { duration: Theme.effects } }

        // ── the list ──
        Flickable {
            id: scroller
            Layout.fillWidth: true
            Layout.fillHeight: true
            contentWidth: width
            contentHeight: sections.height + 32
            clip: true
            boundsBehavior: Flickable.StopAtBounds
            ScrollBar.vertical: MScrollBar {}
            WheelScroll { view: scroller; reducedMotion: Theme.motionScale === 0 }

            ColumnLayout {
                id: sections
                // centred between the nav rail and the preview panel
                width: Math.min(scroller.width - 16, 760)
                x: Math.round((scroller.width - width) / 2)
                spacing: 28

                Text {
                    text: "Settings"
                    color: page.cs.fgSurface
                    font.pixelSize: Theme.displaySmall
                    font.weight: Font.Bold
                    font.letterSpacing: -0.25
                }

                // ── Speed ──
                ListGroup {
                    Layout.fillWidth: true
                    title: "Speed"
                    ListRow {
                        icon: Icons.speed
                        title: "Words per minute"
                        subtitle: "↑ and ↓ change it while reading"
                        ValueText { text: rsvpEngine.wordsPerMinute }
                        below: ColumnLayout {
                            width: parent.width
                            spacing: 10
                            MSlider {
                                Layout.fillWidth: true
                                from: 100; to: 1000; stepSize: 10
                                value: rsvpEngine.wordsPerMinute
                                onMoved: (v) => rsvpEngine.wordsPerMinute = v
                            }
                            ConnectedButtonGroup {
                                h: 36
                                selected: String(rsvpEngine.wordsPerMinute)
                                segments: [250, 300, 400, 500, 600].map(v => ({ value: String(v), label: String(v) }))
                                onChanged: (v) => rsvpEngine.wordsPerMinute = parseInt(v)
                            }
                        }
                    }
                    ListRow {
                        icon: Icons.textFields
                        title: "Words per flash"
                        subtitle: "More than one word per flash reads in phrases"
                        below: ConnectedButtonGroup {
                            h: 36
                            selected: String(rsvpEngine.chunkSize)
                            segments: [1, 2, 3, 4, 5, 6].map(v => ({ value: String(v), label: String(v) }))
                            onChanged: (v) => rsvpEngine.chunkSize = parseInt(v)
                        }
                    }
                }

                // ── Appearance ──
                ListGroup {
                    Layout.fillWidth: true
                    title: "Appearance"
                    ListRow {
                        icon: Icons.contrast
                        title: "Theme"
                        subtitle: settingsStore.themeName === "system" ? "Follows Plasma's light or dark colours"
                                  : settingsStore.themeName === "black" ? "True black, for OLED screens" : ""
                        below: ConnectedButtonGroup {
                            h: 40
                            selected: settingsStore.themeName
                            segments: [
                                { value: "system", label: "System", icon: Icons.brightnessAuto },
                                { value: "light", label: "Light", icon: Icons.lightMode },
                                { value: "dark", label: "Dark", icon: Icons.darkMode },
                                { value: "black", label: "Black", icon: Icons.contrast }
                            ]
                            onChanged: (v) => settingsStore.themeName = v
                        }
                    }
                    ListRow {
                        icon: Icons.palette
                        title: "Use the Plasma accent colour"
                        subtitle: "Every colour in the app is built from one accent"
                        clickable: true
                        onClicked: plasmaSwitch.toggled(!plasmaSwitch.checked)
                        Rectangle {
                            anchors.verticalCenter: parent.verticalCenter
                            width: 24; height: 24; radius: 12
                            color: themeBridge.accentColor
                            border.width: 1
                            border.color: page.cs.outlineVariant
                            visible: plasmaSwitch.checked
                        }
                        MSwitch {
                            id: plasmaSwitch
                            anchors.verticalCenter: parent.verticalCenter
                            checked: settingsStore.accentColor.length === 0
                            onToggled: (on) => settingsStore.accentColor = on ? "" : themeBridge.accentColor.toUpperCase()
                        }
                    }
                    ListRow {
                        visible: !plasmaSwitch.checked
                        title: "Accent colour"
                        below: Flow {
                            width: parent.width
                            spacing: 10
                            Repeater {
                                model: page.accentPresets
                                delegate: Item {
                                    id: sw
                                    required property var modelData
                                    readonly property bool on: settingsStore.accentColor.toLowerCase() === modelData.value.toLowerCase()
                                    width: 48; height: 48
                                    Accessible.role: Accessible.RadioButton
                                    Accessible.name: modelData.label
                                    Accessible.checked: on
                                    Rectangle {
                                        anchors.centerIn: parent
                                        width: sw.on ? 48 : 40
                                        height: width
                                        radius: sw.on ? Theme.md : width / 2
                                        color: sw.modelData.value
                                        border.width: 1
                                        border.color: page.cs.outlineVariant
                                        Behavior on width { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                                        Behavior on radius { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                                        Icon {
                                            anchors.centerIn: parent
                                            visible: sw.on
                                            icon: Icons.check
                                            color: Qt.color(sw.modelData.value).hslLightness > 0.6 ? "#202020" : "#ffffff"
                                        }
                                    }
                                    MouseArea {
                                        anchors.fill: parent
                                        cursorShape: Qt.PointingHandCursor
                                        hoverEnabled: true
                                        onClicked: settingsStore.accentColor = sw.modelData.value
                                        ToolTip.visible: containsMouse
                                        ToolTip.text: sw.modelData.label
                                        ToolTip.delay: 500
                                    }
                                }
                            }
                        }
                    }
                    ListRow {
                        icon: Icons.fontDownload
                        title: "Reader font"
                        subtitle: settingsStore.readerFontFamily.length > 0 ? settingsStore.readerFontFamily
                                  : "Default (" + settingsStore.fontFamily + ")"
                        clickable: true
                        onClicked: fontPicker.open()
                        Text {
                            anchors.verticalCenter: parent.verticalCenter
                            text: "Aa"
                            color: page.cs.primary
                            font.family: settingsStore.readerFontFamily.length > 0 ? settingsStore.readerFontFamily
                                         : settingsStore.fontFamily === "sans" ? "sans-serif" : settingsStore.fontFamily
                            font.pixelSize: 26
                        }
                        Icon { anchors.verticalCenter: parent.verticalCenter; icon: Icons.chevronRight; color: page.cs.fgSurfaceVariant }
                    }
                    ListRow {
                        icon: Icons.notes
                        title: "Fallback font"
                        subtitle: "Used when no reader font is chosen"
                        below: ConnectedButtonGroup {
                            h: 36
                            selected: settingsStore.fontFamily
                            segments: [
                                { value: "sans", label: "Sans" },
                                { value: "serif", label: "Serif" },
                                { value: "monospace", label: "Mono" }
                            ]
                            onChanged: (v) => settingsStore.fontFamily = v
                        }
                    }
                    ListRow {
                        icon: Icons.formatSize
                        title: "Font size"
                        ValueText { text: settingsStore.fontSizeSp + " px" }
                        below: MSlider {
                            width: parent.width
                            from: 24; to: 96; stepSize: 1
                            value: settingsStore.fontSizeSp
                            onMoved: (v) => settingsStore.fontSizeSp = v
                        }
                    }
                    ListRow {
                        icon: Icons.autoStories
                        title: "Highlight the fixed letter"
                        subtitle: "Colour the letter your eye stays on"
                        clickable: true
                        onClicked: settingsStore.highlightOrp = !settingsStore.highlightOrp
                        MSwitch {
                            anchors.verticalCenter: parent.verticalCenter
                            checked: settingsStore.highlightOrp
                            onToggled: (on) => settingsStore.highlightOrp = on
                        }
                    }
                    ListRow {
                        icon: Icons.tune
                        title: "Hold in place"
                        subtitle: "Which letter stays in the same spot"
                        below: ConnectedButtonGroup {
                            h: 36
                            selected: settingsStore.anchorFirstLetter ? "first" : "orp"
                            segments: [
                                { value: "orp", label: "Pivot letter (ORP)" },
                                { value: "first", label: "First letter" }
                            ]
                            onChanged: (v) => settingsStore.anchorFirstLetter = (v === "first")
                        }
                    }
                }

                // ── Position and pauses ──
                ListGroup {
                    Layout.fillWidth: true
                    title: "Position and pauses"
                    ListRow {
                        title: "Horizontal position"
                        subtitle: "Drag to see it at full size"
                        ValueText { text: Math.round(settingsStore.pivotFraction * 100) + "%" }
                        below: MSlider {
                            id: hSlider
                            width: parent.width
                            from: 15; to: 60; stepSize: 1
                            value: Math.round(settingsStore.pivotFraction * 100)
                            onMoved: (v) => settingsStore.pivotFraction = v / 100
                        }
                    }
                    ListRow {
                        title: "Vertical position"
                        ValueText { text: Math.round(settingsStore.readerVerticalFraction * 100) + "%" }
                        below: MSlider {
                            id: vSlider
                            width: parent.width
                            from: 0; to: 100; stepSize: 1
                            value: Math.round(settingsStore.readerVerticalFraction * 100)
                            onMoved: (v) => settingsStore.readerVerticalFraction = v / 100
                        }
                    }
                    ListRow {
                        title: "Pause at a sentence end"
                        ValueText { text: rsvpEngine.sentenceEndPauseMultiplier.toFixed(1) + "×" }
                        below: MSlider {
                            width: parent.width
                            from: 1; to: 5; stepSize: 0.1
                            value: rsvpEngine.sentenceEndPauseMultiplier
                            onMoved: (v) => rsvpEngine.sentenceEndPauseMultiplier = Math.round(v * 10) / 10
                        }
                    }
                    ListRow {
                        title: "Pause at a comma"
                        ValueText { text: rsvpEngine.commaPauseMultiplier.toFixed(1) + "×" }
                        below: MSlider {
                            width: parent.width
                            from: 1; to: 3; stepSize: 0.1
                            value: rsvpEngine.commaPauseMultiplier
                            onMoved: (v) => rsvpEngine.commaPauseMultiplier = Math.round(v * 10) / 10
                        }
                    }
                    ListRow {
                        title: "Pause between paragraphs"
                        ValueText { text: rsvpEngine.paragraphPauseMultiplier.toFixed(1) + "×" }
                        below: MSlider {
                            width: parent.width
                            from: 1; to: 6; stepSize: 0.1
                            value: rsvpEngine.paragraphPauseMultiplier
                            onMoved: (v) => rsvpEngine.paragraphPauseMultiplier = Math.round(v * 10) / 10
                        }
                    }
                    ListRow {
                        title: "Slow down for long words"
                        subtitle: "Words at least this long stay up longer"
                        ValueText { text: rsvpEngine.longWordThreshold + " letters" }
                        below: MSlider {
                            width: parent.width
                            from: 4; to: 12; stepSize: 1
                            value: rsvpEngine.longWordThreshold
                            onMoved: (v) => rsvpEngine.longWordThreshold = v
                        }
                    }
                }

                // ── Web articles ──
                ListGroup {
                    Layout.fillWidth: true
                    title: "Web articles"
                    ListRow {
                        icon: Icons.web
                        title: "Use go-readability"
                        subtitle: "Cleaner article text. Off: the built-in extractor."
                        clickable: true
                        onClicked: settingsStore.useExternalReadability = !settingsStore.useExternalReadability
                        MSwitch {
                            anchors.verticalCenter: parent.verticalCenter
                            checked: settingsStore.useExternalReadability
                            onToggled: (on) => settingsStore.useExternalReadability = on
                        }
                    }
                }
            }
        }

        // ── live preview ──
        Rectangle {
            Layout.preferredWidth: Math.min(440, page.width * 0.38)
            Layout.fillHeight: true
            visible: page.width > 900
            radius: Theme.xl
            color: page.cs.surfaceContainerLow

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 24
                spacing: 16
                Text {
                    text: "Preview"
                    color: page.cs.fgSurface
                    font.pixelSize: Theme.titleLarge
                    font.weight: Font.Bold
                }
                Rectangle {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 220
                    radius: Theme.lgPlus
                    color: page.cs.surface
                    clip: true
                    ReadingBand { anchors.fill: parent; sizeScale: Math.min(1, 0.75 * 42 / Math.max(24, settingsStore.fontSizeSp) + 0.25) }
                }
                Text {
                    Layout.fillWidth: true
                    text: "At " + rsvpEngine.wordsPerMinute + " words a minute, without pauses:"
                    color: page.cs.fgSurfaceVariant
                    font.pixelSize: Theme.body
                    wrapMode: Text.Wrap
                }
                Repeater {
                    model: [
                        { label: "A news article", words: 1200, icon: Icons.article },
                        { label: "A long read", words: 6000, icon: Icons.web },
                        { label: "A novel", words: 90000, icon: Icons.menuBook }
                    ]
                    delegate: RowLayout {
                        id: estRow
                        required property var modelData
                        Layout.fillWidth: true
                        spacing: 12
                        Rectangle {
                            Layout.preferredWidth: 40; Layout.preferredHeight: 40; radius: Theme.md
                            color: page.cs.secondaryContainer
                            Icon { anchors.centerIn: parent; icon: estRow.modelData.icon; size: 20; color: page.cs.fgSecondaryContainer }
                        }
                        Text {
                            Layout.fillWidth: true
                            text: modelData.label + " · " + Fmt.count(modelData.words) + " words"
                            color: page.cs.fgSurface
                            font.pixelSize: Theme.body
                            elide: Text.ElideRight
                        }
                        Text {
                            text: Fmt.shortDuration(modelData.words * 60 / Math.max(1, rsvpEngine.wordsPerMinute))
                            color: page.cs.primary
                            font.pixelSize: Theme.titleSmall
                            font.weight: Font.Bold
                        }
                    }
                }
                Item { Layout.fillHeight: true }
                PillButton {
                    Layout.alignment: Qt.AlignHCenter
                    kind: "outlined"
                    icon: Icons.restartAlt
                    text: "Reset to defaults"
                    onClicked: resetDialog.open()
                }
            }
        }
    }

    // The reading band at its real size while a position slider is held. Same margins as ReaderPage's band
    // (top bar 12 + 64 + 8, bottom area 148), in the same content area, so the word lands where it will for real.
    Item {
        anchors.fill: parent
        anchors.topMargin: 84
        anchors.bottomMargin: 148
        opacity: page.positioning ? 1 : 0
        visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: Theme.effects } }
        ReadingBand { anchors.fill: parent }
    }

    component ValueText: Text {
        color: page.cs.primary
        font.pixelSize: Theme.titleMedium
        font.weight: Font.Bold
        font.features: { "tnum": 1 }
    }

    // FocusFrame + a sample word, laid out exactly like the reader's band.
    component ReadingBand: Item {
        id: band
        property real sizeScale: 1
        readonly property real pivotX: width * settingsStore.pivotFraction
        readonly property real wordCenterY: {
            const f = Math.max(0, Math.min(1, settingsStore.readerVerticalFraction))
            const lo = word.wordHeight / 2 + 24
            const hi = height - word.wordHeight / 2 - 24
            return hi > lo ? lo + (hi - lo) * f : height / 2
        }
        FocusFrame {
            anchors.fill: parent
            pivotX: band.pivotX
            wordCenterY: band.wordCenterY
            wordHeight: word.wordHeight
        }
        WordDisplay {
            id: word
            anchors.fill: parent
            text: "Reading"
            orpIndex: 2 // RsvpTokenizer::computeOrpIndex("Reading") -- static, no engine needed
            highlightOrp: settingsStore.highlightOrp
            anchorFirstLetter: settingsStore.anchorFirstLetter
            fontFamily: settingsStore.fontFamily
            readerFontFamily: settingsStore.readerFontFamily
            fontSizePx: Math.round(settingsStore.fontSizeSp * band.sizeScale)
            pivotColumnX: band.pivotX
            wordCenterY: band.wordCenterY
            trailingText: "at speed"
        }
    }

    MDialog {
        id: resetDialog
        parent: Overlay.overlay
        title: "Reset to defaults?"
        text: "Speed, appearance, position and pauses go back to how they were when you installed RSVP Reader. Your library stays."
        acceptText: "Reset"
        destructive: true
        onAccepted: page.resetAll()
    }

    FontPicker {
        id: fontPicker
        parent: Overlay.overlay
    }
}
