import QtQuick
import QtQuick.Controls as Controls
import QtQuick.Layouts
import org.kde.kirigami as Kirigami

Kirigami.Page {
    id: page
    title: "Reading"

    actions: [
        Kirigami.Action {
            icon.name: "settings-configure"
            text: "Settings"
            onTriggered: applicationWindow().openSettings()
        }
    ]

    function _remainingLabel() {
        const totalSeconds = Math.floor(rsvpEngine.remainingMillis / 1000);
        const minutes = Math.floor(totalSeconds / 60);
        const seconds = totalSeconds % 60;
        return minutes + ":" + String(seconds).padStart(2, "0") + " remaining";
    }

    ColumnLayout {
        anchors.fill: parent
        spacing: Kirigami.Units.largeSpacing

        Controls.ProgressBar {
            Layout.fillWidth: true
            from: 0
            to: 1
            value: rsvpEngine.progress
        }

        Item {
            Layout.fillWidth: true
            Layout.fillHeight: true

            MouseArea {
                anchors.fill: parent
                onClicked: rsvpEngine.togglePlayPause()
            }

            WordDisplay {
                anchors.centerIn: parent
                visible: !rsvpEngine.isFinished
                text: rsvpEngine.currentText
                orpIndex: rsvpEngine.orpIndex
                highlightOrp: settingsStore.highlightOrp
                fontFamily: settingsStore.fontFamily
                fontSizePx: settingsStore.fontSizeSp
            }

            Kirigami.Heading {
                anchors.centerIn: parent
                anchors.margins: Kirigami.Units.largeSpacing
                width: parent.width - Kirigami.Units.largeSpacing * 2
                visible: rsvpEngine.isFinished
                text: "Finished — tap restart to read again"
                level: 3
                horizontalAlignment: Text.AlignHCenter
                wrapMode: Text.Wrap
            }
        }

        Controls.Label {
            Layout.alignment: Qt.AlignHCenter
            text: page._remainingLabel()
            opacity: 0.7
        }

        RowLayout {
            Layout.alignment: Qt.AlignHCenter
            spacing: Kirigami.Units.largeSpacing

            Controls.ToolButton {
                icon.name: "media-playlist-repeat"
                Controls.ToolTip.text: "Restart"
                Controls.ToolTip.visible: hovered
                onClicked: rsvpEngine.restart()
            }
            Controls.ToolButton {
                icon.name: "media-skip-backward"
                Controls.ToolTip.text: "Previous chunk"
                Controls.ToolTip.visible: hovered
                onClicked: rsvpEngine.stepBackward()
            }
            Controls.Button {
                icon.name: rsvpEngine.isPlaying ? "media-playback-pause" : "media-playback-start"
                text: rsvpEngine.isPlaying ? "Pause" : "Play"
                onClicked: rsvpEngine.togglePlayPause()
            }
            Controls.ToolButton {
                icon.name: "media-skip-forward"
                Controls.ToolTip.text: "Next chunk"
                Controls.ToolTip.visible: hovered
                onClicked: rsvpEngine.stepForward()
            }
        }
    }
}
