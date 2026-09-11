package io.github.farprince.rsvpreader.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.farprince.rsvpreader.R

/**
 * A small curated set of bundled, OFL-licensed reading typefaces (see
 * `app/src/main/res/font/` and `app/src/main/assets/licenses/` for the license
 * texts), keyed by [io.github.farprince.rsvpreader.engine.RsvpSettings.readerTypeface].
 * An empty key means "use the generic [io.github.farprince.rsvpreader.engine.ReaderFontFamily] instead"
 * -- resolved by the caller, not here.
 */
object BundledReaderFonts {
    const val ATKINSON_HYPERLEGIBLE = "atkinson_hyperlegible"
    const val LITERATA = "literata"
    const val LEXEND = "lexend"

    val ALL = listOf(ATKINSON_HYPERLEGIBLE, LITERATA, LEXEND)

    fun displayName(key: String): String = when (key) {
        ATKINSON_HYPERLEGIBLE -> "Atkinson Hyperlegible"
        LITERATA -> "Literata"
        LEXEND -> "Lexend"
        else -> key
    }

    /** Null when [key] isn't one of [ALL] (including the empty "use the generic family" key). */
    fun fontFamilyFor(key: String): FontFamily? = when (key) {
        ATKINSON_HYPERLEGIBLE -> FontFamily(
            Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
            Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
        )
        LITERATA -> FontFamily(
            Font(R.font.literata_regular, FontWeight.Normal),
            Font(R.font.literata_bold, FontWeight.Bold),
        )
        LEXEND -> FontFamily(
            Font(R.font.lexend_regular, FontWeight.Normal),
            Font(R.font.lexend_bold, FontWeight.Bold),
        )
        else -> null
    }
}
