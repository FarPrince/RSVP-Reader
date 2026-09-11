import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

// Settings as a centred modal sheet rather than a page in the column view --
// the column view kept giving it an unpredictable width and no way to dismiss.
Kirigami.OverlaySheet {
    id: sheet
    title: "Settings"

    readonly property var _accentColors: [
        { label: "Theme default", value: "" },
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

    footer: RowLayout {
        Controls.Button {
            text: "Reset to defaults"
            icon.name: "edit-undo"
            onClicked: resetDialog.open()
        }
        Item { Layout.fillWidth: true }
        Controls.Button {
            text: "Done"
            icon.name: "dialog-ok"
            onClicked: sheet.close()
        }
    }

    Kirigami.PromptDialog {
        id: resetDialog
        title: "Reset to defaults?"
        subtitle: "This resets speed, appearance, and pausing back to their default values."
        standardButtons: Kirigami.Dialog.Ok | Kirigami.Dialog.Cancel
        onAccepted: {
            rsvpEngine.wordsPerMinute = 300;
            rsvpEngine.chunkSize = 1;
            rsvpEngine.sentenceEndPauseMultiplier = 2.5;
            rsvpEngine.commaPauseMultiplier = 1.5;
            rsvpEngine.paragraphPauseMultiplier = 3.0;
            rsvpEngine.longWordThreshold = 7;
            settingsStore.themeName = "system";
            settingsStore.accentColor = "";
            settingsStore.fontFamily = "sans";
            settingsStore.readerFontFamily = "";
            settingsStore.fontSizeSp = 42;
            settingsStore.highlightOrp = true;
            settingsStore.anchorFirstLetter = false;
            settingsStore.pivotFraction = 0.35;
            settingsStore.readerVerticalFraction = 0.5;
            settingsStore.useExternalReadability = true;
        }
    }

    Kirigami.FormLayout {
        id: form
        implicitWidth: Kirigami.Units.gridUnit * 26

        Controls.SpinBox {
            Kirigami.FormData.label: "Words per minute:"
            from: 100
            to: 1000
            stepSize: 10
            value: rsvpEngine.wordsPerMinute
            onValueModified: rsvpEngine.wordsPerMinute = value
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Words per flash:"
            from: 1
            to: 6
            value: rsvpEngine.chunkSize
            onValueModified: rsvpEngine.chunkSize = value
        }

        Kirigami.Separator {
            Kirigami.FormData.isSection: true
            Kirigami.FormData.label: "Appearance"
        }

        Controls.ComboBox {
            Kirigami.FormData.label: "Theme:"
            textRole: "label"
            valueRole: "value"
            model: [
                { label: "System", value: "system" },
                { label: "Light", value: "light" },
                { label: "Dark", value: "dark" },
                { label: "Black (OLED)", value: "black" }
            ]
            currentIndex: Math.max(0, ["system", "light", "dark", "black"].indexOf(settingsStore.themeName))
            onActivated: settingsStore.themeName = currentValue
        }

        Controls.ComboBox {
            Kirigami.FormData.label: "Accent colour:"
            textRole: "label"
            valueRole: "value"
            model: sheet._accentColors
            currentIndex: {
                const i = sheet._accentColors.findIndex(function (c) {
                    return c.value.toLowerCase() === settingsStore.accentColor.toLowerCase();
                });
                return i < 0 ? 0 : i;
            }
            onActivated: settingsStore.accentColor = currentValue
        }

        Controls.ComboBox {
            id: fallbackFontCombo
            Kirigami.FormData.label: "Fallback font:"
            model: ["sans", "serif", "monospace"]
            currentIndex: model.indexOf(settingsStore.fontFamily)
            onActivated: settingsStore.fontFamily = model[currentIndex]

            // Preview each option in the family it names, in the popup list only --
            // the KDE desktop widget style's native ComboBox doesn't support a custom
            // contentItem (it expects one with an editable-field interface like
            // positionToRectangle; a plain Label there breaks the popup entirely and
            // silently prevents the whole Settings sheet from opening), so only the
            // dropdown delegate is customized, matching the reader-font picker below.
            delegate: Controls.ItemDelegate {
                required property string modelData
                width: ListView.view ? ListView.view.width : implicitWidth
                text: modelData
                font.family: modelData === "sans" ? "sans-serif" : modelData
                highlighted: modelData === settingsStore.fontFamily
            }
        }

        Controls.Button {
            Kirigami.FormData.label: "Reader font:"
            text: settingsStore.readerFontFamily.length > 0
                ? settingsStore.readerFontFamily
                : "Default (" + settingsStore.fontFamily + ")"
            onClicked: fontSheet.open()
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Font size:"
            from: 24
            to: 96
            value: settingsStore.fontSizeSp
            onValueModified: settingsStore.fontSizeSp = value
        }

        Controls.CheckBox {
            Kirigami.FormData.label: "Highlight fixed letter:"
            checked: settingsStore.highlightOrp
            onToggled: settingsStore.highlightOrp = checked
        }

        Controls.ComboBox {
            Kirigami.FormData.label: "Hold in place:"
            model: ["Pivot letter (ORP)", "First letter"]
            currentIndex: settingsStore.anchorFirstLetter ? 1 : 0
            onActivated: settingsStore.anchorFirstLetter = (currentIndex === 1)
        }

        // Live preview of the flashed word, right above the two controls it most
        // directly demonstrates -- horizontal and vertical position -- so dragging
        // either shows the effect immediately, OneUI-brightness-slider style.
        Item {
            id: preview
            Kirigami.FormData.label: "Preview:"
            Layout.fillWidth: true
            implicitHeight: Kirigami.Units.gridUnit * 7
            clip: true

            readonly property real pivotX: width * settingsStore.pivotFraction
            // Same margin constant ReaderPage.qml's band uses for wordCenterY, so a
            // given vertical fraction reads the same way here as it will for real.
            readonly property real wordCenterY: {
                const f = Math.max(0, Math.min(1, settingsStore.readerVerticalFraction));
                const lo = previewWord.wordHeight / 2 + Kirigami.Units.gridUnit;
                const hi = height - previewWord.wordHeight / 2 - Kirigami.Units.gridUnit;
                return hi > lo ? lo + (hi - lo) * f : height / 2;
            }

            Rectangle {
                anchors.fill: parent
                radius: Kirigami.Units.smallSpacing
                color: Kirigami.Theme.alternateBackgroundColor
                border.width: 1
                border.color: Qt.rgba(Kirigami.Theme.textColor.r, Kirigami.Theme.textColor.g,
                                      Kirigami.Theme.textColor.b, 0.15)
            }

            FocusFrame {
                anchors.fill: parent
                pivotX: preview.pivotX
                wordCenterY: preview.wordCenterY
                wordHeight: previewWord.wordHeight
                progress: 0.4
                lineColor: Kirigami.Theme.textColor
                accentColor: settingsStore.accentColor.length > 0
                    ? settingsStore.accentColor : Kirigami.Theme.highlightColor
            }

            WordDisplay {
                id: previewWord
                anchors.fill: parent
                text: "Reading"
                orpIndex: 2 // matches RsvpTokenizer::computeOrpIndex("Reading") -- static, no engine needed
                highlightOrp: settingsStore.highlightOrp
                anchorFirstLetter: settingsStore.anchorFirstLetter
                fontFamily: settingsStore.fontFamily
                readerFontFamily: settingsStore.readerFontFamily
                fontSizePx: settingsStore.fontSizeSp
                pivotColumnX: preview.pivotX
                wordCenterY: preview.wordCenterY
                textColor: Kirigami.Theme.textColor
                highlightColor: settingsStore.accentColor.length > 0
                    ? settingsStore.accentColor : Kirigami.Theme.highlightColor
            }
        }

        RowLayout {
            Kirigami.FormData.label: "Horizontal position (%):"
            spacing: Kirigami.Units.largeSpacing

            Controls.Slider {
                id: pivotSlider
                Layout.preferredWidth: Kirigami.Units.gridUnit * 9
                from: 15
                to: 60
                stepSize: 1
                snapMode: Controls.Slider.SnapAlways
                value: Math.round(settingsStore.pivotFraction * 100)
                onMoved: settingsStore.pivotFraction = value / 100
            }
            Controls.SpinBox {
                id: pivotSpin
                Layout.preferredWidth: Kirigami.Units.gridUnit * 4
                from: 15
                to: 60
                value: Math.round(settingsStore.pivotFraction * 100)
                onValueModified: settingsStore.pivotFraction = value / 100
            }
        }

        RowLayout {
            Kirigami.FormData.label: "Vertical position (%):"
            spacing: Kirigami.Units.largeSpacing

            Controls.Slider {
                id: verticalSlider
                Layout.preferredWidth: Kirigami.Units.gridUnit * 9
                from: 0
                to: 100
                stepSize: 1
                snapMode: Controls.Slider.SnapAlways
                value: Math.round(settingsStore.readerVerticalFraction * 100)
                onMoved: settingsStore.readerVerticalFraction = value / 100
            }
            Controls.SpinBox {
                id: verticalSpin
                Layout.preferredWidth: Kirigami.Units.gridUnit * 4
                from: 0
                to: 100
                value: Math.round(settingsStore.readerVerticalFraction * 100)
                onValueModified: settingsStore.readerVerticalFraction = value / 100
            }
        }

        // Qt Quick Controls sever a control's `value` binding once it is driven
        // imperatively (arrow click, drag), so keep the paired slider/spinbox in
        // step by re-asserting from the store on every change.
        Connections {
            target: settingsStore
            function onChanged() {
                const p = Math.round(settingsStore.pivotFraction * 100);
                if (!pivotSlider.pressed && pivotSlider.value !== p) pivotSlider.value = p;
                if (!pivotSpin.activeFocus && pivotSpin.value !== p) pivotSpin.value = p;
                const v = Math.round(settingsStore.readerVerticalFraction * 100);
                if (!verticalSlider.pressed && verticalSlider.value !== v) verticalSlider.value = v;
                if (!verticalSpin.activeFocus && verticalSpin.value !== v) verticalSpin.value = v;
            }
        }

        Kirigami.Separator {
            Kirigami.FormData.isSection: true
            Kirigami.FormData.label: "Article extraction"
        }

        Controls.CheckBox {
            Kirigami.FormData.label: "Web articles:"
            text: "Use go-readability (else built-in heuristic)"
            checked: settingsStore.useExternalReadability
            onToggled: settingsStore.useExternalReadability = checked
        }

        Kirigami.Separator {
            Kirigami.FormData.isSection: true
            Kirigami.FormData.label: "Advanced pausing"
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Sentence-end pause (×10):"
            from: 10
            to: 50
            value: Math.round(rsvpEngine.sentenceEndPauseMultiplier * 10)
            onValueModified: rsvpEngine.sentenceEndPauseMultiplier = value / 10
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Comma pause (×10):"
            from: 10
            to: 30
            value: Math.round(rsvpEngine.commaPauseMultiplier * 10)
            onValueModified: rsvpEngine.commaPauseMultiplier = value / 10
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Paragraph pause (×10):"
            from: 10
            to: 60
            value: Math.round(rsvpEngine.paragraphPauseMultiplier * 10)
            onValueModified: rsvpEngine.paragraphPauseMultiplier = value / 10
        }

        Controls.SpinBox {
            Kirigami.FormData.label: "Long word threshold (chars):"
            from: 4
            to: 12
            value: rsvpEngine.longWordThreshold
            onValueModified: rsvpEngine.longWordThreshold = value
        }
    }

    // Searchable picker over every font family installed on the system.
    Kirigami.OverlaySheet {
        id: fontSheet
        parent: applicationWindow().overlay
        title: "Reader font"

        readonly property var _allFamilies: Qt.fontFamilies()

        header: ColumnLayout {
            spacing: Kirigami.Units.smallSpacing

            Kirigami.SearchField {
                id: fontSearch
                Layout.fillWidth: true
                placeholderText: "Search fonts…"
            }
            Controls.Button {
                Layout.fillWidth: true
                text: "Use default (" + settingsStore.fontFamily + ")"
                icon.name: "edit-undo"
                onClicked: {
                    settingsStore.readerFontFamily = "";
                    fontSheet.close();
                }
            }
        }

        ListView {
            id: fontList
            implicitWidth: Kirigami.Units.gridUnit * 18
            implicitHeight: Kirigami.Units.gridUnit * 20
            clip: true
            model: {
                const q = fontSearch.text.trim().toLowerCase();
                if (q.length === 0)
                    return fontSheet._allFamilies;
                return fontSheet._allFamilies.filter(function (f) {
                    return f.toLowerCase().indexOf(q) !== -1;
                });
            }

            delegate: Controls.ItemDelegate {
                required property string modelData
                width: ListView.view.width
                text: modelData
                font.family: modelData
                font.pixelSize: Kirigami.Units.gridUnit * 1.2
                highlighted: modelData === settingsStore.readerFontFamily
                onClicked: {
                    settingsStore.readerFontFamily = modelData;
                    fontSheet.close();
                }
            }

            Kirigami.PlaceholderMessage {
                anchors.centerIn: parent
                width: parent.width - Kirigami.Units.gridUnit * 2
                visible: fontList.count === 0
                text: "No matching fonts"
            }
        }
    }

    // OneUI brightness-slider-style live preview: while either position slider is
    // actually being dragged, dim the whole window behind a large version of the
    // same preview so the effect is unmistakable -- parented to the window's own
    // overlay layer (like fontSheet above) so it sits above everything, not just
    // this sheet.
    //
    // The preview item is only *created* (and so only ever parented into
    // applicationWindow().overlay) while a slider is actually pressed, via this
    // Loader -- parenting a permanent, always-present Item into the window's
    // QQuickOverlay (even one that stays visible:false at rest) makes
    // QQuickOverlay start intercepting every pointer event for the entire
    // window, for the app's whole lifetime, since Overlay only expects to host
    // transient popups, not a static child. That silently broke every click
    // everywhere -- header actions, library rows, delete buttons -- with no
    // visible symptom, since the intercepting item itself never rendered
    // anything. Do not reintroduce a statically-parented always-there child of
    // applicationWindow().overlay.
    Loader {
        active: pivotSlider.pressed || verticalSlider.pressed
        sourceComponent: Item {
            id: positionPreviewOverlay
            parent: applicationWindow().overlay
            anchors.fill: parent
            z: 1000

            Rectangle {
                anchors.fill: parent
                color: Kirigami.Theme.backgroundColor
                opacity: 0.96
            }

            // Spans (almost) the whole window, not a small capped box -- the point of
            // this overlay is to show exactly where the word will land in the real
            // reading pane, which itself uses the full window width/height minus the
            // toolbar and footer. A narrower preview made the same percentage look
            // like it landed somewhere different once you actually opened the reader.
            Item {
                id: bigPreview
                anchors.fill: parent
                // The real reading band (ReaderPage.qml) has *zero* horizontal margin --
                // Layout.fillWidth with nothing eating into the sides -- so a pivot
                // fraction has to map to the exact same width here or "35% across" ends
                // up looking like a different spot once you actually open the reader.
                // Vertically there's no way to be pixel-exact without duplicating the
                // reader's whole footer (chapter/time labels + playback buttons, whose
                // combined height isn't a fixed constant), so topMargin uses the real,
                // live global-toolbar height and bottomMargin is a reasoned estimate of
                // that footer -- closer than a blind guess, not a guarantee.
                anchors.leftMargin: 0
                anchors.rightMargin: 0
                anchors.topMargin: applicationWindow().pageStack.globalToolBar.height
                anchors.bottomMargin: Kirigami.Units.gridUnit * 5

                readonly property real pivotX: width * settingsStore.pivotFraction
                readonly property real wordCenterY: {
                    const f = Math.max(0, Math.min(1, settingsStore.readerVerticalFraction));
                    const lo = bigPreviewWord.wordHeight / 2 + Kirigami.Units.gridUnit;
                    const hi = height - bigPreviewWord.wordHeight / 2 - Kirigami.Units.gridUnit;
                    return hi > lo ? lo + (hi - lo) * f : height / 2;
                }

                FocusFrame {
                    anchors.fill: parent
                    pivotX: bigPreview.pivotX
                    wordCenterY: bigPreview.wordCenterY
                    wordHeight: bigPreviewWord.wordHeight
                    progress: 0.4
                    lineColor: Kirigami.Theme.textColor
                    accentColor: settingsStore.accentColor.length > 0
                        ? settingsStore.accentColor : Kirigami.Theme.highlightColor
                }

                WordDisplay {
                    id: bigPreviewWord
                    anchors.fill: parent
                    text: "Reading"
                    orpIndex: 2 // matches RsvpTokenizer::computeOrpIndex("Reading")
                    highlightOrp: settingsStore.highlightOrp
                    anchorFirstLetter: settingsStore.anchorFirstLetter
                    fontFamily: settingsStore.fontFamily
                    readerFontFamily: settingsStore.readerFontFamily
                    fontSizePx: settingsStore.fontSizeSp * 2
                    pivotColumnX: bigPreview.pivotX
                    wordCenterY: bigPreview.wordCenterY
                    textColor: Kirigami.Theme.textColor
                    highlightColor: settingsStore.accentColor.length > 0
                        ? settingsStore.accentColor : Kirigami.Theme.highlightColor
                }
            }
        }
    }
}
