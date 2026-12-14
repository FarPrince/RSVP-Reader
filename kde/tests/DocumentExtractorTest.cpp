#include <QTest>

#include <cstring>

#include "DocumentExtractor.h"
#include "third_party/miniz.h"

namespace {

/** Builds a ZIP archive in memory from (name, content) pairs, using miniz's
 *  writer so the test has no filesystem or external-tool dependency. */
QByteArray makeZip(const QList<QPair<QByteArray, QByteArray>> &entries)
{
    mz_zip_archive zip;
    std::memset(&zip, 0, sizeof(zip));
    mz_zip_writer_init_heap(&zip, 0, 0);
    for (const auto &entry : entries) {
        mz_zip_writer_add_mem(&zip, entry.first.constData(), entry.second.constData(),
                              static_cast<size_t>(entry.second.size()), MZ_BEST_COMPRESSION);
    }
    void *buffer = nullptr;
    size_t size = 0;
    mz_zip_writer_finalize_heap_archive(&zip, &buffer, &size);
    QByteArray out(static_cast<const char *>(buffer), static_cast<qsizetype>(size));
    mz_zip_writer_end(&zip);
    mz_free(buffer);
    return out;
}

const QByteArray kContainerXml = QByteArrayLiteral(
    "<?xml version=\"1.0\"?>\n"
    "<container xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\" version=\"1.0\">\n"
    "  <rootfiles>\n"
    "    <rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>\n"
    "  </rootfiles>\n"
    "</container>\n");

const QByteArray kContentOpf = QByteArrayLiteral(
    "<?xml version=\"1.0\"?>\n"
    "<package xmlns=\"http://www.idpf.org/2007/opf\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" version=\"3.0\">\n"
    "  <metadata><dc:title>My Test Book</dc:title></metadata>\n"
    "  <manifest>\n"
    "    <item id=\"c1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
    "    <item id=\"c2\" href=\"ch2.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
    "    <item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>\n"
    "  </manifest>\n"
    "  <spine>\n"
    "    <itemref idref=\"c1\"/>\n"
    "    <itemref idref=\"c2\"/>\n"
    "  </spine>\n"
    "</package>\n");

} // namespace

class DocumentExtractorTest : public QObject
{
    Q_OBJECT

private slots:
    void extractsEpubTitleAndBodyInSpineOrder()
    {
        const QByteArray ch1 = "<html><body><h1>Chapter One</h1>"
                               "<p>The first paragraph of chapter one is comfortably long.</p>"
                               "<p>And a second paragraph follows right after it.</p></body></html>";
        const QByteArray ch2 = "<html><body><p>Chapter two begins on a fresh page entirely.</p></body></html>";
        const QByteArray epub = makeZip({
            {"mimetype", "application/epub+zip"},
            {"META-INF/container.xml", kContainerXml},
            {"OEBPS/content.opf", kContentOpf},
            {"OEBPS/ch1.xhtml", ch1},
            {"OEBPS/ch2.xhtml", ch2},
            {"OEBPS/style.css", "body { margin: 0; }"},
        });

        QString error;
        const auto article = DocumentExtractor::extractEpub(epub, &error);
        QVERIFY2(article.has_value(), qPrintable(error));
        QCOMPARE(article->title, QStringLiteral("My Test Book"));
        QVERIFY(article->text.contains(QStringLiteral("first paragraph of chapter one")));
        QVERIFY(article->text.contains(QStringLiteral("Chapter two begins")));
        QVERIFY(article->text.indexOf(QStringLiteral("first paragraph"))
                < article->text.indexOf(QStringLiteral("Chapter two")));
        QVERIFY(article->text.contains(QStringLiteral("\n\n")));
    }

