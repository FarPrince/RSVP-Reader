package io.github.farprince.rsvpreader.engine

import kotlin.math.max
import kotlin.math.min

/** Splits raw text into timed [RsvpChunk]s according to [RsvpSettings]. */
object RsvpTokenizer {

    private val paragraphSplitRegex = Regex("\\r?\\n\\s*\\r?\\n")
    private val whitespaceRegex = Regex("\\s+")
    private val sentenceEndChars = charArrayOf('.', '!', '?')
    private val softPauseChars = charArrayOf(',', ';', ':')

    fun tokenize(text: String, settings: RsvpSettings): List<RsvpChunk> {
        val paragraphs = text.split(paragraphSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return emptyList()

        val chunks = mutableListOf<RsvpChunk>()
        var globalWordIndex = 0

        paragraphs.forEachIndexed { paragraphIndex, paragraph ->
            val words = paragraph.split(whitespaceRegex).filter { it.isNotBlank() }
            var i = 0
            while (i < words.size) {
                val end = min(i + settings.chunkSize, words.size)
                val group = words.subList(i, end)
                val displayText = group.joinToString(" ")
                val isLastGroupInParagraph = end >= words.size

                var delayMillis = settings.baseDelayMillisPerWord * group.size

                val trailingChar = group.last().trimEnd().lastOrNull()
                val endsSentence = trailingChar != null && sentenceEndChars.contains(trailingChar)
                delayMillis *= when {
                    endsSentence -> settings.sentenceEndPauseMultiplier
                    trailingChar != null && softPauseChars.contains(trailingChar) -> settings.commaPauseMultiplier
                    else -> 1.0
                }

                val longestWordLength = group.maxOf { it.length }
                if (longestWordLength > settings.longWordThreshold) {
                    delayMillis += (longestWordLength - settings.longWordThreshold) * settings.longWordExtraMillisPerChar
                }

                if (isLastGroupInParagraph && paragraphIndex < paragraphs.size - 1) {
                    delayMillis *= settings.paragraphPauseMultiplier
                }

                chunks += RsvpChunk(
                    displayText = displayText,
                    // Pivot on the first word of the group, not the whole joined
                    // chunk: a fixed on-screen pivot column reads best tracking the
                    // start of a multi-word flash rather than drifting into it.
                    orpIndex = computeOrpIndex(group.first()),
                    delayMillis = delayMillis.toLong().coerceAtLeast(1),
                    isParagraphEnd = isLastGroupInParagraph,
                    sourceWordRange = globalWordIndex until (globalWordIndex + group.size),
                    isSentenceEnd = endsSentence,
                )

                globalWordIndex += group.size
                i += settings.chunkSize
            }
        }
        return chunks
    }

    /**
     * Classic RSVP pivot-letter heuristic: the shorter the word, the closer the
     * pivot sits to its start; longer words pivot a little past their center.
     */
    fun computeOrpIndex(word: String): Int {
        if (word.isEmpty()) return 0
        val len = word.length
        val pivot = when {
            len <= 1 -> 0
            len in 2..5 -> 1
            len in 6..9 -> 2
            len in 10..13 -> 3
            else -> 4
        }
        return min(pivot, max(0, len - 1))
    }
}
