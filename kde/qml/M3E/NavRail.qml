pragma ComponentBehavior: Bound
import QtQuick
import M3E

// Material 3 Expressive navigation rail: an optional FAB on top, then destinations. The selected destination's
// pill indicator grows out from its centre with a spring; labels sit under the icons.
Item {
    id: rail
    property Scheme cs: Theme.scheme
    /// [{key, icon, label, enabled}]
    property var items: []
    property string current: ""
    property string fabIcon: ""
    property string fabTip: ""
    signal activated(string key)
    signal fabClicked()
    implicitWidth: 96

    Column {
        anchors.top: parent.top
        anchors.topMargin: 20
        anchors.horizontalCenter: parent.horizontalCenter
        spacing: 12

        Item {
            id: fab
            visible: rail.fabIcon !== ""
            width: 56
            height: 56
            anchors.horizontalCenter: parent.horizontalCenter
            scale: fabArea.pressed ? 0.94 : 1
            Behavior on scale { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
            Rectangle {
                anchors.fill: parent
                radius: fabArea.pressed ? Theme.md : Theme.lg
                color: rail.cs.primaryContainer
                Behavior on radius { NumberAnimation { duration: Theme.fastSpatial } }
                StateLayer { tint: rail.cs.fgPrimaryContainer; hovered: fabArea.containsMouse; pressed: fabArea.pressed }
            }
            Icon { anchors.centerIn: parent; icon: rail.fabIcon; color: rail.cs.fgPrimaryContainer }
            MouseArea { id: fabArea; anchors.fill: parent; hoverEnabled: true; cursorShape: Qt.PointingHandCursor; onClicked: rail.fabClicked() }
            Accessible.role: Accessible.Button
            Accessible.name: rail.fabTip
        }
        Item { width: 1; height: 12; visible: fab.visible }

        Repeater {
            model: rail.items
            delegate: Item {
                id: dest
                required property var modelData
                readonly property bool on: modelData.key === rail.current
                readonly property bool usable: modelData.enabled === undefined || modelData.enabled
                width: 80
                height: 64
                opacity: usable ? 1 : 0.38
                Accessible.role: Accessible.PageTab
                Accessible.name: modelData.label
                Accessible.selected: on

                property real t: on ? 1 : 0
                Behavior on t { NumberAnimation { duration: Theme.fastSpatial; easing.type: Easing.OutBack; easing.overshoot: Theme.fastOvershoot } }
                Rectangle {
                    id: pill
                    width: 56
                    height: 32
                    anchors.horizontalCenter: parent.horizontalCenter
                    y: 4
                    radius: 16
                    color: "transparent"
                    StateLayer { tint: rail.cs.fgSurface; hovered: area.containsMouse && dest.usable; pressed: area.pressed }
                }
                Rectangle {
                    anchors.centerIn: pill
                    width: Math.max(0, 56 * dest.t)
                    height: 32
                    radius: 16
                    color: rail.cs.secondaryContainer
                    opacity: Math.min(1, dest.t * 2)
                }
                Icon {
                    anchors.centerIn: pill
                    icon: dest.modelData.icon
                    color: dest.on ? rail.cs.fgSecondaryContainer : rail.cs.fgSurfaceVariant
                }
                Text {
                    anchors.horizontalCenter: parent.horizontalCenter
                    anchors.top: pill.bottom
                    anchors.topMargin: 4
                    text: dest.modelData.label
                    color: dest.on ? rail.cs.fgSurface : rail.cs.fgSurfaceVariant
                    font.pixelSize: Theme.labelMedium
                    font.weight: dest.on ? Font.Bold : Font.DemiBold
                }
                MouseArea {
                    id: area
                    anchors.fill: parent
                    hoverEnabled: true
                    enabled: dest.usable
                    cursorShape: Qt.PointingHandCursor
                    onClicked: rail.activated(dest.modelData.key)
                }
            }
        }
    }
}
