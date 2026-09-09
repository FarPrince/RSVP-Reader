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
        Item { Layout.fillWidth: true }
        Controls.Button {
            text: "Done"
            icon.name: "dialog-ok"
            onClicked: sheet.close()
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
            Kirigami.FormData.label: "Fallback font:"
            model: ["sans", "serif", "monospace"]
            currentIndex: model.indexOf(settingsStore.fontFamily)
            onActivated: settingsStore.fontFamily = model[currentIndex]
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

        RowLayout {
            Kirigami.FormData.label: "Pivot column (%):"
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
}
