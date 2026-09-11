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

    /**
     * Full text of the loaded document (for the scrollable "normal view" and its
     * search) and its table of contents (empty when the document carries none).
     * Set by [setDocument], normally called right after [updateChunks] loads a
     * fresh document -- a settings-driven [updateChunks] re-tokenize on its own
     * leaves both untouched, since the underlying text hasn't changed.
     */
    var sourceText: String = ""
        private set

    var chapters: List<Chapter> = emptyList()
        private set

    /** Associates the current [chunks] with the [sourceText] they came from and
     *  its table of contents, enabling [seekToWord]/[seekToChapter]/[seekToCharOffset]
     *  and [currentChapter]/[currentCharOffset]. */
    fun setDocument(sourceText: String, chapters: List<Chapter> = emptyList()) {
        this.sourceText = sourceText
        this.chapters = chapters
    }

    val currentChunk: RsvpChunk?
        get() = chunks.getOrNull(currentIndex)

    val isFinished: Boolean
        get() = chunks.isNotEmpty() && currentIndex >= chunks.size

    /** Fraction in [0, 1] of chunks already shown. */
    val progress: Float
        get() = if (chunks.isEmpty()) 0f else min(currentIndex + 1, chunks.size).toFloat() / chunks.size

    /** Words from the current chunk to the end (Σ of remaining `sourceWordRange` sizes). 0 once finished. */
    val wordsRemaining: Int
        get() = chunks.drop(currentIndex.coerceAtLeast(0)).sumOf { it.sourceWordRange.count() }

    /** Total source words across the whole document. */
    val totalWords: Int
        get() = chunks.lastOrNull()?.sourceWordRange?.last?.plus(1) ?: 0

    /**
     * Dimmed preview of the words immediately after the current chunk, up to the
     * next sentence/paragraph end or [maxChars], whichever comes first. Empty when
     * the current chunk itself closes a sentence or paragraph. Mirrors
     * `RsvpEngine::trailingContext` on the KDE side.
     */
    fun trailingContext(maxChars: Int = 90): String {
        val current = chunks.getOrNull(currentIndex) ?: return ""
        if (current.isSentenceEnd || current.isParagraphEnd) return ""
        val sb = StringBuilder()
        for (i in currentIndex + 1 until chunks.size) {
            val chunk = chunks[i]
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(chunk.displayText)
            if (chunk.isSentenceEnd || chunk.isParagraphEnd || sb.length >= maxChars) break
        }
        return sb.toString()
    }

    /** Index into [chapters] of the last chapter that has started, or -1 when the
     *  loaded document carries no table of contents. */
    val currentChapter: Int
        get() {
            if (chapters.isEmpty()) return -1
            val word = chunks.getOrNull(currentIndex)?.sourceWordRange?.first
                ?: chunks.lastOrNull()?.sourceWordRange?.first // finished -- report the final chapter
                ?: 0
            var index = 0
            for (i in chapters.indices) {
                if (chapters[i].startWord <= word) index = i else break
            }
            return index
        }

    /** Character offset in [sourceText] where the current chunk's first word
     *  begins -- the inverse of [seekToCharOffset], for the normal view to
     *  scroll to the reader's position. */
    val currentCharOffset: Int
        get() {
            val chunk = chunks.getOrNull(currentIndex)
                ?: return if (currentIndex >= chunks.size && chunks.isNotEmpty()) sourceText.length else 0
            val targetWord = chunk.sourceWordRange.first
            var words = 0
            var inWord = false
            for (i in sourceText.indices) {
                if (sourceText[i].isWhitespace()) {
                    inWord = false
                } else if (!inWord) {
                    if (words == targetWord) return i
                    words++
                    inWord = true
                }
            }
            return sourceText.length
        }

    /** Last chunk whose `sourceWordRange.first` is `<= wordIndex` (chunks are ascending). */
    private fun chunkIndexForWord(wordIndex: Int): Int {
        if (chunks.isEmpty()) return 0
        var lo = 0
        var hi = chunks.size - 1
        var result = 0
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (chunks[mid].sourceWordRange.first <= wordIndex) {
                result = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return result
    }

    /** Jumps so the flashed chunk is the one containing global word [wordIndex]. */
    fun seekToWord(wordIndex: Int) {
        seekTo(chunkIndexForWord(wordIndex))
    }

    /** Jumps to the start of chapter [chapterIndex] (an index into [chapters]). */
    fun seekToChapter(chapterIndex: Int) {
        if (chapterIndex < 0 || chapterIndex >= chapters.size) return
        seekToWord(chapters[chapterIndex].startWord)
    }

    /** Jumps to the word at character offset [charOffset] in [sourceText]. */
    fun seekToCharOffset(charOffset: Int) {
        val clamped = charOffset.coerceIn(0, sourceText.length)
        val prefix = sourceText.substring(0, clamped).trim()
        val wordIndex = if (prefix.isEmpty()) 0 else prefix.split(Regex("\\s+")).size
        seekToWord(wordIndex)
    }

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

    /** Index of the first chunk of the unit (sentence/paragraph) containing [index]. */
    private fun indexOfUnitStart(index: Int, isUnitEnd: (RsvpChunk) -> Boolean): Int {
        var i = index
        while (i > 0 && !isUnitEnd(chunks[i - 1])) i--
        return i
    }

    /** Jumps to the first chunk of the next unit (sentence/paragraph), or the last chunk if already in the last one. */
    private fun skipToNextUnit(isUnitEnd: (RsvpChunk) -> Boolean): RsvpChunk? {
        if (chunks.isEmpty()) return null
        var i = currentIndex
        while (i < chunks.size - 1 && !isUnitEnd(chunks[i])) i++
        if (i < chunks.size - 1) i++
        currentIndex = i
        return currentChunk
    }

    /**
     * Jumps to the start of the current unit (sentence/paragraph), or to the start of the
     * *previous* one if already sitting at the current unit's start -- the usual media-player
     * "previous track" behaviour.
     */
    private fun skipToPreviousUnit(isUnitEnd: (RsvpChunk) -> Boolean): RsvpChunk? {
        if (chunks.isEmpty()) return null
        val start = indexOfUnitStart(currentIndex, isUnitEnd)
        currentIndex = if (start == currentIndex && start > 0) indexOfUnitStart(start - 1, isUnitEnd) else start
        return currentChunk
    }

    fun skipToNextSentence(): RsvpChunk? = skipToNextUnit { it.isSentenceEnd }
    fun skipToPreviousSentence(): RsvpChunk? = skipToPreviousUnit { it.isSentenceEnd }
    fun skipToNextParagraph(): RsvpChunk? = skipToNextUnit { it.isParagraphEnd }
    fun skipToPreviousParagraph(): RsvpChunk? = skipToPreviousUnit { it.isParagraphEnd }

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
