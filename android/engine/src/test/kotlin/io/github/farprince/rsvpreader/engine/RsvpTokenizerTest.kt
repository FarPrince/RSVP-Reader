package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RsvpTokenizerTest {

    @Test
    fun `chunk size 1 produces one chunk per word`() {
        val chunks = RsvpTokenizer.tokenize("The quick brown fox", RsvpSettings(chunkSize = 1))
        assertEquals(4, chunks.size)
        assertEquals("The", chunks[0].displayText)
        assertEquals("fox", chunks[3].displayText)
    }

    @Test
    fun `chunk size 2 groups words in pairs and handles remainder`() {
        val chunks = RsvpTokenizer.tokenize("one two three four five", RsvpSettings(chunkSize = 2))
        assertEquals(3, chunks.size)
        assertEquals("one two", chunks[0].displayText)
        assertEquals("three four", chunks[1].displayText)
        assertEquals("five", chunks[2].displayText)
    }

    @Test
    fun `sentence ending punctuation increases delay`() {
        val settings = RsvpSettings(wordsPerMinute = 300, sentenceEndPauseMultiplier = 2.0)
        val chunks = RsvpTokenizer.tokenize("Hello there. Goodbye now", settings)
        val base = settings.baseDelayMillisPerWord
        // "there." ends a sentence -> roughly 2x base delay
        assertTrue(chunks[1].delayMillis >= (base * 1.9).toLong())
        // "Hello" has no trailing punctuation -> roughly 1x base delay
        assertTrue(chunks[0].delayMillis < (base * 1.5).toLong())
    }

    @Test
    fun `comma increases delay less than sentence end`() {
        val settings = RsvpSettings(sentenceEndPauseMultiplier = 3.0, commaPauseMultiplier = 1.5)
        val chunks = RsvpTokenizer.tokenize("wait, stop.", settings)
        assertTrue(chunks[0].delayMillis < chunks[1].delayMillis)
    }

    @Test
    fun `long words add extra delay`() {
        val settings = RsvpSettings(longWordThreshold = 4, longWordExtraMillisPerChar = 10.0)
        val chunks = RsvpTokenizer.tokenize("hi supercalifragilistic", settings)
        assertTrue(chunks[1].delayMillis > chunks[0].delayMillis)
    }

    @Test
    fun `paragraph boundary applies paragraph pause except after the last paragraph`() {
        val settings = RsvpSettings(paragraphPauseMultiplier = 5.0)
        val chunks = RsvpTokenizer.tokenize("first paragraph\n\nsecond paragraph", settings)
        // last word of paragraph 1 ("paragraph") should carry the paragraph pause
        val endOfFirstParagraph = chunks.first { it.displayText == "paragraph" && it.isParagraphEnd }
        assertTrue(endOfFirstParagraph.delayMillis > settings.baseDelayMillisPerWord.toLong() * 2)
        // last chunk of the whole text is also "isParagraphEnd" but must NOT get the multiplier (no paragraph follows)
        val lastChunk = chunks.last()
        assertTrue(lastChunk.isParagraphEnd)
        assertTrue(lastChunk.delayMillis < settings.baseDelayMillisPerWord.toLong() * 2)
    }

    @Test
    fun `blank input yields no chunks`() {
        assertEquals(0, RsvpTokenizer.tokenize("   \n\n  ", RsvpSettings()).size)
    }

    @Test
    fun `orp index follows the standard pivot heuristic by word length`() {
        assertEquals(0, RsvpTokenizer.computeOrpIndex("a"))          // len 1
        assertEquals(1, RsvpTokenizer.computeOrpIndex("cat"))        // len 3
        assertEquals(2, RsvpTokenizer.computeOrpIndex("planet"))     // len 6
        assertEquals(3, RsvpTokenizer.computeOrpIndex("wonderfully")) // len 11
        assertEquals(4, RsvpTokenizer.computeOrpIndex("characteristics")) // len 15
    }

    @Test
    fun `source word ranges are contiguous and cover every word`() {
        val chunks = RsvpTokenizer.tokenize("a b c d e", RsvpSettings(chunkSize = 2))
        assertEquals(0 until 2, chunks[0].sourceWordRange)
        assertEquals(2 until 4, chunks[1].sourceWordRange)
        assertEquals(4 until 5, chunks[2].sourceWordRange)
    }

    @Test
    fun `isSentenceEnd is set only for chunks whose last word ends in sentence punctuation`() {
        val chunks = RsvpTokenizer.tokenize("Wait here. Stop! Really? almost done", RsvpSettings(chunkSize = 1))
        assertEquals(listOf("Wait", "here.", "Stop!", "Really?", "almost", "done"), chunks.map { it.displayText })
        assertEquals(
            listOf(false, true, true, true, false, false),
            chunks.map { it.isSentenceEnd },
        )
    }

    @Test
    fun `isSentenceEnd keys off the last word of a multi-word chunk`() {
        val chunks = RsvpTokenizer.tokenize("one two. three four", RsvpSettings(chunkSize = 2))
        assertEquals(listOf("one two.", "three four"), chunks.map { it.displayText })
        assertEquals(listOf(true, false), chunks.map { it.isSentenceEnd })
    }

    @Test
    fun `multi-word chunk pivots on its first word, not the joined text`() {
        // "extraordinarily" alone would pivot at index 4; "the extraordinarily"
        // joined would pivot deep inside. First-word pivot must give index 1 ("the").
        val chunks = RsvpTokenizer.tokenize("the extraordinarily long", RsvpSettings(chunkSize = 2))
        assertEquals("the extraordinarily", chunks[0].displayText)
        assertEquals(RsvpTokenizer.computeOrpIndex("the"), chunks[0].orpIndex)
        assertEquals(1, chunks[0].orpIndex)
    }
}
