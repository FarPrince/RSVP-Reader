import QtQuick
import org.kde.kirigami as Kirigami

/*
 * Spritz/Reedy-style reading guides drawn behind the flashed word: a horizontal
 * rule above and below the word, a short tick at the pivot column, and a thin
 * full-width progress bar below the lower rule. Purely decorative -- no input
 * handling, so taps fall through to the play/pause MouseArea beneath it.
 */
Item {
    id: root

    // x of the pivot column, in this item's coordinates.
    property real pivotX: width * 0.35
    // y of the word's vertical centre, in this item's coordinates.
    property real wordCenterY: height / 2
    // intrinsic height of the flashed word; the rules sit just outside it.
    property real wordHeight: Kirigami.Units.gridUnit * 2
    // playback fraction 0..1 for the progress bar.
    property real progress: 0

    readonly property real _gap: wordHeight + Kirigami.Units.largeSpacing * 2
    readonly property real _topY: wordCenterY - _gap / 2
    readonly property real _bottomY: wordCenterY + _gap / 2
    // Colour with baked-in alpha -- setting `opacity` on an Item dims its
    // children too, which is what hid the old progress fill.
    readonly property color _ruleColor: Qt.rgba(Kirigami.Theme.textColor.r,
                                                Kirigami.Theme.textColor.g,
                                                Kirigami.Theme.textColor.b, 0.45)
    readonly property color _trackColor: Qt.rgba(Kirigami.Theme.textColor.r,
                                                 Kirigami.Theme.textColor.g,
                                                 Kirigami.Theme.textColor.b, 0.2)

    Rectangle {
        x: 0
        width: parent.width
        y: root._topY
        height: 1
        color: root._ruleColor
    }

    Rectangle {
        x: 0
        width: parent.width
        y: root._bottomY
        height: 1
        color: root._ruleColor
    }

    // Pivot tick: short stubs pointing inward from each rule, leaving the word
    // itself unobstructed.
    Rectangle {
        x: root.pivotX - width / 2
        y: root._topY
        width: 2
        height: Kirigami.Units.smallSpacing * 3
        color: Kirigami.Theme.highlightColor
    }
    Rectangle {
        x: root.pivotX - width / 2
        y: root._bottomY - height
        width: 2
        height: Kirigami.Units.smallSpacing * 3
        color: Kirigami.Theme.highlightColor
    }

    // Progress bar directly below the lower rule (track + fill as siblings).
    Rectangle {
        id: progressTrack
        x: 0
        width: parent.width
        y: root._bottomY + Kirigami.Units.largeSpacing
        height: 4
        radius: 2
        color: root._trackColor
    }
    Rectangle {
        x: 0
        y: progressTrack.y
        height: progressTrack.height
        radius: progressTrack.radius
        width: progressTrack.width * Math.max(0, Math.min(1, root.progress))
        color: Kirigami.Theme.highlightColor
    }
}
