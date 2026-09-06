package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArticleExtractorTest {

    private val samplePage = """
        <html>
          <head><title>A Great Article</title></head>
          <body>
            <nav><a href="/">Home</a><a href="/about">About</a></nav>
            <header><h1>Site Header</h1></header>
            <div class="sidebar">
              <p>Subscribe now!</p>
              <p>Buy our stuff today, click here for a deal.</p>
            </div>
            <article>
              <p>This is the first real paragraph of the article and it is reasonably long so it scores well.</p>
              <p>This is the second real paragraph, continuing the story with plenty of substantive text content.</p>
              <p>A third paragraph wraps up the article with a satisfying and equally lengthy conclusion.</p>
            </article>
            <footer>Copyright 2026</footer>
            <script>trackPageView();</script>
          </body>
        </html>
    """.trimIndent()

    @Test
    fun `extracts the title`() {
        val result = ArticleExtractor.extract(samplePage)
        assertEquals("A Great Article", result.title)
    }

    @Test
    fun `picks the container with the most substantial paragraph text`() {
        val result = ArticleExtractor.extract(samplePage)
        assertTrue(result.text.contains("first real paragraph"))
        assertTrue(result.text.contains("second real paragraph"))
        assertTrue(result.text.contains("third paragraph"))
    }

    @Test
    fun `excludes short sidebar and nav noise`() {
        val result = ArticleExtractor.extract(samplePage)
        assertFalse(result.text.contains("Subscribe now"))
        assertFalse(result.text.contains("Home"))
    }

    @Test
    fun `strips script contents entirely`() {
        val result = ArticleExtractor.extract(samplePage)
        assertFalse(result.text.contains("trackPageView"))
    }

    @Test
    fun `falls back gracefully on a page with no paragraphs`() {
        val result = ArticleExtractor.extract("<html><body><div>Just some text, no paragraph tags.</div></body></html>")
        assertTrue(result.text.contains("Just some text"))
    }
}
