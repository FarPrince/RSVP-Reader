package io.github.farprince.rsvpreader.engine

/**
 * What the reader's footer will show the moment [ReadingSession] is reopened:
 * the same [RsvpEngine.remainingMillis] / [RsvpEngine.wordsRemaining] it
 * computes, so a library row and the reader can't disagree.
 */
data class ResumeEstimate(
    val remainingMillis: Long,
    val wordsRemaining: Int,
    val totalWords: Int,
) {
    /** Whole percent of the document still unread, 0 for an empty one. */
    val percentLeft: Int
        get() = if (totalWords > 0) Math.round(100.0 * wordsRemaining / totalWords).toInt() else 0
}

/**
 * Moves to where reopening [session] resumes: its saved char offset
 * (chunk-size-independent), else its legacy chunk index for rows saved before
 * that existed (-1), else -- never read yet -- the first real chapter.
 * [chunks] and [RsvpEngine.sourceText] must already be [session]'s.
 */
fun RsvpEngine.seekToSavedPosition(session: ReadingSession) {
    if (session.lastChunkIndex > 0) {
        if (session.lastCharOffset >= 0) {
            seekToCharOffset(session.lastCharOffset)
        } else {
            seekTo(session.lastChunkIndex)
        }
    } else {
        seekToWord(session.firstChapterStartWord)
    }
}

/**
 * Re-tokenizes [session] under [settings] and resumes it exactly as the reader
 * would, so the estimate includes every punctuation, paragraph and long-word
 * pause rather than a flat `words / WPM`. Tokenizes the whole text -- call off
 * the main thread.
 */
fun estimateResume(session: ReadingSession, settings: RsvpSettings): ResumeEstimate {
    val engine = RsvpEngine(RsvpTokenizer.tokenize(session.text, settings))
    engine.setDocument(session.text)
    engine.seekToSavedPosition(session)
    return ResumeEstimate(engine.remainingMillis(), engine.wordsRemaining, engine.totalWords)
}
