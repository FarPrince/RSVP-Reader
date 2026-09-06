package io.github.farprince.rsvpreader.engine

import kotlin.math.min

/**
 * Pure playback state machine over a fixed list of [RsvpChunk]s.
 *
 * Deliberately has no timers/coroutines of its own so it's trivial to unit test:
 * a caller (e.g. an Android ViewModel) is expected to schedule [advance] after
 * [RsvpChunk.delayMillis] of the [currentChunk] each time it changes.
 */
class RsvpEngine(chunks: List<RsvpChunk> = emptyList()) {

    var chunks: List<RsvpChunk> = chunks
        private set

    var currentIndex: Int = 0
        private set

    var isPlaying: Boolean = false
        private set

    val size: Int get() = chunks.size

    val currentChunk: RsvpChunk?
        get() = chunks.getOrNull(currentIndex)

    val isFinished: Boolean
        get() = chunks.isNotEmpty() && currentIndex >= chunks.size

    /** Fraction in [0, 1] of chunks already shown. */
    val progress: Float
        get() = if (chunks.isEmpty()) 0f else min(currentIndex + 1, chunks.size).toFloat() / chunks.size

    fun play() {
        if (chunks.isNotEmpty() && !isFinished) isPlaying = true
    }

    fun pause() {
        isPlaying = false
    }

    fun restart() {
        currentIndex = 0
        isPlaying = false
    }

    fun seekTo(index: Int) {
        if (chunks.isEmpty()) {
            currentIndex = 0
            return
        }
        currentIndex = index.coerceIn(0, chunks.size - 1)
    }

    fun stepForward(): RsvpChunk? {
        if (chunks.isEmpty()) return null
        if (currentIndex < chunks.size - 1) currentIndex++
        return currentChunk
    }

    fun stepBackward(): RsvpChunk? {
        if (chunks.isEmpty()) return null
        if (currentIndex > 0) currentIndex--
        return currentChunk
    }

    /**
     * Advances one chunk if currently playing. Returns the new current chunk,
     * or null once the end has been reached (playback stops automatically).
     */
    fun advance(): RsvpChunk? {
        if (!isPlaying) return currentChunk
        if (currentIndex >= chunks.size - 1) {
            isPlaying = false
            currentIndex = chunks.size
            return null
        }
        currentIndex++
        return currentChunk
    }

    /** Sum of remaining chunk delays from the current position, in milliseconds. */
    fun remainingMillis(): Long = chunks.drop(currentIndex).sumOf { it.delayMillis }

    /**
     * Replaces the chunk list (e.g. after a settings change re-tokenizes the same
     * text). When [preservePosition] is true, keeps roughly the same read-through
     * fraction rather than resetting to the start.
     */
    fun updateChunks(newChunks: List<RsvpChunk>, preservePosition: Boolean = true) {
        val fraction = if (preservePosition && chunks.isNotEmpty()) {
            currentIndex.toFloat() / chunks.size
        } else {
            0f
        }
        chunks = newChunks
        currentIndex = if (preservePosition && newChunks.isNotEmpty()) {
            (fraction * newChunks.size).toInt().coerceIn(0, newChunks.size - 1)
        } else {
            0
        }
    }
}
