import QtQuick
import QtQuick.Effects
import M3E

// Material 3 Expressive floating toolbar: a raised pill holding a row of controls.
Item {
    id: bar
    property Scheme cs: Theme.scheme
    property color color: cs.surfaceContainerHigh
    default property alias content: row.data
    property alias spacing: row.spacing
    implicitWidth: row.implicitWidth + 16
    implicitHeight: 64

    RectangularShadow { anchors.fill: bg; radius: bg.radius; offset.y: 6; blur: 22; color: Qt.rgba(0, 0, 0, .22) }
    RectangularShadow { anchors.fill: bg; radius: bg.radius; offset.y: 2; blur: 6; color: Qt.rgba(0, 0, 0, .14) }
    Rectangle {
        id: bg
        anchors.fill: parent
        radius: height / 2
        color: bar.color
    }
    Row {
        id: row
        anchors.centerIn: parent
        spacing: 4
    }
}
