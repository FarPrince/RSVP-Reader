#include <QTest>

#include <cstring>

#include "Chapter.h"
#include "DocumentExtractor.h"
#include "third_party/miniz.h"

namespace {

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

const QByteArray kContainer = QByteArrayLiteral(
    "<?xml version=\"1.0\"?>\n"
    "<container xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\" version=\"1.0\">\n"
    "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" "
    "media-type=\"application/oebps-package+xml\"/></rootfiles>\n"
    "</container>\n");

/** `<body>` with `phrase` (a run of N words) repeated `copies` times in one
 *  paragraph -- so the plain-text word count is exactly N * copies. */
QByteArray htmlBody(const QByteArray &phrase, int copies)
{
    QByteArray inner;
    for (int i = 0; i < copies; ++i) {
        inner += phrase;
        inner += ' ';
    }
    return "<html><body><p>" + inner.trimmed() + "</p></body></html>";
}

/** `<h2 id="id">title</h2><p>(words) words...</p>` -- one anchored section. */
QByteArray section(const QByteArray &id, const QByteArray &title, int words)
{
    QByteArray para;
    for (int i = 0; i < words; ++i) {
        para += "w ";
    }
    return "<h2 id=\"" + id + "\">" + title + "</h2><p>" + para.trimmed() + "</p>";
}

} // namespace

