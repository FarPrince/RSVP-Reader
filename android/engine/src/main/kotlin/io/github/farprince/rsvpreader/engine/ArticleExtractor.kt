package io.github.farprince.rsvpreader.engine

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class ExtractedArticle(val title: String, val text: String)

/**
 * Heuristic "readability" extraction: NOT a full port of Mozilla Readability.
 * It strips obvious chrome (nav/scripts/ads-ish containers) and then picks the
 * single container whose direct `<p>` children carry the most text, on the
 * assumption that's the article body. Good enough for most article pages;
 * expected to occasionally mis-pick on unusual layouts.
 */
object ArticleExtractor {

    private val stripSelectors = listOf(
        "script", "style", "noscript", "iframe", "svg", "nav", "header", "footer",
        "aside", "form", "[role=navigation]", "[role=banner]", "[role=contentinfo]",
        ".advertisement", ".ads", ".ad", ".cookie-banner", ".social-share",
    ).joinToString(", ")

    private const val MIN_PARAGRAPH_LENGTH = 20

    fun extract(html: String, baseUri: String = ""): ExtractedArticle {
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
