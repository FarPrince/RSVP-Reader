import QtQuick
import QtQuick.Layouts
import M3E

// One row of a ListGroup: a leading icon, a title and an optional supporting line, and whatever trailing control
// you put inside (a switch, a value). [below] holds a full-width control under the text (a slider, a button group).
// With [clickable] the whole row is a button.
Rectangle {
    id: r
    property Scheme cs: Theme.scheme
    readonly property bool isListRow: true
    property bool first: true
    property bool last: true
    property var __watched: false
    property string icon: ""
    property string title: ""
    property string subtitle: ""
    property bool clickable: false
    default property alias trailing: trail.data
    property alias below: under.data
    signal clicked()
    width: parent ? parent.width : 300
    implicitHeight: Math.max(64, col.implicitHeight + 24)
    height: implicitHeight
    color: cs.surfaceContainer
    topLeftRadius: first ? Theme.lgPlus : Theme.xs
    topRightRadius: topLeftRadius
    bottomLeftRadius: last ? Theme.lgPlus : Theme.xs
    bottomRightRadius: bottomLeftRadius
    Accessible.role: clickable ? Accessible.Button : Accessible.Grouping
    Accessible.name: title

    Rectangle {
        anchors.fill: parent
        topLeftRadius: r.topLeftRadius; topRightRadius: r.topRightRadius
        bottomLeftRadius: r.bottomLeftRadius; bottomRightRadius: r.bottomRightRadius
        color: r.cs.fgSurface
        opacity: !r.clickable ? 0 : area.pressed ? 0.12 : area.containsMouse ? 0.08 : 0
        Behavior on opacity { NumberAnimation { duration: Theme.fastEffects } }
    }
    MouseArea {
        id: area
        anchors.fill: parent
        enabled: r.clickable
        hoverEnabled: true
        cursorShape: r.clickable ? Qt.PointingHandCursor : Qt.ArrowCursor
        onClicked: r.clicked()
    }
    ColumnLayout {
        id: col
        anchors.left: parent.left
        anchors.right: parent.right
        anchors.verticalCenter: parent.verticalCenter
        anchors.leftMargin: 16
        anchors.rightMargin: 16
        spacing: 10
        RowLayout {
            Layout.fillWidth: true
            spacing: 16
            Icon {
                visible: r.icon !== ""
                icon: r.icon
                color: r.cs.fgSurfaceVariant
                Layout.alignment: Qt.AlignVCenter
            }
            ColumnLayout {
                Layout.fillWidth: true
                spacing: 2
                Text {
                    Layout.fillWidth: true
                    text: r.title
                    color: r.cs.fgSurface
                    font.pixelSize: Theme.bodyLarge
                    font.weight: Font.Medium
                    elide: Text.ElideRight
                }
                Text {
                    Layout.fillWidth: true
                    visible: r.subtitle !== ""
                    text: r.subtitle
                    color: r.cs.fgSurfaceVariant
                    font.pixelSize: Theme.body
                    wrapMode: Text.Wrap
                }
            }
            Row {
                id: trail
                Layout.alignment: Qt.AlignVCenter
                spacing: 8
            }
        }
        Item {
            id: under
            Layout.fillWidth: true
            Layout.leftMargin: r.icon !== "" ? 40 : 0
            visible: children.length > 0
            implicitHeight: childrenRect.height
        }
    }
}
