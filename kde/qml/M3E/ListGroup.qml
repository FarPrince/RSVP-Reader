import QtQuick
import M3E

// A Material 3 Expressive list section: a title, then rows joined 2 px apart, the outer corners large and the inner
// ones small. Put ListRow items inside; the group tells each whether it is the first or last visible one.
Column {
    id: g
    property Scheme cs: Theme.scheme
    property string title: ""
    default property alias rows: body.data
    spacing: 8

    Text {
        visible: g.title !== ""
        leftPadding: 16
        text: g.title
        color: g.cs.primary
        font.pixelSize: Theme.titleSmall
        font.weight: Font.Bold
    }
    Column {
        id: body
        width: parent.width
        spacing: 2
        onChildrenChanged: g.relayout()
    }
    function relayout() {
        const shown = []
        for (let i = 0; i < body.children.length; i++) {
            const c = body.children[i]
            if (c.isListRow === undefined) continue
            if (!c.__watched) { c.visibleChanged.connect(g.relayout); c.__watched = true }
            if (c.visible) shown.push(c)
        }
        for (let j = 0; j < shown.length; j++) {
            shown[j].first = j === 0
            shown[j].last = j === shown.length - 1
        }
    }
    Component.onCompleted: relayout()
}
