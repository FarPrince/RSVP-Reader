import QtQuick
import QtQuick.Controls.Basic
import M3E

// A thin, rounded scroll bar that widens under the pointer.
ScrollBar {
    id: b
    property Scheme cs: Theme.scheme
    padding: 2
    contentItem: Rectangle {
        implicitWidth: b.hovered || b.pressed ? 8 : 4
        implicitHeight: implicitWidth
        radius: width / 2
        color: b.pressed ? b.cs.fgSurfaceVariant : b.cs.outline
        opacity: b.policy === ScrollBar.AlwaysOn || b.active || b.hovered ? 0.9 : 0
        Behavior on opacity { NumberAnimation { duration: Theme.effects } }
        Behavior on implicitWidth { NumberAnimation { duration: Theme.fastEffects } }
    }
    background: null
}
