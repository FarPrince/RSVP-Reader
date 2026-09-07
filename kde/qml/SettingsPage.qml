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
            Kirigami.FormData.label: "Highlight pivot letter (ORP):"
            checked: settingsStore.highlightOrp
            onToggled: settingsStore.highlightOrp = checked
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
