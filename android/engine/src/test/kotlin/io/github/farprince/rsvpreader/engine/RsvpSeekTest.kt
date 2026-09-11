package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * [RsvpEngine.setDocument] and the document-navigation seek/chapter API added
 * for the v0.1.4 port: [RsvpEngine.seekToWord], [RsvpEngine.seekToChapter],
 * [RsvpEngine.seekToCharOffset], [RsvpEngine.currentChapter], and
 * [RsvpEngine.currentCharOffset]. Ports `kde/tests/RsvpSeekTest.cpp`.
 */
class RsvpSeekTest {

    // 10 short paragraphs of 5 words each -- easy landmarks by word index.
    private val text = (0 until 10).joinToString("\n\n") { p ->
        (0 until 5).joinToString(" ") { w -> "p${p}w$w" }
    }

    private fun engine(chunkSize: Int = 1, chapters: List<Chapter> = emptyList()): RsvpEngine {
        val settings = RsvpSettings(chunkSize = chunkSize)
        val e = RsvpEngine(RsvpTokenizer.tokenize(text, settings))
        e.setDocument(text, chapters)
        return e
    }

    @Test
    fun `seekToWord lands on the chunk containing that word, chunk size 1`() {
        val e = engine(chunkSize = 1)
        e.seekToWord(17) // word 17 -> chunk index 17 one-word-per-chunk
        assertEquals(17, e.currentIndex)
        assertEquals("p3w2", e.currentChunk?.displayText) // word 17 = paragraph 3, word 2
    }

    @Test
    fun `seekToWord lands on the chunk containing that word, chunk size 3`() {
        // A single paragraph (chunking restarts at each paragraph, so a multi-
        // paragraph text would leave remainder chunks) of 30 words, chunked by 3:
        // [0-2][3-5][6-8][9-11][12-14][15-17]... -- word 17 is in chunk index 5.
        val flatText = (0 until 30).joinToString(" ") { "w$it" }
        val e = RsvpEngine(RsvpTokenizer.tokenize(flatText, RsvpSettings(chunkSize = 3)))
        e.setDocument(flatText)
        e.seekToWord(17)
        assertEquals(5, e.currentIndex)
        assertTrue(17 in e.currentChunk!!.sourceWordRange)
    }

    @Test
    fun `seekToWord clamps out-of-range indices`() {
        val e = engine(chunkSize = 1)
        e.seekToWord(-5)
        assertEquals(0, e.currentIndex)
        e.seekToWord(100_000)
        assertEquals(e.size - 1, e.currentIndex)
    }

    @Test
    fun `currentChapter tracks the current chunk across advance`() {
        val chapters = listOf(Chapter("Ch1", 0), Chapter("Ch2", 20), Chapter("Ch3", 40))
        val e = engine(chunkSize = 1, chapters = chapters)
        assertEquals(0, e.currentChapter)
        e.seekToWord(20)
        assertEquals(1, e.currentChapter)
        e.seekToWord(39)
        assertEquals(1, e.currentChapter)
        e.seekToWord(41)
        assertEquals(2, e.currentChapter)
    }

    @Test
    fun `seekToChapter jumps to the chapter's start word`() {
        val chapters = listOf(Chapter("Ch1", 0), Chapter("Ch2", 20), Chapter("Ch3", 40))
        val e = engine(chunkSize = 1, chapters = chapters)
        e.seekToChapter(2)
        assertEquals(40, e.currentIndex) // chunkSize 1 -> chunk index == word index
        e.seekToChapter(-1) // out of range: ignored
        assertEquals(40, e.currentIndex)
        e.seekToChapter(99)
        assertEquals(40, e.currentIndex)
    }

    @Test
    fun `currentChapter is -1 with no table of contents`() {
        val e = engine(chunkSize = 1)
        assertEquals(-1, e.currentChapter)
    }

    @Test
    fun `seekToCharOffset at an exact word boundary lands on that word`() {
        val e = engine(chunkSize = 1)
        val boundary = text.indexOf("p1w0") // start of paragraph 1's first word
        e.seekToCharOffset(boundary)
        assertEquals("p1w0", e.currentChunk?.displayText)
    }

    @Test
    fun `seekToCharOffset mid-word rounds forward to the next word`() {
        val e = engine(chunkSize = 1)
        val mid = text.indexOf("p1w0") + 2 // inside "p1w0", not at its start
        e.seekToCharOffset(mid)
        // mid-word counts as "past" that word's start, landing on the next one.
        assertEquals("p1w1", e.currentChunk?.displayText)
    }

    @Test
    fun `currentCharOffset round trips seekToCharOffset at word boundaries`() {
        val e = engine(chunkSize = 1)
        val boundary = text.indexOf("p2w3")
        e.seekToCharOffset(boundary)
        assertEquals(boundary, e.currentCharOffset)
    }

    @Test
    fun `setDocument leaves sourceText and chapters available for the engine`() {
        val e = engine(chunkSize = 1, chapters = listOf(Chapter("Only", 0)))
        assertEquals(text, e.sourceText)
        assertEquals(listOf(Chapter("Only", 0)), e.chapters)
    }
}
