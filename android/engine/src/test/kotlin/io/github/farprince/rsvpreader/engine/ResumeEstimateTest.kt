package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * [estimateResume] must report exactly what the reader shows after
 * MainViewModel.openSession resumes the same row -- the library used to
 * approximate `words / WPM`, ignoring every pause, and drifted from it.
 */
class ResumeEstimateTest {

    private val text = "Hello, world. This is a longer sentence with punctuation!\n\n" +
        "A second paragraph follows; extraordinarily verbose vocabulary appears here."

    /** What the reader computes: tokenize, setDocument, seekToSavedPosition. */
    private fun readerEngine(session: ReadingSession, settings: RsvpSettings): RsvpEngine =
        RsvpEngine(RsvpTokenizer.tokenize(session.text, settings)).also {
            it.setDocument(session.text)
            it.seekToSavedPosition(session)
        }

    private fun session(lastChunkIndex: Int = 0, lastCharOffset: Int = -1, firstChapterStartWord: Int = 0) =
        ReadingSession(
            title = "t",
            text = text,
            createdAtEpochMillis = 0,
            lastChunkIndex = lastChunkIndex,
            lastCharOffset = lastCharOffset,
            firstChapterStartWord = firstChapterStartWord,
        )

    private fun assertMatchesReader(session: ReadingSession, settings: RsvpSettings) {
        val engine = readerEngine(session, settings)
        val estimate = estimateResume(session, settings)
        assertEquals(engine.remainingMillis(), estimate.remainingMillis)
        assertEquals(engine.wordsRemaining, estimate.wordsRemaining)
        assertEquals(engine.totalWords, estimate.totalWords)
    }

    @Test
    fun `unread session matches the reader, including pauses`() {
        val settings = RsvpSettings(wordsPerMinute = 300)
        val estimate = estimateResume(session(), settings)
        assertMatchesReader(session(), settings)
        assertEquals(estimate.totalWords, estimate.wordsRemaining)
        assertEquals(100, estimate.percentLeft)
        // Punctuation/paragraph/long-word pauses make this strictly longer than words/WPM.
        assertTrue(estimate.remainingMillis > estimate.wordsRemaining * 60_000L / 300)
    }

    @Test
    fun `resumes from the saved char offset, independent of chunk size`() {
        val offset = text.indexOf("second")
        for (chunkSize in 1..4) {
            val s = session(lastChunkIndex = 5, lastCharOffset = offset)
            val settings = RsvpSettings(chunkSize = chunkSize)
            assertMatchesReader(s, settings)
            // Resumes at the chunk *containing* "second" -- "A second" from chunk size 2 up.
            assertEquals(if (chunkSize == 1) 8 else 9, estimateResume(s, settings).wordsRemaining)
        }
    }

    @Test
    fun `legacy rows without a char offset fall back to the chunk index`() {
        val s = session(lastChunkIndex = 3, lastCharOffset = -1)
        val settings = RsvpSettings(chunkSize = 2)
        assertMatchesReader(s, settings)
    }

    @Test
    fun `never-read rows start at the first chapter`() {
        val s = session(firstChapterStartWord = 9)
        assertMatchesReader(s, RsvpSettings())
        assertEquals(9, estimateResume(s, RsvpSettings()).wordsRemaining) // "A second ... here."
    }
}
