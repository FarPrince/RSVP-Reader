package io.github.farprince.rsvpreader.ui.theme

import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import io.github.farprince.rsvpreader.engine.AppTheme
import io.github.farprince.rsvpreader.findActivity

private val SeedPrimary = Color(0xFFF2A93B)

// A near-black surface, not pure white text: reduces halation on an OLED panel
// while staying legible. Mirrors kde/qml/ThemePalette.qml's "black" palette.
private val BlackSurface = Color(0xFF000000)
private val BlackOnBackground = Color(0xFFE0E0E0)

/**
 * App-wide Material 3 theme. Falls back to a seeded palette pre-Android 12 (no
 * dynamic/Material You color) or when [accentArgb] is non-zero (an explicit
 * accent always wins over dynamic color); otherwise follows the device
 * wallpaper-derived dynamic color scheme.
 *
 * Uses the stable [MaterialTheme]. Material 3 Expressive (`MaterialExpressiveTheme`,
 * the public `MotionScheme` type) is still `internal` in stable material3 (1.4.0), and
 * the 1.5.0-alpha line that exposes it needs a compose-ui/foundation version that in
 * turn needs compileSdk 37 / AGP 9.1+ — switch to `MaterialExpressiveTheme` once a
 * stable material3 release ships it against this project's toolchain. Until then,
 * [io.github.farprince.rsvpreader.ui.theme.ExpressiveMotion] hand-applies the same
 * Expressive spring constants to this app's own animations.
 */
@Composable
fun RsvpReaderTheme(
    appTheme: AppTheme = AppTheme.SYSTEM,
    accentArgb: Long = 0xFFF2A93BL,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK, AppTheme.BLACK -> true
        AppTheme.SYSTEM -> systemDark
    }
    // accentArgb == 0 means "follow Material You / dynamic"; any other value is
    // an explicit seed color that overrides dynamic color even where available.
    val seed = if (accentArgb == 0L) SeedPrimary else Color(accentArgb)

    val context = LocalContext.current
    var colorScheme = when {
        accentArgb == 0L && dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDarkTheme -> darkColorScheme(primary = seed)
        else -> lightColorScheme(primary = seed)
    }

    if (appTheme == AppTheme.BLACK) {
        colorScheme = colorScheme.toBlack()
    }

    // The Activity window's own background is a fixed white NoActionBar theme
    // (see themes.xml) -- fine as an initial cold-start color, but any Compose
    // navigation crossfade blends its outgoing/incoming screens *over* it, so a
    // white window background shows through as a flash on every dark-themed
    // transition. Keeping the window background in sync with the resolved
    // scheme removes that regardless of which of the four app themes is active.
    val activity = LocalContext.current.findActivity()
    val backgroundArgb = colorScheme.background.toArgb()
    SideEffect {
        activity?.window?.setBackgroundDrawable(ColorDrawable(backgroundArgb))
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}

private fun ColorScheme.toBlack(): ColorScheme = copy(
    background = BlackSurface,
    surface = BlackSurface,
    surfaceContainer = BlackSurface,
    surfaceContainerLow = BlackSurface,
    surfaceContainerLowest = BlackSurface,
    surfaceContainerHigh = Color(0xFF0A0A0A),
    surfaceContainerHighest = Color(0xFF0A0A0A),
    onBackground = BlackOnBackground,
    onSurface = BlackOnBackground,
)
