package io.github.farprince.rsvpreader.engine

/**
 * One flashed unit of text during playback: [chunkSize] words joined by spaces.
 * [orpIndex] is the character offset within [displayText] of the pivot letter to
 * highlight (the "Optimal Recognition Point"), so the UI can center/color it.
 */
data class RsvpChunk(
    val displayText: String,
    val orpIndex: Int,
    val delayMillis: Long,
    val isParagraphEnd: Boolean,
    val sourceWordRange: IntRange,
    /** True when the chunk's last word ends with `.`, `!`, or `?` (mirrors `RsvpChunk::isSentenceEnd` on the KDE side). */
    val isSentenceEnd: Boolean = false,
)
