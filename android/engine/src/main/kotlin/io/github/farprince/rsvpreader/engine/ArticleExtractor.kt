package io.github.farprince.rsvpreader.engine

import net.dankito.readability4j.Readability4J
import net.dankito.readability4j.model.ReadabilityOptions
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class ExtractedArticle(
    val title: String,
    val text: String,
    /** EPUB table of contents, if any. Always empty for articles/DOCX. */
    val chapters: List<Chapter> = emptyList(),
    /** Global word index where real reading should start (skips EPUB front matter). */
    val firstChapterStartWord: Int = 0,
)

/**
 * Article extraction from raw HTML.
 *
 * The primary path is [Readability4J] -- a faithful Kotlin port of Mozilla's
 * Readability.js (Firefox Reader View). Its cleaned article HTML is flattened
 * to `\n\n`-separated paragraphs via [htmlToPlainText] so the tokenizer keeps
 * its paragraph pauses.
 *
 * If Readability4J returns nothing usable (very short pages, unusual markup),
 * this falls back to [extractHeuristically]: strip obvious chrome, then pick
 * the container whose `<p>` children carry the most text.
 */
object ArticleExtractor {

    private val stripSelectors = listOf(
        "script", "style", "noscript", "iframe", "svg", "nav", "header", "footer",
        "aside", "form", "[role=navigation]", "[role=banner]", "[role=contentinfo]",
        ".advertisement", ".ads", ".ad", ".cookie-banner", ".social-share",
    ).joinToString(", ")

    private const val MIN_PARAGRAPH_LENGTH = 20

    // Readability4J's default char threshold (500) makes it discard a short but
    // perfectly good article body and fall into a degenerate retry that can grab
    // a sidebar instead. Lower it; genuinely short pages still hit the heuristic.
    private val readabilityOptions = ReadabilityOptions(
        ReadabilityOptions.DEFAULT_MAX_ELEMS_TO_PARSE,
        ReadabilityOptions.DEFAULT_N_TOP_CANDIDATES,
        50,
        emptyList(),
    )

    fun extract(html: String, baseUri: String = ""): ExtractedArticle {
        val uri = baseUri.ifBlank { "https://example.invalid/" }
        val article = runCatching { Readability4J(uri, html, readabilityOptions).parse() }.getOrNull()

        val readableHtml = article?.content
        if (!readableHtml.isNullOrBlank()) {
            val text = htmlToPlainText(readableHtml).trim()
            if (text.isNotBlank()) {
                val title = article.title?.takeIf { it.isNotBlank() }
                    ?: runCatching { Jsoup.parse(html).title() }.getOrNull().orEmpty()
                return ExtractedArticle(title = title, text = text)
            }
        }

        return extractHeuristically(html, baseUri)
    }

    private fun extractHeuristically(html: String, baseUri: String): ExtractedArticle {
        val document = if (baseUri.isNotBlank()) Jsoup.parse(html, baseUri) else Jsoup.parse(html)
        document.select(stripSelectors).remove()

        val title = document.title().ifBlank {
            document.selectFirst("h1")?.text().orEmpty()
        }

        val paragraphs = document.select("p")
        val scoreByContainer = mutableMapOf<Element, Int>()
        for (paragraph in paragraphs) {
            val text = paragraph.text()
            if (text.length < MIN_PARAGRAPH_LENGTH) continue
            val container = paragraph.parent() ?: continue
            scoreByContainer[container] = (scoreByContainer[container] ?: 0) + text.length
        }

        val bestContainer = scoreByContainer.maxByOrNull { it.value }?.key
        val bodyText = bestContainer
            ?.select("p")
            ?.joinToString("\n\n") { it.text() }
            ?.trim()
            .orEmpty()
            .ifBlank { paragraphs.joinToString("\n\n") { it.text() }.trim() }
            .ifBlank { document.body().text() }

        return ExtractedArticle(title = title, text = bodyText)
    }
}
