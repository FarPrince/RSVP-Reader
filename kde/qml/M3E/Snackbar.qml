import QtQuick
import M3E

// A snackbar: inverse-surface message at the bottom with an optional action, springing up from below.
// show("Book deleted", "Undo", () => ...) ; it hides itself after [timeout] ms, or on the action.
Item {
    id: s
    property Scheme cs: Theme.scheme
    property int timeout: 5000
    property string text: ""
    property string actionText: ""
    property var _action: null
    property var _onTimeout: null
    property bool shown: false
    signal dismissed(bool byAction)
    implicitHeight: 48
    implicitWidth: Math.min(560, Math.max(320, label.implicitWidth + actionBtn.width + 48))
    width: implicitWidth
    height: implicitHeight
    visible: lift < 1
    // 0 = in place, 1 = below its rest position and transparent
    property real lift: shown ? 0 : 1
    Behavior on lift { NumberAnimation { duration: Theme.spatial; easing.type: s.shown ? Easing.OutBack : Easing.InCubic; easing.overshoot: Theme.overshoot } }
    opacity: 1 - lift
    transform: Translate { y: s.lift * 24 }

    /// onAction runs on the action; onTimeout when it goes away any other way (timeout, replaced, dismiss()).
    function show(message, action, onAction, onTimeout) {
        if (shown) finish(false)
        text = message
        actionText = action || ""
        _action = onAction || null
        _onTimeout = onTimeout || null
        shown = true
        timer.restart()
    }
    function dismiss() { if (shown) finish(false) }
    function finish(byAction) {
        timer.stop()
        shown = false
        const a = _action, t = _onTimeout
        _action = null; _onTimeout = null
        if (byAction && a) a()
        else if (!byAction && t) t()
        dismissed(byAction)
    }
    Timer { id: timer; interval: s.timeout; onTriggered: s.finish(false) }

    Rectangle {
        anchors.fill: parent
        radius: Theme.sm
        color: s.cs.inverseSurface
    }
    Text {
        id: label
        anchors.left: parent.left
        anchors.leftMargin: 16
        anchors.right: actionBtn.left
        anchors.rightMargin: 8
        anchors.verticalCenter: parent.verticalCenter
        text: s.text
        color: s.cs.fgInverseSurface
        font.pixelSize: Theme.body
        elide: Text.ElideRight
    }
    Item {
        id: actionBtn
        anchors.right: parent.right
        anchors.rightMargin: 4
        anchors.verticalCenter: parent.verticalCenter
        visible: s.actionText !== ""
        width: visible ? actLabel.implicitWidth + 24 : 0
        height: 40
        Rectangle {
            anchors.fill: parent
            radius: height / 2
            color: "transparent"
            StateLayer { tint: s.cs.inversePrimary; hovered: actArea.containsMouse; pressed: actArea.pressed }
        }
        Text {
            id: actLabel
            anchors.centerIn: parent
            text: s.actionText
            color: s.cs.inversePrimary
            font.pixelSize: Theme.labelLarge
            font.weight: Font.DemiBold
        }
        MouseArea { id: actArea; anchors.fill: parent; hoverEnabled: true; cursorShape: Qt.PointingHandCursor; onClicked: s.finish(true) }
    }
}
