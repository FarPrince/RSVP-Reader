package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * [RsvpEngine.skipToNextSentence]/[skipToPreviousSentence]/[skipToNextParagraph]/
 * [skipToPreviousParagraph] -- the reader's arrow-button skip actions (short tap:
 * sentence, long press: paragraph), replacing single-chunk stepping for skimming.
 */
class RsvpSkipTest {

    // Two paragraphs, four sentences: "The" "cat." | "It" "ran."(¶) | "Then" "it" "jumped." | "Wow!"(¶)
    private val chunks = listOf(
        RsvpChunk("The", 0, 100, isParagraphEnd = false, sourceWordRange = 0..0, isSentenceEnd = false),
        RsvpChunk("cat.", 0, 100, isParagraphEnd = false, sourceWordRange = 1..1, isSentenceEnd = true),
        RsvpChunk("It", 0, 100, isParagraphEnd = false, sourceWordRange = 2..2, isSentenceEnd = false),
        RsvpChunk("ran.", 0, 100, isParagraphEnd = true, sourceWordRange = 3..3, isSentenceEnd = true),
        RsvpChunk("Then", 0, 100, isParagraphEnd = false, sourceWordRange = 4..4, isSentenceEnd = false),
        RsvpChunk("it", 0, 100, isParagraphEnd = false, sourceWordRange = 5..5, isSentenceEnd = false),
        RsvpChunk("jumped.", 0, 100, isParagraphEnd = false, sourceWordRange = 6..6, isSentenceEnd = true),
        RsvpChunk("Wow!", 0, 100, isParagraphEnd = true, sourceWordRange = 7..7, isSentenceEnd = true),
    )

    @Test
    fun `skipToNextSentence jumps to the start of the next sentence`() {
        val engine = RsvpEngine(chunks)
        engine.skipToNextSentence()
        assertEquals(2, engine.currentIndex) // "It"
        engine.skipToNextSentence()
        assertEquals(4, engine.currentIndex) // "Then"
    }

    @Test
    fun `skipToNextSentence at the last sentence stays put`() {
        val engine = RsvpEngine(chunks)
        engine.seekTo(7)
        engine.skipToNextSentence()
        assertEquals(7, engine.currentIndex)
    }

    @Test
    fun `skipToPreviousSentence goes to the current sentence's start, then the previous one's`() {
        val engine = RsvpEngine(chunks)
        engine.seekTo(5) // mid "Then it jumped."
        engine.skipToPreviousSentence()
        assertEquals(4, engine.currentIndex) // start of the current sentence
        engine.skipToPreviousSentence()
        assertEquals(2, engine.currentIndex) // already at the start -> previous sentence
    }

    @Test
    fun `skipToPreviousSentence at the very first sentence stays put`() {
        val engine = RsvpEngine(chunks)
        engine.skipToPreviousSentence()
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `skipToNextParagraph and skipToPreviousParagraph move by paragraph boundaries`() {
        val engine = RsvpEngine(chunks)
        engine.skipToNextParagraph()
        assertEquals(4, engine.currentIndex) // start of paragraph 2
        engine.seekTo(6)
        engine.skipToPreviousParagraph()
        assertEquals(4, engine.currentIndex) // start of the current paragraph
        engine.skipToPreviousParagraph()
        assertEquals(0, engine.currentIndex) // already at the start -> previous paragraph
    }

    @Test
    fun `skip methods on an empty engine are a no-op`() {
        val engine = RsvpEngine(emptyList())
        engine.skipToNextSentence()
        engine.skipToPreviousSentence()
        engine.skipToNextParagraph()
        engine.skipToPreviousParagraph()
        assertEquals(0, engine.currentIndex)
    }
}
