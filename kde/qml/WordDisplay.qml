import QtQuick
import org.kde.kirigami as Kirigami

// The single flashed word/chunk, with its ORP pivot letter highlighted.
Item {
    id: root

    property string text: ""
    property int orpIndex: 0
    property bool highlightOrp: true
    property string fontFamily: "sans"
    property int fontSizePx: 42

    implicitWidth: label.implicitWidth
    implicitHeight: label.implicitHeight

    readonly property string _resolvedFontFamily: {
        if (fontFamily === "serif") return "serif";
        if (fontFamily === "monospace") return "monospace";
        return "sans-serif";
    }

    function _markup() {
        if (root.text.length === 0) {
            return "";
        }
        if (!root.highlightOrp) {
            return root.text;
        }
        const clampedIndex = Math.max(0, Math.min(root.orpIndex, root.text.length - 1));
        const before = root.text.substring(0, clampedIndex);
        const pivot = root.text.charAt(clampedIndex);
        const after = root.text.substring(clampedIndex + 1);
        return before + "<font color=\"" + Kirigami.Theme.highlightColor + "\"><b>" + pivot + "</b></font>" + after;
    }

    Text {
        id: label
        anchors.centerIn: parent
        text: root._markup()
        textFormat: Text.RichText
        font.family: root._resolvedFontFamily
        font.pixelSize: root.fontSizePx
        color: Kirigami.Theme.textColor
        horizontalAlignment: Text.AlignHCenter
    }
}
