import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

Kirigami.Page {
    id: page
    title: "Reading"
    // The reader takes whatever width the library/settings columns leave.
    Kirigami.ColumnView.fillWidth: true

    // --- Theme -----------------------------------------------------------------
    // "system" follows Plasma (colours come from the un-overridden window root);
    // any other name forces a palette. The reading surfaces take these colours
    // *directly* -- no Kirigami.Theme override on the page, which kept breaking
    // the transport-button icons under some colour schemes.
    readonly property bool _forcedTheme: settingsStore.themeName !== "system"
    ThemePalette {
        id: readerPalette
        themeName: settingsStore.themeName
    }
    readonly property color _bgColor: _forcedTheme
        ? readerPalette.backgroundColor : applicationWindow().systemBackgroundColor
    readonly property color _fgColor: _forcedTheme
        ? readerPalette.textColor : applicationWindow().systemTextColor
    readonly property color _accentColor: settingsStore.accentColor.length > 0
        ? settingsStore.accentColor
        : (_forcedTheme ? readerPalette.highlightColor : applicationWindow().systemHighlightColor)

    // --- Focus mode: reading pane only, full screen ---------------------------
    property bool focusMode: false
    function _enterFocusMode() {
        const w = applicationWindow();
        page.focusMode = true;
        // Show a single column and make sure it's the reader.
        try {
            w.pageStack.columnView.columnResizeMode = Kirigami.ColumnView.SingleColumn;
        } catch (e) {}
        for (let i = w.pageStack.depth - 1; i >= 0; --i) {
            const it = w.pageStack.get(i);
            if (it && it.objectName === "readerPage") { w.pageStack.currentIndex = i; break; }
        }
        w.enterFocusWindow(); // snapshots the window state, then goes fullscreen
    }
    function _exitFocusMode() {
        const w = applicationWindow();
        page.focusMode = false;
        try {
            w.pageStack.columnView.columnResizeMode = Kirigami.ColumnView.FixedColumns;
        } catch (e) {}
        w.exitFocusWindow(); // restores the exact pre-focus size / maximized state
    }

    actions: [
        Kirigami.Action {
            icon.name: "view-table-of-contents-ltr"
            text: "Chapters"
            visible: rsvpEngine.chapters.length > 0
            onTriggered: applicationWindow().openChapters()
        },
        Kirigami.Action {
            icon.name: "view-list-text"
            text: "Normal view"
            onTriggered: applicationWindow().openDocumentView()
        },
        Kirigami.Action {
            icon.name: page.focusMode ? "view-restore" : "view-fullscreen"
            text: page.focusMode ? "Exit focus mode" : "Focus mode"
            onTriggered: page.focusMode ? page._exitFocusMode() : page._enterFocusMode()
        },
        Kirigami.Action {
            icon.name: "settings-configure"
            text: "Settings"
            onTriggered: applicationWindow().openSettings()
        }
    ]

    // h:mm:ss (no leading zero on hours) -- shared with LibraryPage.qml's row labels.
    function _formatDuration(totalSeconds) {
        const s = Math.max(0, Math.floor(totalSeconds));
        const hours = Math.floor(s / 3600);
        const minutes = Math.floor((s % 3600) / 60);
        const seconds = s % 60;
        return hours + ":" + String(minutes).padStart(2, "0") + ":" + String(seconds).padStart(2, "0");
    }

    // Thousands-grouped integer (locale-independent -- always a comma, matching
    // the rest of the app's untranslated English UI).
    function _formatCount(n) {
        return Math.floor(n).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ",");
    }

    function _remainingLabel() {
        return page._formatDuration(rsvpEngine.remainingMillis / 1000) + " remaining";
    }

    // Guarantee a solid fill behind the word band -- important for the OLED
    // "black" theme, where any un-painted gap would show through.
    Rectangle {
        anchors.fill: parent
        z: -1
        color: page._bgColor
    }

    ColumnLayout {
        anchors.fill: parent
        spacing: Kirigami.Units.largeSpacing

        Item {
            id: band
            Layout.fillWidth: true
            Layout.fillHeight: true
            Layout.minimumHeight: Kirigami.Units.gridUnit * 8
            clip: true

            readonly property real pivotX: width * settingsStore.pivotFraction
            // readerVerticalFraction: 0 = word at the top, 0.5 = centred, 1 = bottom.
            // Kept clear of the edges by half the word height plus a margin, so
            // 0 and 1 still show the whole word.
            readonly property real wordCenterY: {
                const f = Math.max(0, Math.min(1, settingsStore.readerVerticalFraction));
                const lo = wordDisplay.wordHeight / 2 + Kirigami.Units.gridUnit;
                const hi = height - wordDisplay.wordHeight / 2 - Kirigami.Units.gridUnit;
                return hi > lo ? lo + (hi - lo) * f : height / 2;
            }

            MouseArea {
                anchors.fill: parent
                onClicked: rsvpEngine.togglePlayPause()
            }

            FocusFrame {
                anchors.fill: parent
                visible: !rsvpEngine.isFinished
                pivotX: band.pivotX
                wordCenterY: band.wordCenterY
                wordHeight: wordDisplay.wordHeight
                progress: rsvpEngine.progress
                lineColor: page._fgColor
                accentColor: page._accentColor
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
                textColor: page._fgColor
                highlightColor: page._accentColor
            }

            Kirigami.Heading {
                anchors.centerIn: parent
                anchors.margins: Kirigami.Units.largeSpacing
                width: parent.width - Kirigami.Units.largeSpacing * 2
                visible: rsvpEngine.isFinished
                text: "Finished — tap restart to read again"
                level: 3
                color: page._fgColor
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.Wrap
            }
        }

        // Chapter title (elided, left) + a tight "•" + time/words remaining stacked
        // in two lines (right) -- keeps both numbers readable without truncating a
        // long chapter title on a single crowded line.
        RowLayout {
            id: footerRow
            // Deliberately *not* Layout.fillWidth -- that stretches the row to the
            // full column width, which then defeats AlignHCenter below (there'd be
            // no leftover space left to center within). Sized to its own content
            // and centered as a block instead; the title gets an explicit max width
            // of its own so it can still elide rather than pushing the row wider
            // than the page.
            Layout.alignment: Qt.AlignHCenter
            spacing: Kirigami.Units.smallSpacing

            readonly property string chapterTitle: {
                const ch = rsvpEngine.chapters;
                const ci = rsvpEngine.currentChapter;
                return (ci >= 0 && ci < ch.length) ? ch[ci].title : "";
            }

            Controls.Label {
                Layout.maximumWidth: Kirigami.Units.gridUnit * 14
                visible: footerRow.chapterTitle.length > 0
                text: footerRow.chapterTitle
                elide: Text.ElideRight
                opacity: 0.7
                color: page._fgColor
            }
            Controls.Label {
                visible: footerRow.chapterTitle.length > 0
                text: "•"
                opacity: 0.7
                color: page._fgColor
            }

            ColumnLayout {
                spacing: 0

                Controls.Label {
                    Layout.alignment: Qt.AlignRight
                    text: page._remainingLabel()
                    opacity: 0.7
                    color: page._fgColor
                }
                Controls.Label {
                    Layout.alignment: Qt.AlignRight
                    text: page._formatCount(rsvpEngine.wordsRemaining) + " words left"
                    opacity: 0.7
                    color: page._fgColor
                }
            }
        }

        RowLayout {
            Layout.alignment: Qt.AlignHCenter
            spacing: Kirigami.Units.largeSpacing

            Controls.ToolButton {
                icon.name: "media-playlist-repeat"
                icon.color: page._fgColor
                Controls.ToolTip.text: "Restart"
                Controls.ToolTip.visible: hovered
                onClicked: rsvpEngine.restart()
            }
            Controls.ToolButton {
                icon.name: "media-skip-backward"
                icon.color: page._fgColor
                Controls.ToolTip.text: "Previous sentence (hold: previous paragraph)"
                Controls.ToolTip.visible: hovered
                TapHandler {
                    onTapped: rsvpEngine.skipToPreviousSentence()
                    onLongPressed: rsvpEngine.skipToPreviousParagraph()
                }
            }
            Controls.Button {
                icon.name: rsvpEngine.isPlaying ? "media-playback-pause" : "media-playback-start"
                icon.color: page._fgColor
                text: rsvpEngine.isPlaying ? "Pause" : "Play"
                onClicked: rsvpEngine.togglePlayPause()
            }
            Controls.ToolButton {
                icon.name: "media-skip-forward"
                icon.color: page._fgColor
                Controls.ToolTip.text: "Next sentence (hold: next paragraph)"
                Controls.ToolTip.visible: hovered
                TapHandler {
                    onTapped: rsvpEngine.skipToNextSentence()
                    onLongPressed: rsvpEngine.skipToNextParagraph()
                }
            }
        }
    }
}
