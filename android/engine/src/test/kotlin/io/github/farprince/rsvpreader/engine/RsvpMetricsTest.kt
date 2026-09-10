package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Covers the reader-display metrics added in the v0.1.4 port: [RsvpEngine.wordsRemaining], [RsvpEngine.totalWords], [RsvpEngine.trailingContext]. */
class RsvpMetricsTest {

    private fun engineFor(text: String, settings: RsvpSettings = RsvpSettings()): RsvpEngine =
        RsvpEngine(RsvpTokenizer.tokenize(text, settings))

    @Test
    fun `trailingContext previews the upcoming words and stops at the next sentence end`() {
        val engine = engineFor("alpha beta gamma delta. epsilon zeta")
        // current chunk "alpha" does not end a sentence -> preview runs up to and
        // including the chunk that does ("delta.").
        assertEquals("beta gamma delta.", engine.trailingContext())
    }

    @Test
    fun `trailingContext is empty when the current chunk itself ends a sentence`() {
        val engine = engineFor("one two three. four five")
        engine.seekTo(2) // "three."
        assertTrue(engine.currentChunk!!.isSentenceEnd)
        assertEquals("", engine.trailingContext())
    }

    @Test
    fun `trailingContext is empty at the end of the document`() {
        val engine = engineFor("only a few words here")
        engine.seekTo(4) // last chunk, "here"
        assertEquals("", engine.trailingContext())
    }

    @Test
    fun `trailingContext honours the max-chars cap`() {
        val engine = engineFor((1..60).joinToString(" ") { "abcd" }) // 5 chars each incl. space, no punctuation
        val context = engine.trailingContext(maxChars = 90)
        assertTrue(context.length >= 90) { "expected the cap to be reached, got ${context.length}" }
        assertTrue(context.length < 100) { "expected at most one word of overshoot, got ${context.length}" }
    }

    @Test
    fun `wordsRemaining starts at the whole document and decreases monotonically to zero`() {
        val engine = engineFor("a b c d e f g h i j") // 10 one-word chunks
        assertEquals(10, engine.wordsRemaining)

        engine.play()
        var previous = engine.wordsRemaining
        val seen = mutableListOf(previous)
        repeat(12) {
            engine.advance()
            val now = engine.wordsRemaining
            assertTrue(now <= previous) { "wordsRemaining rose from $previous to $now" }
            previous = now
            seen += now
        }
        assertTrue(engine.isFinished)
        assertEquals(0, engine.wordsRemaining)
        assertEquals(0, seen.last())
    }

    @Test
    fun `wordsRemaining counts every source word across multi-word chunks`() {
        val engine = engineFor("one two three four five", RsvpSettings(chunkSize = 3))
        assertEquals(5, engine.wordsRemaining)
        engine.seekTo(1) // second chunk covers words 3..4
        assertEquals(2, engine.wordsRemaining)
    }

    @Test
    fun `totalWords equals the whitespace word count of the source, regardless of chunk size`() {
        assertEquals(5, engineFor("one two three four five", RsvpSettings(chunkSize = 1)).totalWords)
        assertEquals(5, engineFor("one two three four five", RsvpSettings(chunkSize = 3)).totalWords)
        assertEquals(0, RsvpEngine(emptyList()).totalWords)
    }
}
