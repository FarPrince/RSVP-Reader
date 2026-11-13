import QtQuick
import QtQuick.Controls.Basic
import M3E

// A bare text field for M3E surfaces: no frame of its own (the pill around it is the field), scheme colours.
TextField {
    id: f
    property Scheme cs: Theme.scheme
    background: null
    color: cs.fgSurface
    placeholderTextColor: cs.fgSurfaceVariant
    selectionColor: cs.primary
    selectedTextColor: cs.fgPrimary
    font.pixelSize: Theme.bodyLarge
    leftPadding: 0
    rightPadding: 0
    verticalAlignment: TextInput.AlignVCenter
}
