package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentExtractorTest {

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

    private val contentOpf = """
        <?xml version="1.0"?>
        <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/" version="3.0">
          <metadata><dc:title>My Test Book</dc:title></metadata>
          <manifest>
            <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
            <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
            <item id="css" href="style.css" media-type="text/css"/>
          </manifest>
          <spine>
            <itemref idref="c1"/>
            <itemref idref="c2"/>
          </spine>
        </package>
    """.trimIndent()

    @Test
    fun `rejects a zip entry over the size limit`() {
        val docx = zip("word/document.xml" to "a".repeat(5000))
        val error = assertThrows<IllegalArgumentException> {
            DocumentExtractor.extractDocx(ByteArrayInputStream(docx), maxEntryBytes = 1000)
        }
        assertTrue(error.message!!.contains("too large"))
    }

    @Test
    fun `rejects a zip over the total size limit`() {
        val epub = zip("a" to "a".repeat(800), "b" to "b".repeat(800))
        val error = assertThrows<IllegalArgumentException> {
            DocumentExtractor.extractEpub(ByteArrayInputStream(epub), maxEntryBytes = 1000, maxTotalBytes = 1500)
        }
        assertTrue(error.message!!.contains("too large"))
    }

    @Test
    fun `extracts epub title and body in spine order`() {
        val epub = zip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to containerXml,
            "OEBPS/content.opf" to contentOpf,
            "OEBPS/ch1.xhtml" to "<html><body><h1>Chapter One</h1>" +
                "<p>The first paragraph of chapter one is comfortably long.</p>" +
                "<p>And a second paragraph follows right after it.</p></body></html>",
            "OEBPS/ch2.xhtml" to "<html><body><p>Chapter two begins on a fresh page entirely.</p></body></html>",
            "OEBPS/style.css" to "body { margin: 0; }",
        )

        val result = DocumentExtractor.extractEpub(ByteArrayInputStream(epub))

        assertEquals("My Test Book", result.title)
        assertTrue(result.text.contains("first paragraph of chapter one"))
        assertTrue(result.text.contains("Chapter two begins"))
        assertTrue(result.text.indexOf("first paragraph") < result.text.indexOf("Chapter two"))
        assertTrue(result.text.contains("\n\n"), "chapters/paragraphs should be blank-line separated")
        // No NCX/nav in this fixture -> one marker per spine doc, titled by its <h1> or "Chapter N".
        assertEquals(listOf("Chapter One", "Chapter 2"), result.chapters.map { it.title })
        assertEquals(0, result.chapters[0].startWord)
        assertEquals(0, result.firstChapterStartWord) // "Chapter One" itself reads as real-chapter labelled
    }

    @Test
    fun `epub without container fails clearly`() {
        val notAnEpub = zip("hello.txt" to "just a text file")
        val error = assertThrows<IllegalArgumentException> {
            DocumentExtractor.extractEpub(ByteArrayInputStream(notAnEpub))
        }
        assertTrue(error.message!!.contains("container.xml"))
    }

    @Test
    fun `non-zip input fails clearly`() {
        val error = assertThrows<IllegalArgumentException> {
            DocumentExtractor.extractEpub(ByteArrayInputStream("plain text, definitely not a zip".toByteArray()))
        }
        assertTrue(error.message!!.isNotBlank())
    }

    @Test
    fun `extracts docx paragraphs with tabs breaks and title`() {
        val documentXml = """
            <?xml version="1.0"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>First paragraph of the document.</w:t></w:r></w:p>
                <w:p><w:r><w:t xml:space="preserve">Second </w:t><w:t>paragraph</w:t><w:tab/><w:t>after a tab.</w:t></w:r></w:p>
                <w:p><w:r><w:t>Line one</w:t><w:br/><w:t>line two.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val coreXml = """
            <?xml version="1.0"?>
            <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                               xmlns:dc="http://purl.org/dc/elements/1.1/">
              <dc:title>Doc Title</dc:title>
            </cp:coreProperties>
        """.trimIndent()
        val docx = zip(
            "[Content_Types].xml" to "<Types/>",
            "word/document.xml" to documentXml,
            "docProps/core.xml" to coreXml,
        )

        val result = DocumentExtractor.extractDocx(ByteArrayInputStream(docx))

        assertEquals("Doc Title", result.title)
        assertTrue(result.text.contains("First paragraph of the document."))
        assertTrue(result.text.contains("Second paragraph\tafter a tab."))
        assertTrue(result.text.contains("Line one\nline two."))
        assertTrue(result.text.contains("document.\n\nSecond paragraph"))
    }

    @Test
    fun `docx without document xml fails clearly`() {
        val notADocx = zip("word/settings.xml" to "<w:settings/>")
        val error = assertThrows<IllegalArgumentException> {
            DocumentExtractor.extractDocx(ByteArrayInputStream(notADocx))
        }
        assertTrue(error.message!!.contains("document.xml"))
    }
}
