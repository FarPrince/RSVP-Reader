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

    fun extractEpub(
        input: InputStream,
        maxEntryBytes: Long = InputLimits.MAX_ZIP_ENTRY_BYTES,
        maxTotalBytes: Long = InputLimits.MAX_ZIP_TOTAL_BYTES,
    ): ExtractedArticle {
        val entries = readZip(input, maxEntryBytes, maxTotalBytes)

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
        val propertiesById = HashMap<String, String>()
        for (item in opf.getElementsByTag("item")) {
            if (!item.parent()?.tagName().equals("manifest", ignoreCase = true)) continue
            val id = item.attr("id")
            if (id.isEmpty()) continue
            hrefById[id] = item.attr("href")
            mediaTypeById[id] = item.attr("media-type")
            propertiesById[id] = item.attr("properties")
        }

        var spineTocIdref = opf.getElementsByTag("spine").firstOrNull()?.attr("toc").orEmpty()
        val spine = ArrayList<String>()
        for (itemref in opf.getElementsByTag("itemref")) {
            val idref = itemref.attr("idref")
            if (idref.isNotEmpty()) spine += idref
        }

        val opfDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")

        // --- Locate and parse the table of contents (EPUB3 nav, else EPUB2 NCX) ---
        val tocEntries = ArrayList<TocEntry>()
        run {
            val navId = propertiesById.entries
                .firstOrNull { it.value.split(' ').contains("nav") }
                ?.key
            if (spineTocIdref.isEmpty()) {
                spineTocIdref = mediaTypeById.entries
                    .firstOrNull { it.value == "application/x-dtbncx+xml" }
                    ?.key.orEmpty()
            }

            var rawEntries: List<Pair<String, String>> = emptyList()
            var tocDir = ""
            val navHref = navId?.let { hrefById[it] }
            if (!navHref.isNullOrEmpty()) {
                val navPath = archivePath(opfDir, navHref)
                entries[navPath]?.let { rawEntries = parseNav(it.toString(Charsets.UTF_8)) }
                tocDir = navPath.substringBeforeLast('/', "")
            }
            if (rawEntries.isEmpty() && spineTocIdref.isNotEmpty()) {
                val ncxHref = hrefById[spineTocIdref]
                if (!ncxHref.isNullOrEmpty()) {
                    val ncxPath = archivePath(opfDir, ncxHref)
                    entries[ncxPath]?.let { rawEntries = parseNcx(it.toString(Charsets.UTF_8)) }
                    tocDir = ncxPath.substringBeforeLast('/', "")
                }
            }
            for ((href, label) in rawEntries) {
                tocEntries += resolveTocHref(tocDir, href, label)
            }
        }

        // --- Walk the spine, flattening each document and noting where it starts ---
        val chapterTexts = ArrayList<String>()
        val fileStartWord = HashMap<String, Int>()
        val fileAnchors = HashMap<String, Map<String, Int>>()
        val spineDocs = ArrayList<Pair<String, String>>() // (path, firstHeading)
        var runningWordCount = 0

        for (idref in spine) {
            val href = hrefById[idref] ?: continue
            val mediaType = mediaTypeById[idref].orEmpty()
            if (mediaType.isNotEmpty() && !mediaType.contains("html")) continue // images, css, fonts

            val entryPath = archivePath(opfDir, href)
            if (entryPath in fileStartWord) continue // a repeated spine entry would multiply the text
            val chapterBytes = entries[entryPath] ?: entries[href] ?: continue
            val html = chapterBytes.toString(Charsets.UTF_8)
            val anchors = LinkedHashMap<String, Int>()
            val plain = htmlToPlainText(html, anchors).trim()
            if (plain.isEmpty()) continue

            fileStartWord[entryPath] = runningWordCount
            fileAnchors[entryPath] = anchors
            spineDocs += entryPath to firstHeading(html)
            chapterTexts += plain
            runningWordCount += wordCountOf(plain)
        }

        val text = chapterTexts.joinToString("\n\n").trim()
        if (text.isEmpty()) throw IllegalArgumentException("EPUB contains no readable text.")
        val totalWords = runningWordCount

        // --- Chapter markers: one per TOC entry (resolving #fragments to a word
        //     position), falling back to one per spine document when there is no
        //     usable TOC. ---
        var chapterList = ArrayList<Chapter>()
        for (entry in tocEntries) {
            val start = fileStartWord[entry.path] ?: continue // points at something not in the readable spine
            var startWordForEntry = start
            if (entry.fragment.isNotEmpty()) {
                startWordForEntry += fileAnchors[entry.path]?.get(entry.fragment) ?: 0
            }
            startWordForEntry = startWordForEntry.coerceIn(0, totalWords)
            chapterList += Chapter(entry.label.trim(), startWordForEntry)
        }
        chapterList.sortWith(compareBy { it.startWord }) // stable: ties keep TOC order
        // Drop entries that resolved to the same position (missing fragment, or two
        // TOC rows in one short section) -- keep the first label.
        run {
            val deduped = ArrayList<Chapter>()
            for (chapter in chapterList) {
                if (deduped.isNotEmpty() && deduped.last().startWord == chapter.startWord) continue
                deduped += chapter
            }
            chapterList = deduped
        }
        if (chapterList.isEmpty()) {
            spineDocs.forEachIndexed { n, (path, heading) ->
                chapterList += Chapter(heading.ifEmpty { "Chapter ${n + 1}" }, fileStartWord[path] ?: 0)
            }
        }

        // --- Skip front matter: find where the real reading should start ---
        // Pass 1: the first entry that unmistakably names a chapter or part.
        var startWord = chapterList.firstOrNull { REAL_CHAPTER_LABEL_RE.containsMatchIn(it.title) }?.startWord ?: -1
        // Pass 2 (no clear chapter heading anywhere): first substantial section
        // that isn't recognisable front matter.
        if (startWord < 0) {
            startWord = 0
            for (i in chapterList.indices) {
                val span = (if (i + 1 < chapterList.size) chapterList[i + 1].startWord else totalWords) -
                    chapterList[i].startWord
                if (FRONT_MATTER_LABEL_RE.matches(chapterList[i].title) || span < MIN_REAL_CHAPTER_WORDS) continue
                startWord = chapterList[i].startWord
                break
            }
        }

        return ExtractedArticle(
            title = title,
            text = text,
            chapters = chapterList,
            firstChapterStartWord = startWord,
        )
    }

    fun extractDocx(
        input: InputStream,
        maxEntryBytes: Long = InputLimits.MAX_ZIP_ENTRY_BYTES,
        maxTotalBytes: Long = InputLimits.MAX_ZIP_TOTAL_BYTES,
    ): ExtractedArticle {
        val entries = readZip(input, maxEntryBytes, maxTotalBytes)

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

    private class TooLargeException(message: String) : IllegalArgumentException(message)

    private fun readZip(input: InputStream, maxEntryBytes: Long, maxTotalBytes: Long): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val remaining = maxTotalBytes - total
                        val bytes = try {
                            zip.readBytesLimited(minOf(maxEntryBytes, remaining), "too large")
                        } catch (e: IllegalArgumentException) {
                            throw TooLargeException("This document is too large to open once unpacked.")
                        }
                        total += bytes.size
                        result[entry.name] = bytes
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (e: TooLargeException) {
            throw e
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

    /**
     * Strips a `#fragment`, joins to [baseDir], percent-decodes and normalises --
     * turning a TOC or spine href into a plain archive-relative path suitable for
     * looking up zip [entries] and cross-referencing TOC entries with the spine.
     */
    private fun archivePath(baseDir: String, href: String): String {
        var rel = href
        val hash = rel.indexOf('#')
        if (hash >= 0) rel = rel.substring(0, hash)
        val joined = if (baseDir.isEmpty()) rel else "$baseDir/$rel"
        val decoded = runCatching { URLDecoder.decode(joined, "UTF-8") }.getOrDefault(joined)
        return normalizePath(decoded)
    }

    /** One resolved TOC entry: which spine document it targets, the in-document
     *  `#fragment` (may be empty), and its display label. */
    private data class TocEntry(val path: String, val fragment: String, val label: String)

    /** Splits a TOC href into (archive path, fragment), resolved against the TOC file's own directory. */
    private fun resolveTocHref(tocDir: String, href: String, label: String): TocEntry {
        val hash = href.indexOf('#')
        val fragment = if (hash >= 0) {
            runCatching { URLDecoder.decode(href.substring(hash + 1), "UTF-8") }
                .getOrDefault(href.substring(hash + 1))
        } else {
            ""
        }
        return TocEntry(archivePath(tocDir, href), fragment, label)
    }

    /** Flattens an NCX `navMap` to (href, label) pairs in document order. Nested
     *  `navPoint`s are visited inline; `src` stays relative to the NCX file. */
    private fun parseNcx(ncxXml: String): List<Pair<String, String>> {
        val doc = Jsoup.parse(ncxXml, "", Parser.xmlParser())
        val entries = ArrayList<Pair<String, String>>()
        var pendingLabel = ""
        for (el in doc.allElements) {
            when (el.tagName().substringAfterLast(':').lowercase()) {
                "text" -> pendingLabel = el.text().trim().replace(Regex("\\s+"), " ")
                "content" -> {
                    val src = el.attr("src")
                    if (src.isNotEmpty()) entries += src to pendingLabel
                    pendingLabel = ""
                }
            }
        }
        return entries
    }

    /** Flattens an EPUB3 nav document's `<nav epub:type="toc">` list to (href, label) pairs in document order. */
    private fun parseNav(navXml: String): List<Pair<String, String>> {
        val doc = Jsoup.parse(navXml, "", Parser.xmlParser())
        val tocNav = doc.getElementsByTag("nav").firstOrNull { navEl ->
            val type = navEl.attr("epub:type").ifEmpty { navEl.attr("type") }
            type.split(' ').any { it.equals("toc", ignoreCase = true) }
        } ?: return emptyList()
        return tocNav.getElementsByTag("a").mapNotNull { a ->
            val href = a.attr("href")
            if (href.isEmpty()) null else href to a.text().trim().replace(Regex("\\s+"), " ")
        }
    }

    private fun wordCountOf(text: String): Int {
        val trimmed = text.trim()
        return if (trimmed.isEmpty()) 0 else trimmed.split(Regex("\\s+")).size
    }

    private val FIRST_HEADING_RE = Regex(
        "<h[12][^>]*>(.*?)</h[12]>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** First `<h1>`/`<h2>` text in an HTML fragment, flattened to plain text. */
    private fun firstHeading(html: String): String {
        val inner = FIRST_HEADING_RE.find(html)?.groupValues?.get(1) ?: return ""
        return Jsoup.parse(inner).text().trim()
    }

    // Front-matter classification: startWord for the first spine entry that is
    // real body text -- cover / copyright / a short contents page is skipped.
    private const val MIN_REAL_CHAPTER_WORDS = 150

    // An unmistakable "the body starts here" heading: "Part II", "Prologue",
    // "Chapter 4", or a bare numbered heading like "1. The Madness Years".
    private val REAL_CHAPTER_LABEL_RE = Regex(
        "^((chapter|part|prologue|introduction|book)\\b|(chapter\\s+)?[0-9]+[.:)\\s])",
        RegexOption.IGNORE_CASE,
    )

    // Common front-matter section names (matched whole, case-insensitively).
    private val FRONT_MATTER_LABEL_RE = Regex(
        "^(cover|title\\s*page|half[- ]?title|copyright( notice)?|colophon|contents|toc|" +
            "table of contents|dedication|epigraph|acknowledge?ments?|about the author|" +
            "about the translator|also by|by the same author|other books by.*|praise for.*|" +
            "list of characters|characters|dramatis personae|cast of characters|maps?|" +
            "family tree|chronology|timeline|note on the (text|translation))$",
        RegexOption.IGNORE_CASE,
    )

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
 *
 * When [anchorWordOffsets] is non-null, it is filled with `id="..."` / `<a
 * name="...">` anchors mapped to the whitespace-word count that precedes them
 * -- the basis for resolving a TOC `#fragment` to a word position. The first
 * occurrence of a given id wins, matching `kde/src/HtmlText.cpp`.
 */
internal fun htmlToPlainText(html: String, anchorWordOffsets: MutableMap<String, Int>? = null): String {
    val body = Jsoup.parse(html).body()
    val sb = StringBuilder()

    var wordCount = 0
    var inWord = false
    fun countWords(text: CharSequence) {
        for (c in text) {
            if (c.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                inWord = true
                wordCount++
            }
        }
    }

    body.traverse(object : NodeVisitor {
        override fun head(node: Node, depth: Int) {
            when (node) {
                is TextNode -> {
                    // jsoup decodes &nbsp; to a literal U+00A0, which neither
                    // Java's Character.isWhitespace() (used by countWords
                    // below) nor RsvpTokenizer's "\\s+" split treats as a
                    // separator -- left alone, "foo&nbsp;bar" tokenizes as one
                    // word instead of two, unlike the KDE app (HtmlText.cpp
                    // explicitly rewrites &nbsp; to a plain space).
                    val text = node.text().replace('\u00A0', ' ')
                    if (anchorWordOffsets != null) countWords(text)
                    sb.append(text)
                }
                is Element -> {
                    if (anchorWordOffsets != null) {
                        val id = node.id()
                        if (id.isNotEmpty()) anchorWordOffsets.putIfAbsent(id, wordCount)
                        if (node.tagName().equals("a", ignoreCase = true)) {
                            val name = node.attr("name")
                            if (name.isNotEmpty()) anchorWordOffsets.putIfAbsent(name, wordCount)
                        }
                    }
                    when (node.tagName().lowercase()) {
                        "br" -> sb.append('\n')
                        "script", "style", "noscript" -> Unit
                    }
                }
            }
        }

        override fun tail(node: Node, depth: Int) {
            if (node is Element && node.tagName().lowercase() in BLOCK_TAGS) {
                sb.append("\n\n")
                inWord = false // a block boundary is a word separator for the count
            }
        }
    })

    return sb.toString()
        .replace(Regex("[^\\S\\n]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}
