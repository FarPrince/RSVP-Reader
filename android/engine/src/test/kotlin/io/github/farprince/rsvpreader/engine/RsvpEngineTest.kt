package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RsvpEngineTest {

    private fun chunksOf(vararg words: String): List<RsvpChunk> =
        words.mapIndexed { i, w -> RsvpChunk(w, 0, 100L, isParagraphEnd = false, sourceWordRange = i until i + 1) }

    @Test
    fun `starts paused at the first chunk`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        assertFalse(engine.isPlaying)
        assertEquals("a", engine.currentChunk?.displayText)
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `play then advance moves forward and stops at the end`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.play()
        assertEquals("b", engine.advance()?.displayText)
        assertEquals("c", engine.advance()?.displayText)
        assertNull(engine.advance()) // past the end
        assertFalse(engine.isPlaying)
        assertTrue(engine.isFinished)
    }

    @Test
    fun `advance without play does nothing`() {
        val engine = RsvpEngine(chunksOf("a", "b"))
        engine.advance()
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `pause stops advancing`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.play()
        engine.advance()
        engine.pause()
        engine.advance()
        assertEquals("b", engine.currentChunk?.displayText)
    }

    @Test
    fun `pause after several advances leaves the position exactly where playback stopped`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c", "d", "e"))
        engine.play()
        engine.advance()
        engine.advance()
        engine.advance() // now on "d"
        engine.pause()
        assertFalse(engine.isPlaying)
        assertEquals(3, engine.currentIndex)
        assertEquals("d", engine.currentChunk?.displayText)
        // and it stays put — the lifecycle ON_STOP pause relies on this
        engine.advance()
        assertEquals(3, engine.currentIndex)
    }

    @Test
    fun `advancing past the end finishes and stops playing`() {
        val engine = RsvpEngine(chunksOf("a", "b"))
        engine.play()
        engine.advance() // "b"
        assertNull(engine.advance()) // past the end
        assertTrue(engine.isFinished)
        assertFalse(engine.isPlaying)
    }

    @Test
    fun `restart resets to the first chunk and pauses`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.play()
        engine.advance()
        engine.restart()
        assertEquals(0, engine.currentIndex)
        assertFalse(engine.isPlaying)
    }

    @Test
    fun `seekTo clamps to valid range`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.seekTo(100)
        assertEquals(2, engine.currentIndex)
        engine.seekTo(-5)
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `step forward and backward move exactly one chunk and clamp at edges`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.stepForward()
        assertEquals(1, engine.currentIndex)
        engine.stepBackward()
        engine.stepBackward()
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `progress reflects position over total`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c", "d"))
        assertEquals(0.25f, engine.progress)
        engine.seekTo(3)
        assertEquals(1.0f, engine.progress)
    }

    @Test
    fun `remainingMillis sums delays from current position onward`() {
        val chunks = listOf(
            RsvpChunk("a", 0, 100, false, 0 until 1),
            RsvpChunk("b", 0, 200, false, 1 until 2),
            RsvpChunk("c", 0, 300, false, 2 until 3),
        )
        val engine = RsvpEngine(chunks)
        assertEquals(600L, engine.remainingMillis())
        engine.seekTo(1)
        assertEquals(500L, engine.remainingMillis())
    }

    @Test
    fun `updateChunks with preservePosition keeps roughly the same fraction read`() {
        val engine = RsvpEngine(chunksOf(*Array(10) { it.toString() }))
        engine.seekTo(5) // 50% through
        engine.updateChunks(chunksOf(*Array(20) { it.toString() }), preservePosition = true)
        assertEquals(10, engine.currentIndex)
    }

    @Test
    fun `updateChunks without preservePosition resets to the start`() {
        val engine = RsvpEngine(chunksOf("a", "b", "c"))
        engine.seekTo(2)
        engine.updateChunks(chunksOf("x", "y"), preservePosition = false)
        assertEquals(0, engine.currentIndex)
    }

    @Test
    fun `empty chunk list is safe`() {
        val engine = RsvpEngine(emptyList())
        engine.play()
        assertFalse(engine.isPlaying)
        assertNull(engine.currentChunk)
        assertEquals(0f, engine.progress)
        assertEquals(0L, engine.remainingMillis())
    }
}
