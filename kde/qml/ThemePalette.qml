pragma ComponentBehavior: Bound
import QtQuick

/*
 * The colour roles for a forced UI theme, selected by `themeName`. Used only
 * when the theme is *not* "system" -- for "system" the app leaves
 * Kirigami.Theme.inherit true and these values are ignored.
 *
 * Overrides are per colour *role*, not per colour *set*, so widgets that pin a
 * colorSet (buttons, etc.) still pull their Breeze chrome. "black" is therefore
 * a pure-black reader band with near-black window chrome, which is the intent
 * for OLED.
 */
QtObject {
    id: root

    // "light" | "dark" | "black" | (anything else -> light)
    property string themeName: "light"

    readonly property bool _dark: themeName === "dark"
    readonly property bool _black: themeName === "black"

    readonly property color backgroundColor:
        _black ? "#000000" : _dark ? "#1B1E20" : "#FCFCFC"
    readonly property color alternateBackgroundColor:
        _black ? "#0A0A0A" : _dark ? "#232629" : "#EFF0F1"
    readonly property color textColor:
        _black ? "#E0E0E0" : _dark ? "#FCFCFC" : "#232629"
    readonly property color disabledTextColor:
        _black ? "#6B6B6B" : _dark ? "#6E7173" : "#9EA1A3"
    readonly property color highlightColor:
        _black ? "#4FB8E8" : "#3DAEE9"
    readonly property color highlightedTextColor:
        _black ? "#000000" : "#FCFCFC"
    readonly property color activeTextColor: "#3DAEE9"
    readonly property color linkColor: "#2980B9"
    readonly property color visitedLinkColor: "#7F8C8D"
    readonly property color negativeTextColor: "#DA4453"
    readonly property color neutralTextColor: "#F67400"
    readonly property color positiveTextColor: "#27AE60"
}
