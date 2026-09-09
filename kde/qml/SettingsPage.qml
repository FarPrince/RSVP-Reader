import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

Kirigami.ScrollablePage {
    id: page
    title: "Settings"

    Kirigami.FormLayout {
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
            Kirigami.FormData.label: "Font:"
            model: ["sans", "serif", "monospace"]
            currentIndex: model.indexOf(settingsStore.fontFamily)
            onActivated: settingsStore.fontFamily = model[currentIndex]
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
            Layout.fillWidth: true
            spacing: Kirigami.Units.largeSpacing

            Controls.Slider {
                id: pivotSlider
                Layout.fillWidth: true
                from: 15
                to: 60
                stepSize: 1
                snapMode: Controls.Slider.SnapAlways
                value: Math.round(settingsStore.pivotFraction * 100)
                onMoved: settingsStore.pivotFraction = value / 100
            }
            Controls.SpinBox {
                id: pivotSpin
                Layout.preferredWidth: Kirigami.Units.gridUnit * 5
                from: 15
                to: 60
                value: Math.round(settingsStore.pivotFraction * 100)
                onValueModified: settingsStore.pivotFraction = value / 100
            }
        }

        RowLayout {
            Kirigami.FormData.label: "Vertical position (%):"
            Layout.fillWidth: true
            spacing: Kirigami.Units.largeSpacing

            Controls.Slider {
                id: verticalSlider
                Layout.fillWidth: true
                from: 0
                to: 100
                stepSize: 1
                snapMode: Controls.Slider.SnapAlways
                value: Math.round(settingsStore.readerVerticalFraction * 100)
                onMoved: settingsStore.readerVerticalFraction = value / 100
            }
            Controls.SpinBox {
                id: verticalSpin
                Layout.preferredWidth: Kirigami.Units.gridUnit * 5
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
            Kirigami.FormData.label: "Use go-readability for web articles:"
            text: "Falls back to the built-in heuristic if unavailable"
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
}