class ChapterModelTest : public QObject
{
    Q_OBJECT

private slots:
    void ncxTitlesSpineOrderAndFrontMatterSkip()
    {
        const QByteArray opf = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n"
            "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            "<dc:title>Chaptered Book</dc:title></metadata>\n"
            "  <manifest>\n"
            "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n"
            "    <item id=\"cover\" href=\"cover.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"c1\" href=\"chap1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"c2\" href=\"chap2.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "  </manifest>\n"
            "  <spine toc=\"ncx\">\n"
            "    <itemref idref=\"cover\"/>\n"
            "    <itemref idref=\"c1\"/>\n"
            "    <itemref idref=\"c2\"/>\n"
            "  </spine>\n"
            "</package>\n");
        const QByteArray ncx = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n"
            "  <navMap>\n"
            "    <navPoint id=\"n1\"><navLabel><text>Cover</text></navLabel>"
            "<content src=\"cover.xhtml\"/></navPoint>\n"
            "    <navPoint id=\"n2\"><navLabel><text>Chapter 1</text></navLabel>"
            "<content src=\"chap1.xhtml\"/></navPoint>\n"
            "    <navPoint id=\"n3\"><navLabel><text>Chapter 2</text></navLabel>"
            "<content src=\"chap2.xhtml\"/></navPoint>\n"
            "  </navMap>\n"
            "</ncx>\n");

        const int kCoverWords = 5;  // "Cover page of the book."
        const int kChap1Words = 180; // 6 * 30
        const QByteArray epub = makeZip({
            {"mimetype", "application/epub+zip"},
            {"META-INF/container.xml", kContainer},
            {"OEBPS/content.opf", opf},
            {"OEBPS/toc.ncx", ncx},
            {"OEBPS/cover.xhtml", "<html><body><p>Cover page of the book.</p></body></html>"},
            {"OEBPS/chap1.xhtml", htmlBody("chapter one words here now go", 30)},
            {"OEBPS/chap2.xhtml", htmlBody("chapter two words here now go", 26)},
        });

        QString error;
        QVector<Chapter> chapters;
        int firstReal = -1;
        const auto article = DocumentExtractor::extractEpub(epub, &error, &chapters, &firstReal);

        QVERIFY2(article.has_value(), qPrintable(error));
        QCOMPARE(article->title, QStringLiteral("Chaptered Book"));

        QCOMPARE(chapters.size(), 3);
        QCOMPARE(chapters.at(0).title, QStringLiteral("Cover"));
        QCOMPARE(chapters.at(1).title, QStringLiteral("Chapter 1"));
        QCOMPARE(chapters.at(2).title, QStringLiteral("Chapter 2"));

        QCOMPARE(chapters.at(0).startWord, 0);
        QCOMPARE(chapters.at(1).startWord, kCoverWords);
        QCOMPARE(chapters.at(2).startWord, kCoverWords + kChap1Words);

        // Cover matches the front-matter blocklist; "Chapter 1" is an
        // unambiguous heading, so reading starts there.
        QCOMPARE(firstReal, chapters.at(1).startWord);

        QVERIFY(article->text.indexOf(QStringLiteral("chapter one"))
                < article->text.indexOf(QStringLiteral("chapter two")));
    }

    void frontMatterSkipPrefersAPartOrChapterHeadingOverASubstantialFrontSection()
    {
        // Mirrors a real book: Copyright, a long "List of Characters", a
        // rendered Contents page, then "Part I" and "1. ...". Reading should
        // begin at "Part I", not the 200-word character list.
        const QByteArray opf = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n"
            "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            "<dc:title>Realish Book</dc:title></metadata>\n"
            "  <manifest>\n"
            "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n"
            "    <item id=\"cp\" href=\"copy.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"lc\" href=\"chars.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"p1\" href=\"part1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"c1\" href=\"ch1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "  </manifest>\n"
            "  <spine toc=\"ncx\">\n"
            "    <itemref idref=\"cp\"/><itemref idref=\"lc\"/>"
            "<itemref idref=\"p1\"/><itemref idref=\"c1\"/>\n"
            "  </spine>\n"
            "</package>\n");
        const QByteArray ncx = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\">\n"
            "  <navMap>\n"
            "    <navPoint><navLabel><text>Copyright Notice</text></navLabel>"
            "<content src=\"copy.xhtml\"/></navPoint>\n"
            "    <navPoint><navLabel><text>List of Characters</text></navLabel>"
            "<content src=\"chars.xhtml\"/></navPoint>\n"
            "    <navPoint><navLabel><text>Part I: The Start</text></navLabel>"
            "<content src=\"part1.xhtml\"/></navPoint>\n"
            "    <navPoint><navLabel><text>1. The First Chapter</text></navLabel>"
            "<content src=\"ch1.xhtml\"/></navPoint>\n"
            "  </navMap>\n"
            "</ncx>\n");
        const QByteArray epub = makeZip({
            {"META-INF/container.xml", kContainer},
            {"OEBPS/content.opf", opf},
            {"OEBPS/toc.ncx", ncx},
            {"OEBPS/copy.xhtml", "<html><body><p>Copyright some year the author.</p></body></html>"},
            {"OEBPS/chars.xhtml", htmlBody("character name and a short description line", 30)}, // ~210 words
            {"OEBPS/part1.xhtml", "<html><body><h1>Part I: The Start</h1></body></html>"},
            {"OEBPS/ch1.xhtml", htmlBody("the first chapter body goes on for a while", 40)},
        });

        QString error;
        QVector<Chapter> chapters;
        int firstReal = -1;
        const auto article = DocumentExtractor::extractEpub(epub, &error, &chapters, &firstReal);
        QVERIFY2(article.has_value(), qPrintable(error));
        QCOMPARE(chapters.size(), 4);
        QCOMPARE(chapters.at(2).title, QStringLiteral("Part I: The Start"));
        QCOMPARE(firstReal, chapters.at(2).startWord); // Part I, not the character list
    }

    void epub3NavTocIsParsed()
    {
        const QByteArray opf = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\">\n"
            "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            "<dc:title>Nav Book</dc:title></metadata>\n"
            "  <manifest>\n"
            "    <item id=\"nav\" href=\"nav.xhtml\" properties=\"nav\" "
            "media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"c1\" href=\"chap1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "    <item id=\"c2\" href=\"chap2.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "  </manifest>\n"
            "  <spine>\n"
            "    <itemref idref=\"c1\"/>\n"
            "    <itemref idref=\"c2\"/>\n"
            "  </spine>\n"
            "</package>\n");
        const QByteArray nav = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<html xmlns=\"http://www.w3.org/1999/xhtml\" "
            "xmlns:epub=\"http://www.idpf.org/2007/ops\">\n"
            "<body>\n"
            "  <nav epub:type=\"toc\">\n"
            "    <ol>\n"
            "      <li><a href=\"chap1.xhtml\">The Beginning</a></li>\n"
            "      <li><a href=\"chap2.xhtml\">The Middle</a></li>\n"
            "    </ol>\n"
            "  </nav>\n"
            "</body></html>\n");
        const QByteArray epub = makeZip({
            {"mimetype", "application/epub+zip"},
            {"META-INF/container.xml", kContainer},
            {"OEBPS/content.opf", opf},
            {"OEBPS/nav.xhtml", nav},
            {"OEBPS/chap1.xhtml", htmlBody("the beginning of the tale here", 40)},
            {"OEBPS/chap2.xhtml", htmlBody("the middle of the tale here now", 40)},
        });

        QString error;
        QVector<Chapter> chapters;
        int firstReal = -1;
        const auto article = DocumentExtractor::extractEpub(epub, &error, &chapters, &firstReal);

        QVERIFY2(article.has_value(), qPrintable(error));
        QCOMPARE(chapters.size(), 2);
        QCOMPARE(chapters.at(0).title, QStringLiteral("The Beginning"));
        QCOMPARE(chapters.at(1).title, QStringLiteral("The Middle"));
        // Neither label is blocklisted and both are long -> first one wins.
        QCOMPARE(firstReal, 0);
    }

    void tocFragmentsInOneFileBecomeSeparateChapterMarkers()
    {
        // A single spine document holding three anchored sections; the NCX
        // points at file.xhtml#c1 / #c2 / #c3.
        const QByteArray opf = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n"
            "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            "<dc:title>One File Book</dc:title></metadata>\n"
            "  <manifest>\n"
            "    <item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n"
            "    <item id=\"body\" href=\"body.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
            "  </manifest>\n"
            "  <spine toc=\"ncx\"><itemref idref=\"body\"/></spine>\n"
            "</package>\n");
        const QByteArray ncx = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n"
            "  <navMap>\n"
            "    <navPoint><navLabel><text>One</text></navLabel>"
            "<content src=\"body.xhtml#c1\"/></navPoint>\n"
            "    <navPoint><navLabel><text>Two</text></navLabel>"
            "<content src=\"body.xhtml#c2\"/></navPoint>\n"
            "    <navPoint><navLabel><text>Three</text></navLabel>"
            "<content src=\"body.xhtml#c3\"/></navPoint>\n"
            "  </navMap>\n"
            "</ncx>\n");
        const QByteArray body = "<html><body>"
            + section("c1", "One", 60) + section("c2", "Two", 60) + section("c3", "Three", 60)
            + "</body></html>";
        const QByteArray epub = makeZip({
            {"META-INF/container.xml", kContainer},
            {"OEBPS/content.opf", opf},
            {"OEBPS/toc.ncx", ncx},
            {"OEBPS/body.xhtml", body},
        });

        QString error;
        QVector<Chapter> chapters;
        const auto article = DocumentExtractor::extractEpub(epub, &error, &chapters);
        QVERIFY2(article.has_value(), qPrintable(error));

        QCOMPARE(chapters.size(), 3);
        QCOMPARE(chapters.at(0).title, QStringLiteral("One"));
        QCOMPARE(chapters.at(1).title, QStringLiteral("Two"));
        QCOMPARE(chapters.at(2).title, QStringLiteral("Three"));
        // "One" (1 word) precedes #c2; +60 para; +"Two" precedes #c3; +60 para.
        QCOMPARE(chapters.at(0).startWord, 0);
        QCOMPARE(chapters.at(1).startWord, 1 + 60);
        QCOMPARE(chapters.at(2).startWord, 1 + 60 + 1 + 60);
    }

    void extractEpubStillWorksWithoutTheChapterOutParams()
    {
        const QByteArray opf = QByteArrayLiteral(
            "<?xml version=\"1.0\"?>\n"
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">\n"
            "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            "<dc:title>Plain</dc:title></metadata>\n"
            "  <manifest><item id=\"c1\" href=\"c1.xhtml\" "
            "media-type=\"application/xhtml+xml\"/></manifest>\n"
            "  <spine><itemref idref=\"c1\"/></spine>\n"
            "</package>\n");
        const QByteArray epub = makeZip({
            {"META-INF/container.xml", kContainer},
            {"OEBPS/content.opf", opf},
            {"OEBPS/c1.xhtml", "<html><body><p>Just one short paragraph of text.</p></body></html>"},
        });

        QString error;
        const auto article = DocumentExtractor::extractEpub(epub, &error);
        QVERIFY2(article.has_value(), qPrintable(error));
        QVERIFY(article->text.contains(QStringLiteral("short paragraph")));
    }

    void chaptersJsonRoundTrips()
    {
        const QVector<Chapter> original{
            {QStringLiteral("Prologue"), 0},
            {QStringLiteral("Chapter 1"), 240},
            {QStringLiteral("Chapter 2"), 1990},
        };
        const QVector<Chapter> restored = chaptersFromJson(chaptersToJson(original));

        QCOMPARE(restored.size(), original.size());
        for (int i = 0; i < original.size(); ++i) {
            QCOMPARE(restored.at(i).title, original.at(i).title);
            QCOMPARE(restored.at(i).startWord, original.at(i).startWord);
        }
    }

    void chaptersFromJsonToleratesGarbage()
    {
        QJsonArray array;
        array.append(QJsonValue(42));                        // not an object
        array.append(QJsonObject{{"title", "Kept"}});        // missing startWord -> 0
        array.append(QJsonObject{{"title", "Neg"}, {"startWord", -7}}); // clamped to 0

        const QVector<Chapter> restored = chaptersFromJson(array);
        QCOMPARE(restored.size(), 2);
        QCOMPARE(restored.at(0).title, QStringLiteral("Kept"));
        QCOMPARE(restored.at(0).startWord, 0);
        QCOMPARE(restored.at(1).startWord, 0);
    }
};

QTEST_GUILESS_MAIN(ChapterModelTest)
#include "ChapterModelTest.moc"
