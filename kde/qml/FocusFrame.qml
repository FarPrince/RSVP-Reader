import QtQuick
import M3E

/*
 * Spritz/Reedy-style reading guides drawn behind the flashed word: a rule above and below the word and a rounded
 * tick at the pivot column on each, in the scheme's primary. Optionally a thin progress bar under the lower rule
 * (the Settings preview uses it; the reader has its own wavy progress bar). Purely decorative -- no input handling,
 * so taps fall through to the play/pause area beneath it.
 */
Item {
    id: root

    // x of the pivot column, in this item's coordinates.
    property real pivotX: width * 0.35
    // y of the word's vertical centre, in this item's coordinates.
    property real wordCenterY: height / 2
    // intrinsic height of the flashed word; the rules sit just outside it.
    property real wordHeight: 48
    property bool showProgress: false
    // playback fraction 0..1 for the progress bar.
    property real progress: 0
    property color lineColor: Theme.scheme.outlineVariant
    property color accentColor: Theme.scheme.primary

    readonly property real _gap: wordHeight + 28
    readonly property real _topY: wordCenterY - _gap / 2
    readonly property real _bottomY: wordCenterY + _gap / 2

    Rectangle { x: 0; width: parent.width; y: root._topY; height: 2; radius: 1; color: root.lineColor }
    Rectangle { x: 0; width: parent.width; y: root._bottomY - 2; height: 2; radius: 1; color: root.lineColor }

    // Pivot ticks: short rounded stubs pointing inward from each rule, leaving the word itself clear.
    Rectangle {
        x: root.pivotX - width / 2
        y: root._topY
        width: 4
        height: 14
        radius: 2
        color: root.accentColor
    }
    Rectangle {
        x: root.pivotX - width / 2
        y: root._bottomY - height
        width: 4
        height: 14
        radius: 2
        color: root.accentColor
    }

    Item {
        visible: root.showProgress
        x: 0
        y: root._bottomY + 16
        width: parent.width
        height: 4
        Rectangle {
            width: Math.max(0, parent.width * Math.max(0, Math.min(1, root.progress)) - 3)
            height: parent.height
            radius: 2
            color: root.accentColor
        }
        Rectangle {
            x: parent.width * Math.max(0, Math.min(1, root.progress)) + 3
            width: Math.max(0, parent.width - x)
            height: parent.height
            radius: 2
            color: Qt.rgba(root.accentColor.r, root.accentColor.g, root.accentColor.b, 0.24)
        }
    }
}
