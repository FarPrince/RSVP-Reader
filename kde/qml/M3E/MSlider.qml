import QtQuick
import M3E

// The 2024 Material slider: a thick rounded track, a narrow bar for a handle with a gap on both sides.
Item {
    id: s
    property Scheme cs: Theme.scheme
    property real from: 0
    property real to: 1
    property real value: 0
    property real stepSize: 0
    property real track: 12
    property real handleH: 28
    signal moved(real v)
    readonly property alias pressed: ma.pressed
    activeFocusOnTab: true
    Accessible.role: Accessible.Slider
    function nudge(d) {
        const step = s.stepSize > 0 ? s.stepSize : (s.to - s.from) / 20
        s.moved(Math.max(s.from, Math.min(s.to, s.value + d * step)))
    }
    Keys.onLeftPressed: nudge(-1)
    Keys.onRightPressed: nudge(1)
    Keys.onDownPressed: nudge(-1)
    Keys.onUpPressed: nudge(1)
    implicitHeight: 36
    implicitWidth: 200
    readonly property real f: to > from ? Math.max(0, Math.min(1, (value - from) / (to - from))) : 0
    readonly property real hx: 2 + f * (width - 4)
    Rectangle {
        x: 0; width: Math.max(0, s.hx - 6); height: s.track; y: (parent.height - height) / 2
        radius: height / 2; color: s.cs.primary; visible: width > 2
    }
    Rectangle {
        x: s.hx + 6; width: Math.max(0, s.width - x); height: s.track; y: (parent.height - height) / 2
        radius: height / 2; color: s.cs.secondaryContainer; visible: width > 2
    }
    Rectangle {
        x: s.hx - width / 2; width: ma.pressed ? 2 : 4; height: s.handleH; y: (parent.height - height) / 2; radius: width / 2
        color: s.cs.primary
        Behavior on width { NumberAnimation { duration: Theme.fastEffects } }
    }
    Rectangle { // keyboard focus ring around the handle
        visible: s.activeFocus
        x: s.hx - 6; width: 12; height: s.handleH + 8; y: (parent.height - height) / 2; radius: 6
        color: "transparent"; border.width: 2; border.color: s.cs.secondary
    }
    MouseArea {
        id: ma
        anchors.fill: parent
        cursorShape: Qt.PointingHandCursor
        preventStealing: true
        function at(x) {
            let v = s.from + Math.max(0, Math.min(1, x / s.width)) * (s.to - s.from)
            if (s.stepSize > 0) v = Math.round(v / s.stepSize) * s.stepSize
            return v
        }
        onPressed: (m) => { s.forceActiveFocus(); s.moved(at(m.x)) }
        onPositionChanged: (m) => { if (pressed) s.moved(at(m.x)) }
        // The wheel is left to the page: a slider under the pointer must not swallow scrolling (arrow keys still
        // nudge it once it has focus).
        onWheel: (w) => { w.accepted = false }
    }
}
