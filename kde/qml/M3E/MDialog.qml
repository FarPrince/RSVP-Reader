import QtQuick
import QtQuick.Controls.Basic
import M3E

// A Material 3 basic dialog: large corners, a headline, supporting text and text buttons, over a scrim.
// It scales up a little as it opens.
Popup {
    id: d
    property Scheme cs: Theme.scheme
    property string title: ""
    property string text: ""
    property string acceptText: "OK"
    property string rejectText: "Cancel"
    property bool destructive: false
    default property alias extra: more.data
    signal accepted()
    signal rejected()
    modal: true
    focus: true
    anchors.centerIn: Overlay.overlay
    width: Math.min(560, (parent ? parent.width : 600) - 48)
    padding: 24
    closePolicy: Popup.CloseOnEscape | Popup.CloseOnPressOutside
    onClosed: if (!_accepting) rejected()
    property bool _accepting: false
    onAboutToShow: _accepting = false

    Overlay.modal: Rectangle { color: Qt.rgba(0, 0, 0, 0.32) }
    enter: Transition {
        NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.effects }
        NumberAnimation { property: "scale"; from: 0.9; to: 1; duration: Theme.spatial; easing.type: Easing.OutBack; easing.overshoot: Theme.overshoot }
    }
    exit: Transition {
        NumberAnimation { property: "opacity"; to: 0; duration: Theme.fastEffects }
    }
    background: Rectangle { radius: Theme.xl; color: d.cs.surfaceContainerHigh }

    contentItem: Column {
        spacing: 16
        Text {
            width: parent.width
            text: d.title
            color: d.cs.fgSurface
            font.pixelSize: Theme.headlineSmall
            font.weight: Font.Bold
            wrapMode: Text.Wrap
        }
        Text {
            width: parent.width
            visible: d.text !== ""
            text: d.text
            color: d.cs.fgSurfaceVariant
            font.pixelSize: Theme.body
            wrapMode: Text.Wrap
        }
        Item { id: more; width: parent.width; implicitHeight: childrenRect.height; height: implicitHeight; visible: children.length > 0 }
        Row {
            anchors.right: parent.right
            spacing: 8
            PillButton {
                kind: "text"
                visible: d.rejectText !== ""
                text: d.rejectText
                h: 40
                onClicked: d.close()
            }
            PillButton {
                kind: d.destructive ? "filled" : "text"
                text: d.acceptText
                h: 40
                onClicked: { d._accepting = true; d.accepted(); d.close() }
            }
        }
    }
}
