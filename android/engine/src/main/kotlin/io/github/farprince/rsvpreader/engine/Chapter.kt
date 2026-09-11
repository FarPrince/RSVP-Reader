package io.github.farprince.rsvpreader.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * One entry in a document's table of contents. [startWord] is a global word
 * index in the same numbering [RsvpChunk.sourceWordRange] uses -- the count of
 * whitespace-separated words in the flattened document text that precede this
 * chapter -- so [RsvpEngine.seekToChapter] can map it to a chunk directly.
 * Mirrors `kde/src/Chapter.h`.
 */
@Serializable
data class Chapter(
    val title: String,
    val startWord: Int = 0,
)

private val chapterJson = Json { ignoreUnknownKeys = true }

/** Serialises [chapters] to a compact JSON array, for storage in a library row's `chaptersJson` column. */
fun chaptersToJson(chapters: List<Chapter>): String = chapterJson.encodeToString(chapters)

/**
 * Reads back [chaptersToJson]. Tolerant of malformed or empty input (returns
 * an empty list rather than throwing) and clamps a negative [Chapter.startWord]
 * to 0, so a hand-edited or pre-migration column degrades to "no chapters".
 */
fun chaptersFromJson(json: String): List<Chapter> {
    if (json.isBlank()) return emptyList()
    val chapters = try {
        chapterJson.decodeFromString<List<Chapter>>(json)
    } catch (e: SerializationException) {
        return emptyList()
    } catch (e: IllegalArgumentException) {
        return emptyList()
    }
    return chapters.map { if (it.startWord < 0) it.copy(startWord = 0) else it }
}
