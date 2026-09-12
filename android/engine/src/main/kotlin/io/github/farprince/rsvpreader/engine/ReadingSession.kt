package io.github.farprince.rsvpreader.engine

/**
 * A saved (or in-progress) piece of text in the reading library/history.
 * Platform layers persist this (Room on Android, SQLite via QtSql on KDE).
 */
data class ReadingSession(
    val id: Long = 0,
    val title: String,
    val sourceUrl: String? = null,
    val text: String,
    val createdAtEpochMillis: Long,
    val lastChunkIndex: Int = 0,
    /** [chaptersToJson] of the document's EPUB table of contents; "" when it has none. */
    val chaptersJson: String = "",
    /** Global word index where real reading starts (skips EPUB front matter). */
    val firstChapterStartWord: Int = 0,
    /** RsvpEngine.currentCharOffset at the last save -- chunk-size-independent,
     *  unlike lastChunkIndex, so changing "word(s) per flash" between sessions
     *  can't land a resume on the wrong chunk. -1 = not yet saved with a char
     *  offset (a row from before this field existed). */
    val lastCharOffset: Int = -1,
) {
    val wordCount: Int
        get() = text.trim().let { if (it.isEmpty()) 0 else it.split(Regex("\\s+")).size }
}
