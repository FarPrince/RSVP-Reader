#pragma once

#include <QString>
#include <QtGlobal>

/**
 * Material 3 Expressive colour schemes from one seed colour, the way
 * material-3-expressive-qt's tools/scheme-gen builds them: primary roles from
 * the Vibrant variant, secondary/tertiary from Expressive, and the neutrals
 * (surfaces, outline, error) from TonalSpot. Uses the vendored
 * material-color-utilities C++ code (src/third_party/mcu).
 */
// 0xAARRGGBB (QRgb's layout, without pulling in Qt Gui).
using Argb32 = quint32;

namespace M3Scheme {

/** The scheme as JSON with Material's role names (`primary`, `onPrimary`, ...,
 *  `surfaceContainerHighest`), each value `#ffrrggbb` -- the format
 *  qml/M3E/Scheme.qml parses. `black` is the OLED variant of the dark scheme:
 *  every surface shifts one step darker and `surface` /
 *  `surfaceContainerLowest` become pure black. */
QString json(Argb32 seed, bool dark, bool black = false);

/** Just one role, as 0xAARRGGBB (for tests and C++ callers). */
Argb32 role(Argb32 seed, bool dark, bool black, const QString &name);

} // namespace M3Scheme
