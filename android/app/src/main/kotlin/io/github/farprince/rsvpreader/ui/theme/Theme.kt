package io.github.farprince.rsvpreader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.farprince.rsvpreader.engine.AppTheme

private val SeedPrimary = Color(0xFFF2A93B)

private val LightColors = lightColorScheme(primary = SeedPrimary)
private val DarkColors = darkColorScheme(primary = SeedPrimary)

/**
 * App-wide Material 3 theme. Falls back to a static seeded palette pre-Android
 * 12 (no dynamic/Material You color), and otherwise follows the device
 * wallpaper-derived dynamic color scheme.
 *
 * Uses the stable [MaterialTheme]. Material 3 Expressive
 * (`MaterialExpressiveTheme`) is still `internal` in the stable material3
 * (1.4.0) — switch this back once Expressive graduates out of alpha.
 */
@Composable
fun RsvpReaderTheme(
    appTheme: AppTheme = AppTheme.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        useDarkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
