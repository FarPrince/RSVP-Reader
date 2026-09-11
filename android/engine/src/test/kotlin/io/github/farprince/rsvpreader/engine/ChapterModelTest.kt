package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * EPUB table-of-contents parsing (NCX + EPUB3 nav), the front-matter skip
 * heuristic, `#fragment` anchor resolution, and [chaptersToJson]/[chaptersFromJson].
 * Ports `kde/tests/ChapterModelTest.cpp`.
 */
class ChapterModelTest {

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private val containerXml = """
        <?xml version="1.0"?>
        <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
          <rootfiles>
            <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
          </rootfiles>
        </container>
    """.trimIndent()

    /** A `<body>` with [words] whitespace-separated words in one paragraph, optionally
     *  wrapping the first word in an anchor `<span id="...">` for fragment tests. */
    private fun body(words: Int, anchorIdOnFirstWord: String? = null): String {
        val ws = (1..words).map { "w$it" }.toMutableList()
        if (anchorIdOnFirstWord != null && ws.isNotEmpty()) {
            ws[0] = "<span id=\"$anchorIdOnFirstWord\">${ws[0]}</span>"
        }
        return "<html><body><p>${ws.joinToString(" ")}</p></body></html>"
    }

    @Test
    fun `NCX toc is parsed and the front-matter skip prefers the first real chapter heading`() {
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
              <metadata><dc:title>Front Matter Book</dc:title></metadata>
              <manifest>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                <item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>
                <item id="title" href="title.xhtml" media-type="application/xhtml+xml"/>
                <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine toc="ncx">
                <itemref idref="cover"/>
                <itemref idref="title"/>
                <itemref idref="c1"/>
                <itemref idref="c2"/>
              </spine>
            </package>
        """.trimIndent()
        val ncx = """
            <?xml version="1.0"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
              <navMap>
                <navPoint><navLabel><text>Cover</text></navLabel><content src="cover.xhtml"/></navPoint>
                <navPoint><navLabel><text>Title Page</text></navLabel><content src="title.xhtml"/></navPoint>
                <navPoint><navLabel><text>Chapter 1</text></navLabel><content src="ch1.xhtml"/></navPoint>
                <navPoint><navLabel><text>Chapter 2</text></navLabel><content src="ch2.xhtml"/></navPoint>
              </navMap>
            </ncx>
        """.trimIndent()
        val epub = zip(
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to opf,
            "OEBPS/toc.ncx" to ncx,
            "OEBPS/cover.xhtml" to body(5),
            "OEBPS/title.xhtml" to body(5),
            "OEBPS/ch1.xhtml" to body(200),
            "OEBPS/ch2.xhtml" to body(200),
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertEquals(listOf("Cover", "Title Page", "Chapter 1", "Chapter 2"), result.chapters.map { it.title })
        assertEquals(listOf(0, 5, 10, 210), result.chapters.map { it.startWord })
        // "Chapter 1" starts real reading, not the cover/title front matter at word 0.
        assertEquals(10, result.firstChapterStartWord)
    }

    @Test
    fun `EPUB3 nav toc is parsed when present`() {
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="3.0">
              <metadata><dc:title>Nav Book</dc:title></metadata>
              <manifest>
                <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
                <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine>
                <itemref idref="c1"/>
                <itemref idref="c2"/>
              </spine>
            </package>
        """.trimIndent()
        val nav = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns:epub="http://www.idpf.org/2007/ops">
              <body>
                <nav epub:type="toc">
                  <ol>
                    <li><a href="ch1.xhtml">Chapter One</a></li>
                    <li><a href="ch2.xhtml">Chapter Two</a></li>
                  </ol>
                </nav>
              </body>
            </html>
        """.trimIndent()
        val epub = zip(
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to opf,
            "OEBPS/nav.xhtml" to nav,
            "OEBPS/ch1.xhtml" to body(160),
            "OEBPS/ch2.xhtml" to body(160),
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertEquals(listOf("Chapter One", "Chapter Two"), result.chapters.map { it.title })
        assertEquals(listOf(0, 160), result.chapters.map { it.startWord })
        assertEquals(0, result.firstChapterStartWord) // "Chapter One" itself matches pass 1
    }

    @Test
    fun `front-matter skip prefers a Chapter heading over an earlier substantial unlabelled section`() {
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
              <metadata><dc:title>Foreword Book</dc:title></metadata>
              <manifest>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                <item id="fw" href="foreword.xhtml" media-type="application/xhtml+xml"/>
                <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine toc="ncx">
                <itemref idref="fw"/>
                <itemref idref="c1"/>
              </spine>
            </package>
        """.trimIndent()
        // "Foreword" is not in the recognised front-matter label list and is well
        // over the 150-word threshold -- a naive pass-2-only heuristic would stop
        // here, but a "Chapter 1" heading later must still win.
        val ncx = """
            <?xml version="1.0"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
              <navMap>
                <navPoint><navLabel><text>Foreword</text></navLabel><content src="foreword.xhtml"/></navPoint>
                <navPoint><navLabel><text>Chapter 1</text></navLabel><content src="ch1.xhtml"/></navPoint>
              </navMap>
            </ncx>
        """.trimIndent()
        val epub = zip(
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to opf,
            "OEBPS/toc.ncx" to ncx,
            "OEBPS/foreword.xhtml" to body(300),
            "OEBPS/ch1.xhtml" to body(100),
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertEquals(300, result.firstChapterStartWord)
    }

    @Test
    fun `fragment anchors in one spine file resolve to separate chapter markers`() {
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="2.0">
              <metadata><dc:title>Notes Book</dc:title></metadata>
              <manifest>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                <item id="notes" href="notes.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine toc="ncx"><itemref idref="notes"/></spine>
            </package>
        """.trimIndent()
        val ncx = """
            <?xml version="1.0"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/">
              <navMap>
                <navPoint><navLabel><text>Chapter 1</text></navLabel><content src="notes.xhtml"/></navPoint>
                <navPoint><navLabel><text>Chapter 2</text></navLabel><content src="notes.xhtml#sec2"/></navPoint>
              </navMap>
            </ncx>
        """.trimIndent()
        val notesHtml = "<html><body>" +
            "<p>${(1..50).joinToString(" ") { "a$it" }}</p>" +
            "<p id=\"sec2\">${(1..50).joinToString(" ") { "b$it" }}</p>" +
            "</body></html>"
        val epub = zip(
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to opf,
            "OEBPS/toc.ncx" to ncx,
            "OEBPS/notes.xhtml" to notesHtml,
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertEquals(listOf("Chapter 1", "Chapter 2"), result.chapters.map { it.title })
        assertEquals(listOf(0, 50), result.chapters.map { it.startWord })
    }

    @Test
    fun `extractEpub still returns usable text and one marker per spine doc with no toc`() {
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="3.0">
              <metadata><dc:title>No Toc Book</dc:title></metadata>
              <manifest>
                <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine><itemref idref="c1"/><itemref idref="c2"/></spine>
            </package>
        """.trimIndent()
        val epub = zip(
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to opf,
            "OEBPS/ch1.xhtml" to "<html><body><h1>The Beginning</h1><p>${(1..30).joinToString(" ")}</p></body></html>",
            "OEBPS/ch2.xhtml" to "<html><body><p>${(31..60).joinToString(" ")}</p></body></html>",
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertTrue(result.text.isNotBlank())
        assertEquals(listOf("The Beginning", "Chapter 2"), result.chapters.map { it.title })
        // ch1's word count includes the "The Beginning" heading text itself (2) + 30 body words.
        assertEquals(listOf(0, 32), result.chapters.map { it.startWord })
    }

    @Test
    fun `chaptersToJson and chaptersFromJson round trip`() {
        val chapters = listOf(Chapter("Intro", 0), Chapter("Chapter 1", 42), Chapter("Chapter 2", 900))
        val json = chaptersToJson(chapters)
        assertEquals(chapters, chaptersFromJson(json))
    }

    @Test
    fun `chaptersFromJson tolerates garbage and clamps a negative startWord`() {
        assertEquals(emptyList<Chapter>(), chaptersFromJson(""))
        assertEquals(emptyList<Chapter>(), chaptersFromJson("not json at all"))
        assertEquals(emptyList<Chapter>(), chaptersFromJson("{\"not\":\"an array\"}"))
        assertEquals(listOf(Chapter("Negative", 0)), chaptersFromJson("""[{"title":"Negative","startWord":-5}]"""))
    }
}
