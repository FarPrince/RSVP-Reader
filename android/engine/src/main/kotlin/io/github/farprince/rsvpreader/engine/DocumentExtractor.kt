package io.github.farprince.rsvpreader.engine

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeVisitor
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

/**
 * Pulls readable text out of EPUB and DOCX files. Both are ZIP containers of
 * XML: EPUB is a set of XHTML chapters listed by an OPF package file, DOCX is a
 * single `word/document.xml`. Uses `java.util.zip` for the container and jsoup
 * (already an engine dependency) for the XML -- no new dependency.
 *
 * Paragraphs in the returned text are separated by blank lines so
 * [RsvpTokenizer] applies its paragraph pause between them. Malformed input
 * throws [IllegalArgumentException] with a human-readable message.
 */
object DocumentExtractor {

    fun extractEpub(input: InputStream): ExtractedArticle {
        val entries = readZip(input)

        val containerXml = entries["META-INF/container.xml"]
            ?: throw IllegalArgumentException("Not an EPUB: META-INF/container.xml is missing.")
        val opfPath = firstRootfilePath(containerXml)
            ?: throw IllegalArgumentException("EPUB container.xml lists no rootfile.")
        val opfBytes = entries[opfPath]
            ?: throw IllegalArgumentException("EPUB package file not found: $opfPath")

        val opf = Jsoup.parse(opfBytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
        val title = opf.getElementsByTag("dc:title").firstOrNull()?.text()?.trim()
            ?: opf.getElementsByTag("title").firstOrNull()?.text()?.trim()
            ?: ""

        val hrefById = HashMap<String, String>()
        val mediaTypeById = HashMap<String, String>()
        for (item in opf.getElementsByTag("item")) {
            if (!item.parent()?.tagName().equals("manifest", ignoreCase = true)) continue
            val id = item.attr("id")
            if (id.isEmpty()) continue
            hrefById[id] = item.attr("href")
            mediaTypeById[id] = item.attr("media-type")
        }

        val opfDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")

        val chapters = ArrayList<String>()
        for (itemref in opf.getElementsByTag("itemref")) {
            val idref = itemref.attr("idref")
            val href = hrefById[idref] ?: continue
            val mediaType = mediaTypeById[idref].orEmpty()
            if (mediaType.isNotEmpty() && !mediaType.contains("html")) continue // images, css, fonts

            val decodedHref = runCatching { URLDecoder.decode(href, "UTF-8") }.getOrDefault(href)
            val entryPath = normalizePath(if (opfDir.isEmpty()) decodedHref else "$opfDir/$decodedHref")
                .substringBefore('#')

            val chapterBytes = entries[entryPath] ?: entries[href] ?: continue
            val plain = htmlToPlainText(chapterBytes.toString(Charsets.UTF_8)).trim()
            if (plain.isNotEmpty()) chapters += plain
        }

        val text = chapters.joinToString("\n\n").trim()
        if (text.isEmpty()) throw IllegalArgumentException("EPUB contains no readable text.")
        return ExtractedArticle(title = title, text = text)
    }

    fun extractDocx(input: InputStream): ExtractedArticle {
        val entries = readZip(input)

        val documentXml = entries["word/document.xml"]
            ?: throw IllegalArgumentException("Not a DOCX: word/document.xml is missing.")

        val text = docxDocumentToText(documentXml.toString(Charsets.UTF_8))
        if (text.isBlank()) throw IllegalArgumentException("DOCX contains no readable text.")

        val title = entries["docProps/core.xml"]
            ?.let { corePropertiesTitle(it.toString(Charsets.UTF_8)) }
            .orEmpty()

        return ExtractedArticle(title = title, text = text)
    }

    // --- ZIP -----------------------------------------------------------------

    private fun readZip(input: InputStream): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        result[entry.name] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a readable ZIP archive: ${e.message}", e)
        }
        if (result.isEmpty()) throw IllegalArgumentException("Not a ZIP archive, or the archive is empty.")
        return result
    }

    // --- EPUB helpers ------------------------------------------------------

    private fun firstRootfilePath(containerXml: ByteArray): String? {
        val doc = Jsoup.parse(containerXml.toString(Charsets.UTF_8), "", Parser.xmlParser())
        return doc.getElementsByTag("rootfile").firstOrNull()
            ?.attr("full-path")
            ?.takeIf { it.isNotBlank() }
    }

    private fun normalizePath(path: String): String {
        val parts = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }

    // --- DOCX helpers ----------------------------------------------------

    private fun docxDocumentToText(xml: String): String {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val out = StringBuilder()
        for (paragraph in doc.getElementsByTag("w:p")) {
            val line = StringBuilder()
            var inRun = false
            for (node in paragraph.allElements) {
                when (node.tagName().lowercase()) {
                    "w:r" -> inRun = true
                    "w:t" -> line.append(node.wholeText())
                    "w:tab" -> if (inRun) line.append('\t')
                    "w:br", "w:cr" -> if (inRun) line.append('\n')
                }
            }
            val trimmed = line.toString().trim()
            if (trimmed.isNotEmpty()) {
                if (out.isNotEmpty()) out.append("\n\n")
                out.append(trimmed)
            }
        }
        return out.toString().trim()
    }

    private fun corePropertiesTitle(xml: String): String {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        return doc.getElementsByTag("dc:title").firstOrNull()?.text()?.trim().orEmpty()
    }
}

private val BLOCK_TAGS = setOf(
    "p", "div", "section", "article", "header", "footer", "aside", "main", "body",
    "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "dl", "dd", "dt",
    "blockquote", "pre", "figure", "figcaption", "table", "tr", "hr", "br",
)

/**
 * Flattens an HTML/XHTML document to plain text, inserting a blank line between
 * block-level elements so the tokenizer still sees paragraph breaks. Shared by
 * [DocumentExtractor] (EPUB chapters) and [ArticleExtractor] (fallback path).
 */
internal fun htmlToPlainText(html: String): String {
    val body = Jsoup.parse(html).body()
    val sb = StringBuilder()
    body.traverse(object : NodeVisitor {
        override fun head(node: Node, depth: Int) {
            when (node) {
                is TextNode -> sb.append(node.text())
                is Element -> when (node.tagName().lowercase()) {
                    "br" -> sb.append('\n')
                    "script", "style", "noscript" -> Unit
                }
            }
        }

        override fun tail(node: Node, depth: Int) {
            if (node is Element && node.tagName().lowercase() in BLOCK_TAGS) {
                sb.append("\n\n")
            }
        }
    })

    return sb.toString()
        .replace(Regex("[^\\S\\n]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}
