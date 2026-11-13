package io.github.farprince.rsvpreader.engine

/** User-tunable RSVP playback settings, equivalent to Reedy's speed/appearance options. */
data class RsvpSettings(
    val wordsPerMinute: Int = 300,
    val chunkSize: Int = 1,
    val sentenceEndPauseMultiplier: Double = 2.5,
    val commaPauseMultiplier: Double = 1.5,
    val paragraphPauseMultiplier: Double = 3.0,
    val longWordThreshold: Int = 7,
    val longWordExtraMillisPerChar: Double = 15.0,
    val theme: AppTheme = AppTheme.SYSTEM,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SANS_SERIF,
    val fontSizeSp: Int = 42,
    val highlightOrp: Boolean = true,
    /** Pin (and highlight) the word's first letter at the fixed column instead of its ORP pivot letter. */
    val anchorFirstLetter: Boolean = false,
    /** Horizontal position of the fixed pivot column, as a fraction of the reader band width. */
    val pivotFraction: Double = 0.35,
    /** Vertical shift of the reader band, as a fraction of its height (negative = up). */
    val readerOffsetFraction: Double = 0.0,
    /** Seed color for the app's Material theme, as 0xAARRGGBB. 0 means "follow Material You / dynamic". */
    val accentArgb: Long = 0L,
    /** Key of a bundled reader typeface (see `res/font` on the app side), or "" to use [fontFamily] instead. */
    val readerTypeface: String = "",
    /** Android: speak the text aloud (text-to-speech) while the words flash, in step with the voice. */
    val readAloud: Boolean = false,
) {
    init {
        require(wordsPerMinute in 60..1500) { "wordsPerMinute out of range: $wordsPerMinute" }
        require(chunkSize in 1..6) { "chunkSize out of range: $chunkSize" }
        require(fontSizeSp in 16..96) { "fontSizeSp out of range: $fontSizeSp" }
        require(pivotFraction in 0.1..0.6) { "pivotFraction out of range: $pivotFraction" }
        require(readerOffsetFraction in -0.4..0.4) { "readerOffsetFraction out of range: $readerOffsetFraction" }
    }

    /** Base per-word delay implied by [wordsPerMinute], before punctuation/length adjustments. */
    val baseDelayMillisPerWord: Double get() = 60_000.0 / wordsPerMinute
}

enum class AppTheme { LIGHT, DARK, SYSTEM, BLACK }

enum class ReaderFontFamily { SANS_SERIF, SERIF, MONOSPACE }