    void extractEpubFillsChapterOutParams()
    {
        const QByteArray ch1 = "<html><body><h1>Chapter One</h1>"
                               "<p>The first paragraph of chapter one is comfortably long.</p></body></html>";
        const QByteArray ch2 = "<html><body><p>Chapter two begins on a fresh page entirely.</p></body></html>";
        const QByteArray epub = makeZip({
            {"META-INF/container.xml", kContainerXml},
            {"OEBPS/content.opf", kContentOpf},
            {"OEBPS/ch1.xhtml", ch1},
            {"OEBPS/ch2.xhtml", ch2},
        });

        QString error;
        QVector<Chapter> chapters;
        int firstReal = -1;
        const auto article = DocumentExtractor::extractEpub(epub, &error, &chapters, &firstReal);
        QVERIFY2(article.has_value(), qPrintable(error));

        QCOMPARE(chapters.size(), 2);
        QCOMPARE(chapters.at(0).title, QStringLiteral("Chapter One")); // from the <h1>
        QCOMPARE(chapters.at(1).title, QStringLiteral("Chapter 2"));   // no heading -> fallback
        QCOMPARE(chapters.at(0).startWord, 0);
        QVERIFY(chapters.at(1).startWord > 0);
        // No TOC -> spine-document markers; "Chapter One" is an unambiguous
        // heading at the very start, so reading begins at the top.
        QCOMPARE(firstReal, 0);
    }

    void epubWithoutContainerFailsClearly()
    {
        const QByteArray notAnEpub = makeZip({{"hello.txt", "just a text file"}});
        QString error;
        const auto article = DocumentExtractor::extractEpub(notAnEpub, &error);
        QVERIFY(!article.has_value());
        QVERIFY(error.contains(QStringLiteral("container.xml")));
    }

    void nonZipInputFailsClearly()
    {
        QString error;
        const auto article =
            DocumentExtractor::extractEpub(QByteArrayLiteral("plain text, definitely not a zip"), &error);
        QVERIFY(!article.has_value());
        QVERIFY(!error.isEmpty());
    }

    void extractsDocxParagraphsWithTabsBreaksAndTitle()
    {
        const QByteArray documentXml = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">\n"
            "  <w:body>\n"
            "    <w:p><w:r><w:t>First paragraph of the document.</w:t></w:r></w:p>\n"
            "    <w:p><w:r><w:t xml:space=\"preserve\">Second </w:t><w:t>paragraph</w:t>"
            "<w:tab/><w:t>after a tab.</w:t></w:r></w:p>\n"
            "    <w:p><w:r><w:t>Line one</w:t><w:br/><w:t>line two.</w:t></w:r></w:p>\n"
            "  </w:body>\n"
            "</w:document>\n");
        const QByteArray coreXml = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" "
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n"
            "  <dc:title>Doc Title</dc:title>\n"
            "</cp:coreProperties>\n");
        const QByteArray docx = makeZip({
            {"[Content_Types].xml", "<Types/>"},
            {"word/document.xml", documentXml},
            {"docProps/core.xml", coreXml},
        });

        QString error;
        const auto article = DocumentExtractor::extractDocx(docx, &error);
        QVERIFY2(article.has_value(), qPrintable(error));
        QCOMPARE(article->title, QStringLiteral("Doc Title"));
        QVERIFY(article->text.contains(QStringLiteral("First paragraph of the document.")));
        QVERIFY(article->text.contains(QStringLiteral("Second paragraph\tafter a tab.")));
        QVERIFY(article->text.contains(QStringLiteral("Line one\nline two.")));
        QVERIFY(article->text.contains(QStringLiteral("document.\n\nSecond paragraph")));
    }

    void docxWithoutDocumentXmlFailsClearly()
    {
        const QByteArray notADocx = makeZip({{"word/settings.xml", "<w:settings/>"}});
        QString error;
        const auto article = DocumentExtractor::extractDocx(notADocx, &error);
        QVERIFY(!article.has_value());
        QVERIFY(error.contains(QStringLiteral("document.xml")));
    }

    void oversizedZipEntryIsRejected()
    {
        const QByteArray docx = makeZip({{"word/document.xml", QByteArray(5000, 'a')}});
        QString error;
        QVERIFY(!DocumentExtractor::extractDocx(docx, &error, {1000, 10000}).has_value());
        QVERIFY(error.contains(QStringLiteral("too large")));
    }

    void oversizedZipTotalIsRejected()
    {
        const QByteArray epub = makeZip({{"a", QByteArray(800, 'a')}, {"b", QByteArray(800, 'b')}});
        QString error;
        QVERIFY(!DocumentExtractor::extractEpub(epub, &error, nullptr, nullptr, {1000, 1500}).has_value());
        QVERIFY(error.contains(QStringLiteral("too large")));
    }
};

QTEST_GUILESS_MAIN(DocumentExtractorTest)
#include "DocumentExtractorTest.moc"
