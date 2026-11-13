import QtQuick
import M3E

// A filter chip: outlined while off; on, it fills with the secondary container and shows a check that grows in.
Item {
    id: c
    property Scheme cs: Theme.scheme
    property string text: ""
    property string icon: ""
    property bool selected: false
    signal clicked()
    implicitHeight: 32
    implicitWidth: row.implicitWidth + 24
    activeFocusOnTab: true
    Keys.onSpacePressed: c.clicked()
    Accessible.role: Accessible.CheckBox
    Accessible.name: text
    Accessible.checked: selected

    readonly property color fg: selected ? cs.fgSecondaryContainer : cs.fgSurfaceVariant
    Rectangle {
        anchors.fill: parent
        radius: c.selected ? height / 2 : Theme.sm
        color: c.selected ? c.cs.secondaryContainer : "transparent"
        border.width: c.selected ? 0 : 1
        border.color: c.cs.outlineVariant
        Behavior on radius { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
        Behavior on color { ColorAnimation { duration: Theme.effects } }
        StateLayer { tint: c.fg; hovered: area.containsMouse; pressed: area.pressed }
    }
    Rectangle {
        anchors.fill: parent
        radius: height / 2
        color: "transparent"
        border.width: c.activeFocus ? 2 : 0
        border.color: c.cs.secondary
    }
    Row {
        id: row
        anchors.centerIn: parent
        spacing: 6
        Icon {
            id: mark
            anchors.verticalCenter: parent.verticalCenter
            icon: c.selected ? Icons.check : c.icon
            visible: c.selected || c.icon !== ""
            size: 18
            color: c.fg
            scale: c.selected || c.icon !== "" ? 1 : 0
        }
        Text {
            anchors.verticalCenter: parent.verticalCenter
            text: c.text
            color: c.fg
            font.pixelSize: Theme.labelLarge
            font.weight: Font.DemiBold
        }
    }
    MouseArea {
        id: area
        anchors.fill: parent
        hoverEnabled: true
        cursorShape: Qt.PointingHandCursor
        onClicked: c.clicked()
    }
}
