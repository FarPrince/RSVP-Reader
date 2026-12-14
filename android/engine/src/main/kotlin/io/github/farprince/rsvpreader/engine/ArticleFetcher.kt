package io.github.farprince.rsvpreader.engine

import okhttp3.OkHttpClient
import okhttp3.Request

/** Fetches a URL and runs it through [ArticleExtractor]. Thin by design; not unit-tested against the network. */
class ArticleFetcher(
    private val client: OkHttpClient = OkHttpClient(),
    private val maxBytes: Long = InputLimits.MAX_ARTICLE_BYTES,
) {

    fun fetch(url: String): ExtractedArticle {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (compatible; RsvpReader/1.0)")
            .build()

        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} while fetching $url" }
            val body = response.body ?: error("Empty response body while fetching $url")
            // contentLength() is -1 for chunked or gzipped bodies, so the buffered size is checked too.
            require(body.contentLength() <= maxBytes && !body.source().request(maxBytes + 1)) {
                "That page is too large to open."
            }
            val html = body.string()
            return ArticleExtractor.extract(html, baseUri = url)
        }
    }
}
