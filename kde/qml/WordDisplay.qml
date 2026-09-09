import QtQuick
import org.kde.kirigami as Kirigami

// The single flashed word/chunk, with one letter -- the ORP pivot, or the first
// letter -- held at a fixed on-screen column (pivotColumnX) so the eye never
// has to chase it. Any text that follows to the end of the sentence trails off
// dimmed to the right.
Item {
    id: root

    property string text: ""
    property int orpIndex: 0
    property bool highlightOrp: true
    // pin (and highlight) the first letter instead of the ORP pivot letter.
    property bool anchorFirstLetter: false
    // Generic family key ("sans"/"serif"/"monospace"); the fallback when no
    // specific installed family is chosen.
    property string fontFamily: "sans"
    // A specific installed family name; wins over `fontFamily` when non-empty.
    property string readerFontFamily: ""
    property int fontSizePx: 42
    // x (in this item's coordinates) where the anchored letter's centre sits.
    property real pivotColumnX: width * 0.35
    // y (in this item's coordinates) of the word's vertical centre.
    property real wordCenterY: height / 2
    // dimmed sentence remainder shown after the word.
    property string trailingText: ""
    // Colours (themed by the reader; default to the Kirigami palette).
    property color textColor: Kirigami.Theme.textColor
    property color highlightColor: Kirigami.Theme.highlightColor

    implicitWidth: label.implicitWidth
    implicitHeight: label.implicitHeight

    // Intrinsic line height of the flashed word, for callers that need to frame
    // it (e.g. FocusFrame's rules).
    readonly property real wordHeight: label.implicitHeight

    readonly property string _resolvedFontFamily: {
        if (readerFontFamily.length > 0) return readerFontFamily;
        if (fontFamily === "serif") return "serif";
        if (fontFamily === "monospace") return "monospace";
        return "sans-serif";
    }

    readonly property int _clampedIndex:
        Math.max(0, Math.min(orpIndex, Math.max(0, text.length - 1)))
    // The letter actually pinned to the column and highlighted.
    readonly property int _anchorIndex: anchorFirstLetter ? 0 : _clampedIndex

    function _markup() {
        if (root.text.length === 0) {
            return "";
        }
        if (!root.highlightOrp) {
            return root.text;
        }
        const i = root._anchorIndex;
        const before = root.text.substring(0, i);
        const pivot = root.text.charAt(i);
        const after = root.text.substring(i + 1);
        return before + "<font color=\"" + root.highlightColor + "\"><b>" + pivot + "</b></font>" + after;
    }

    // Measured on the *plain* substrings (not the RichText markup) so the
    // highlight tags can't distort the widths used to place the column.
    TextMetrics {
        id: preMetrics
        font: label.font
        text: root.text.substring(0, root._anchorIndex)
    }
    TextMetrics {
        id: pivotMetrics
        font: label.font
        text: root.text.length > 0 ? root.text.charAt(root._anchorIndex) : ""
    }

    Text {
        id: label
        // Pin the anchored glyph's centre to pivotColumnX; the word grows left
        // and right around it as chunks change.
        x: root.pivotColumnX - preMetrics.advanceWidth - pivotMetrics.advanceWidth / 2
        y: root.wordCenterY - implicitHeight / 2
        text: root._markup()
        textFormat: Text.RichText
        font.family: root._resolvedFontFamily
        font.pixelSize: root.fontSizePx
        color: root.textColor
        horizontalAlignment: Text.AlignLeft
        wrapMode: Text.NoWrap
    }

    Text {
        id: trailing
        anchors.left: label.right
        anchors.leftMargin: Kirigami.Units.smallSpacing
        anchors.baseline: label.baseline
        visible: text.length > 0
        text: root.trailingText
        font.family: root._resolvedFontFamily
        font.pixelSize: root.fontSizePx
        color: root.textColor
        opacity: 0.35
        wrapMode: Text.NoWrap
        elide: Text.ElideRight
        width: Math.max(0, root.width - x)
    }
}
