pragma ComponentBehavior: Bound
import QtQuick
import QtQuick.Layouts
import QtQuick.Controls.Basic
import QtQuick.Effects
import M3E

// A Material 3 menu: a raised surface-container popup of rows that grows out of where it was opened.
// items: [{ text, icon?, danger?, action }] -- a row with text "-" is a divider. openAt(item, x, y) opens it at a
// point in [item]'s coordinates; it keeps inside the window. Up/Down/Enter work, Escape closes.
Popup {
    id: m
    property Scheme cs: Theme.scheme
    property var items: []
    padding: 0
    topPadding: 8
    bottomPadding: 8
    margins: 8
    focus: true
    closePolicy: Popup.CloseOnEscape | Popup.CloseOnPressOutside
    implicitWidth: Math.max(200, Math.min(320, col.implicitWidth))
    transformOrigin: Popup.TopLeft

    function openAt(item, px, py) {
        const p = item.mapToItem(m.parent, px, py)
        m.x = p.x
        m.y = p.y
        m.open()
    }
    onOpened: {
        for (let i = 0; i < rows.count; i++) {
            const r = rows.itemAt(i)
            if (r && r.activeFocusOnTab) { r.forceActiveFocus(); break }
        }
    }

    enter: Transition {
        NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.fastEffects }
        NumberAnimation { property: "scale"; from: 0.9; to: 1; duration: Theme.fastSpatial; easing.type: Easing.OutCubic }
    }
    exit: Transition {
        NumberAnimation { property: "opacity"; to: 0; duration: Theme.fastEffects }
    }

    background: Item {
        RectangularShadow { anchors.fill: bg; radius: bg.radius; offset.y: 4; blur: 16; color: Qt.rgba(0, 0, 0, .24) }
        Rectangle { id: bg; anchors.fill: parent; radius: Theme.lg; color: m.cs.surfaceContainer }
    }

    contentItem: ColumnLayout {
        id: col
        spacing: 0
        Repeater {
            id: rows
            model: m.items
            delegate: Item {
                id: row
                required property var modelData
                required property int index
                readonly property bool divider: modelData.text === "-"
                readonly property color fg: modelData.danger ? m.cs.error : m.cs.fgSurface
                Layout.fillWidth: true
                implicitWidth: divider ? 0 : 12 + (modelData.icon ? 24 + 12 : 0) + label.implicitWidth + 24
                implicitHeight: divider ? 17 : 48
                activeFocusOnTab: !divider
                Accessible.role: divider ? Accessible.Separator : Accessible.MenuItem
                Accessible.name: divider ? "" : modelData.text
                Accessible.onPressAction: row.trigger()
                function trigger() {
                    m.close()
                    if (modelData.action) modelData.action()
                }
                function step(d) {
                    for (let i = row.index + d; i >= 0 && i < rows.count; i += d) {
                        const r = rows.itemAt(i)
                        if (r && r.activeFocusOnTab) { r.forceActiveFocus(); return }
                    }
                }
                Keys.onUpPressed: step(-1)
                Keys.onDownPressed: step(1)
                Keys.onReturnPressed: trigger()
                Keys.onEnterPressed: trigger()
                Keys.onSpacePressed: trigger()

                Rectangle {
                    visible: row.divider
                    anchors.verticalCenter: parent.verticalCenter
                    width: parent.width
                    height: 1
                    color: m.cs.outlineVariant
                }
                Rectangle {
                    visible: !row.divider
                    anchors.fill: parent
                    color: row.activeFocus ? Qt.rgba(row.fg.r, row.fg.g, row.fg.b, 0.10) : "transparent"
                    StateLayer { tint: row.fg; hovered: area.containsMouse; pressed: area.pressed }
                }
                RowLayout {
                    visible: !row.divider
                    anchors.fill: parent
                    anchors.leftMargin: 12
                    anchors.rightMargin: 24
                    spacing: 12
                    Icon {
                        visible: !!row.modelData.icon
                        icon: row.modelData.icon || ""
                        color: row.modelData.danger ? m.cs.error : m.cs.fgSurfaceVariant
                    }
                    Text {
                        id: label
                        Layout.fillWidth: true
                        text: row.divider ? "" : row.modelData.text
                        color: row.fg
                        font.pixelSize: Theme.labelLarge
                        elide: Text.ElideRight
                    }
                }
                MouseArea {
                    id: area
                    anchors.fill: parent
                    enabled: !row.divider
                    hoverEnabled: true
                    cursorShape: Qt.PointingHandCursor
                    onClicked: row.trigger()
                }
            }
        }
    }
}
