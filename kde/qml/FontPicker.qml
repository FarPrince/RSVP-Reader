pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import M3E

// A searchable picker over every installed font family, each shown in its own face.
Popup {
    id: picker
    readonly property var cs: Theme.scheme
    readonly property var families: Qt.fontFamilies()
    modal: true
    focus: true
    anchors.centerIn: Overlay.overlay
    width: Math.min(520, (parent ? parent.width : 600) - 48)
    height: Math.min(640, (parent ? parent.height : 700) - 48)
    padding: 0
    onOpened: { search.text = ""; search.forceActiveFocus() }

    Overlay.modal: Rectangle { color: Qt.rgba(0, 0, 0, 0.32) }
    enter: Transition {
        NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.effects }
        NumberAnimation { property: "scale"; from: 0.92; to: 1; duration: Theme.spatial; easing.type: Easing.OutBack; easing.overshoot: Theme.overshoot }
    }
    exit: Transition { NumberAnimation { property: "opacity"; to: 0; duration: Theme.fastEffects } }
    background: Rectangle { radius: Theme.xl; color: picker.cs.surfaceContainerHigh }

    contentItem: ColumnLayout {
        spacing: 12
        Text {
            Layout.topMargin: 24
            Layout.leftMargin: 24
            text: "Reader font"
            color: picker.cs.fgSurface
            font.pixelSize: Theme.headlineSmall
            font.weight: Font.Bold
        }
        Rectangle {
            Layout.fillWidth: true
            Layout.leftMargin: 16
            Layout.rightMargin: 16
            Layout.preferredHeight: 48
            radius: 24
            color: picker.cs.surfaceContainerHighest
            RowLayout {
                anchors.fill: parent
                anchors.leftMargin: 16
                anchors.rightMargin: 16
                spacing: 10
                Icon { icon: Icons.search; color: picker.cs.fgSurfaceVariant; size: 20 }
                MTextField {
                    id: search
                    Layout.fillWidth: true
                    placeholderText: "Search " + picker.families.length + " fonts"
                    onAccepted: if (list.count > 0) { settingsStore.readerFontFamily = list.model[0]; picker.close() }
                }
            }
        }
        ListView {
            id: list
            Layout.fillWidth: true
            Layout.fillHeight: true
            Layout.leftMargin: 8
            Layout.rightMargin: 8
            clip: true
            spacing: 2
            model: {
                const q = search.text.trim().toLowerCase()
                return q.length === 0 ? picker.families : picker.families.filter(f => f.toLowerCase().indexOf(q) !== -1)
            }
            ScrollBar.vertical: MScrollBar {}
            WheelScroll { view: list; reducedMotion: Theme.motionScale === 0 }
            delegate: Item {
                id: row
                required property string modelData
                readonly property bool on: modelData === settingsStore.readerFontFamily
                width: ListView.view.width
                height: 52
                Rectangle {
                    anchors.fill: parent
                    radius: row.on ? height / 2 : Theme.md
                    color: row.on ? picker.cs.secondaryContainer : "transparent"
                    StateLayer { tint: picker.cs.fgSurface; hovered: ma.containsMouse; pressed: ma.pressed }
                }
                Text {
                    anchors.verticalCenter: parent.verticalCenter
                    anchors.left: parent.left
                    anchors.right: parent.right
                    anchors.leftMargin: 20
                    anchors.rightMargin: 20
                    text: row.modelData
                    font.family: row.modelData
                    font.pixelSize: 19
                    elide: Text.ElideRight
                    color: row.on ? picker.cs.fgSecondaryContainer : picker.cs.fgSurface
                }
                MouseArea {
                    id: ma
                    anchors.fill: parent
                    hoverEnabled: true
                    cursorShape: Qt.PointingHandCursor
                    onClicked: { settingsStore.readerFontFamily = row.modelData; picker.close() }
                }
            }
            Text {
                anchors.centerIn: parent
                visible: list.count === 0
                text: "No matching fonts"
                color: picker.cs.fgSurfaceVariant
            }
        }
        RowLayout {
            Layout.fillWidth: true
            Layout.margins: 16
            PillButton {
                kind: "text"
                icon: Icons.undo
                text: "Use default (" + settingsStore.fontFamily + ")"
                onClicked: { settingsStore.readerFontFamily = ""; picker.close() }
            }
            Item { Layout.fillWidth: true }
            PillButton { kind: "tonal"; text: "Close"; onClicked: picker.close() }
        }
    }
}
