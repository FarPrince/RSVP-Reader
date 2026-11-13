# M3E (adapted)

Material 3 Expressive components for Qt Quick, copied from
https://github.com/FarPrince/material-3-expressive-qt (`M3E/`, commit
520a8270, 2026-11-11) and extended for RSVP Reader.

Changes from the guideline copy:

- `Theme.qml`: durations scale with `motionScale` (bound to KDE's
  AnimationDurationFactor), extra type sizes, and the icon font is bundled
  (`fonts/MaterialIconsRound-Regular.otf`, Apache-2.0, from
  google/material-design-icons; see `fonts/LICENSE-MaterialIcons`).
- `Icons.qml`: the code points this app uses.
- Hard-coded durations in PillButton, IconButton, WavySlider and FadeThrough go
  through `Theme.ms()`.
- New components the guideline doesn't have: `Chip`, `Snackbar`, `NavRail`,
  `FloatingToolbar`, `ListGroup` / `ListRow` (connected list sections),
  `MDialog`, `MTextField`, `MScrollBar`, `MMenu` (popup menu, keyboard
  navigable).
- `Card.qml`: its click area sits *under* the content, so buttons on a card
  get their own clicks (in the guideline copy the card's MouseArea covered
  them); adds `contextRequested(x, y)` (right click / long press) and
  `clickModifiers`.
- `MSlider.qml`: ignores the mouse wheel, so it never steals page scrolling.
- `PillButton.qml`: `kind: "error"` for destructive actions.
- `WheelScroll.qml` is copied unchanged. Every scrolling view (library, settings,
  contents panel, page view, font picker) has one, with `reducedMotion` on
  when the animation speed is 0.
