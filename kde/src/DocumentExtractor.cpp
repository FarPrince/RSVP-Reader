#include "DocumentExtractor.h"

#include <algorithm>
#include <cstring>

#include <QHash>
#include <QList>
#include <QPair>
#include <QRegularExpression>
#include <QStringList>
#include <QUrl>
#include <QVector>
#include <QXmlStreamReader>

#include "HtmlText.h"
#include "third_party/miniz.h"

namespace {

/** RAII wrapper around an in-memory miniz reader. */
class ZipReader
{
public:
    explicit ZipReader(const QByteArray &bytes)
    {
        std::memset(&m_zip, 0, sizeof(m_zip));
        m_ok = mz_zip_reader_init_mem(&m_zip, bytes.constData(),
                                      static_cast<size_t>(bytes.size()), 0);
    }
    ~ZipReader()
    {
        if (m_ok) {
            mz_zip_reader_end(&m_zip);
        }
    }
    ZipReader(const ZipReader &) = delete;
    ZipReader &operator=(const ZipReader &) = delete;

    bool ok() const { return m_ok; }

    /** True when every entry's declared unpacked size, and their sum, are
     *  within `limits`. miniz never writes past the declared size. */
    bool fits(const DocumentExtractor::ZipLimits &limits)
    {
        quint64 total = 0;
        const mz_uint count = mz_zip_reader_get_num_files(&m_zip);
        for (mz_uint i = 0; i < count; ++i) {
            mz_zip_archive_file_stat stat;
            if (!mz_zip_reader_file_stat(&m_zip, i, &stat)) {
                return false;
            }
            const quint64 size = stat.m_uncomp_size;
            if (size > limits.maxEntryBytes || size > limits.maxTotalBytes - total) {
                return false;
            }
            total += size;
        }
        return true;
    }

    /** Returns the decompressed bytes of `name`, or an empty QByteArray if the
     *  entry is missing (a genuinely empty entry also yields an empty array,
     *  which callers treat the same way -- "nothing usable here"). */
    QByteArray read(const QString &name)
    {
        if (!m_ok) {
            return {};
        }
        const QByteArray utf8Name = name.toUtf8();
        const int index = mz_zip_reader_locate_file(&m_zip, utf8Name.constData(), nullptr, 0);
        if (index < 0) {
            return {};
        }
        size_t outSize = 0;
        void *p = mz_zip_reader_extract_to_heap(&m_zip, static_cast<mz_uint>(index), &outSize, 0);
        if (!p) {
            return {};
        }
        QByteArray out(static_cast<const char *>(p), static_cast<qsizetype>(outSize));
        mz_free(p);
        return out;
    }

private:
    mz_zip_archive m_zip;
    bool m_ok = false;
};

std::optional<ExtractedArticle> failWith(QString *error, const QString &message)
{
    if (error) {
        *error = message;
    }
    return std::nullopt;
}

/** Normalises a relative path, collapsing "." and ".." segments. */
QString normalizePath(const QString &path)
{
    QStringList out;
    const QStringList segments = path.split(QLatin1Char('/'));
    for (const QString &segment : segments) {
        if (segment.isEmpty() || segment == QLatin1String(".")) {
            continue;
        }
        if (segment == QLatin1String("..")) {
            if (!out.isEmpty()) {
                out.removeLast();
            }
            continue;
        }
        out.append(segment);
    }
    return out.join(QLatin1Char('/'));
}

// --- EPUB --------------------------------------------------------------------

QString firstRootfilePath(const QByteArray &containerXml)
{
    QXmlStreamReader xml(containerXml);
    while (!xml.atEnd()) {
        if (xml.readNext() == QXmlStreamReader::StartElement
            && xml.name() == QLatin1String("rootfile")) {
            const QString fullPath = xml.attributes().value(QLatin1String("full-path")).toString();
            if (!fullPath.isEmpty()) {
                return fullPath;
            }
        }
    }
    return {};
}

struct OpfPackage {
    QString title;
    QHash<QString, QString> hrefById;
    QHash<QString, QString> mediaTypeById;
    QHash<QString, QString> propertiesById; // manifest "properties" attr (EPUB3)
    QStringList spine;                      // idrefs, in reading order
    QString spineTocIdref;                  // <spine toc="..."> (EPUB2 NCX pointer)
};

OpfPackage parseOpf(const QByteArray &opfXml)
{
    OpfPackage package;
    QXmlStreamReader xml(opfXml);
    while (!xml.atEnd()) {
        if (xml.readNext() != QXmlStreamReader::StartElement) {
            continue;
        }
        const auto name = xml.name();
        if (name == QLatin1String("title")) {
            if (package.title.isEmpty()) {
                package.title = xml.readElementText().trimmed();
            }
        } else if (name == QLatin1String("item")) {
            const auto attrs = xml.attributes();
            const QString id = attrs.value(QLatin1String("id")).toString();
            if (!id.isEmpty()) {
                package.hrefById.insert(id, attrs.value(QLatin1String("href")).toString());
                package.mediaTypeById.insert(id, attrs.value(QLatin1String("media-type")).toString());
                package.propertiesById.insert(id, attrs.value(QLatin1String("properties")).toString());
            }
        } else if (name == QLatin1String("spine")) {
            package.spineTocIdref = xml.attributes().value(QLatin1String("toc")).toString();
        } else if (name == QLatin1String("itemref")) {
            const QString idref = xml.attributes().value(QLatin1String("idref")).toString();
            if (!idref.isEmpty()) {
                package.spine.append(idref);
            }
        }
    }
    return package;
}

/** Strips a `#fragment`, joins to `baseDir`, percent-decodes and normalises --
 *  turning a TOC or spine href into a plain archive-relative path suitable for
 *  ZipReader::read() and for cross-referencing TOC entries with spine items. */
QString archivePath(const QString &baseDir, const QString &href)
{
    QString rel = href;
    const int hash = rel.indexOf(QLatin1Char('#'));
    if (hash >= 0) {
        rel = rel.left(hash);
    }
    const QString joined = baseDir.isEmpty() ? rel : baseDir + QLatin1Char('/') + rel;
    return normalizePath(QString::fromUtf8(QByteArray::fromPercentEncoding(joined.toUtf8())));
}

/** The directory part of an archive path ("OEBPS/text/x.html" -> "OEBPS/text"). */
QString parentDir(const QString &path)
{
    const int slash = path.lastIndexOf(QLatin1Char('/'));
    return slash >= 0 ? path.left(slash) : QString();
}

/** Flattens an NCX `navMap` to (href, label) pairs in document order. Nested
 *  `navPoint`s are emitted inline; `src` is left relative to the NCX file. */
QList<QPair<QString, QString>> parseNcx(const QByteArray &ncxXml)
{
    QList<QPair<QString, QString>> entries;
    QXmlStreamReader xml(ncxXml);
    QString pendingLabel;
    while (!xml.atEnd()) {
        if (xml.readNext() != QXmlStreamReader::StartElement) {
            continue;
        }
        const auto name = xml.name();
        if (name == QLatin1String("text")) {
            pendingLabel = xml.readElementText().simplified();
        } else if (name == QLatin1String("content")) {
            const QString src = xml.attributes().value(QLatin1String("src")).toString();
            if (!src.isEmpty()) {
                entries.append({src, pendingLabel});
            }
            pendingLabel.clear();
        }
    }
    return entries;
}

/** Flattens an EPUB3 nav document's `<nav epub:type="toc">` list to
 *  (href, label) pairs in document order. */
QList<QPair<QString, QString>> parseNav(const QByteArray &navXml)
{
    QList<QPair<QString, QString>> entries;
    QXmlStreamReader xml(navXml);
    bool inToc = false;
    int depth = 0;
    int tocDepth = 0;
    while (!xml.atEnd()) {
        const auto token = xml.readNext();
        if (token == QXmlStreamReader::StartElement) {
            ++depth;
            const auto name = xml.name();
            if (!inToc && name == QLatin1String("nav")) {
                QString type = xml.attributes()
                                   .value(QLatin1String("http://www.idpf.org/2007/ops"), QLatin1String("type"))
                                   .toString();
                if (type.isEmpty()) {
                    type = xml.attributes().value(QLatin1String("epub:type")).toString();
                }
                if (type.split(QLatin1Char(' '), Qt::SkipEmptyParts).contains(QLatin1String("toc"))) {
                    inToc = true;
                    tocDepth = depth;
                }
            } else if (inToc && name == QLatin1String("a")) {
                const QString href = xml.attributes().value(QLatin1String("href")).toString();
                const QString label = xml.readElementText(QXmlStreamReader::IncludeChildElements).simplified();
                --depth; // readElementText() consumed the matching EndElement
                if (!href.isEmpty()) {
                    entries.append({href, label});
                }
            }
        } else if (token == QXmlStreamReader::EndElement) {
            if (inToc && depth == tocDepth && xml.name() == QLatin1String("nav")) {
                inToc = false;
            }
            --depth;
        }
    }
    return entries;
}

int wordCountOf(const QString &text)
{
    static const QRegularExpression ws(QStringLiteral("\\s+"));
    if (text.trimmed().isEmpty()) {
        return 0;
    }
    return static_cast<int>(text.split(ws, Qt::SkipEmptyParts).size());
}

/** One resolved table-of-contents entry: which spine document it targets, the
 *  in-document `#fragment` (may be empty) and its display label. */
struct TocEntry {
    QString path;     // normalised archive path, no fragment
    QString fragment; // id/name after '#', or empty
    QString label;
};

/** Splits a TOC href into (archive path, fragment), resolving it against the
 *  TOC file's own directory. */
TocEntry resolveTocHref(const QString &tocDir, const QString &href, const QString &label)
{
    QString fragment;
    const int hash = href.indexOf(QLatin1Char('#'));
    if (hash >= 0) {
        fragment = QString::fromUtf8(QByteArray::fromPercentEncoding(href.mid(hash + 1).toUtf8()));
    }
    return TocEntry{archivePath(tocDir, href), fragment, label};
}

/** First `<h1>`/`<h2>` text in an HTML fragment, flattened to plain text. */
QString firstHeading(const QString &html)
{
    static const QRegularExpression re(
        QStringLiteral("<h[12][^>]*>(.*?)</h[12]>"),
        QRegularExpression::CaseInsensitiveOption | QRegularExpression::DotMatchesEverythingOption);
    const auto match = re.match(html);
    if (!match.hasMatch()) {
        return {};
    }
    return HtmlText::decodeEntities(HtmlText::stripTags(match.captured(1))).simplified();
}

// Front-matter classification. `startWord` for the first spine entry that is
// real body text -- cover / copyright / a short contents page skipped.
constexpr int kMinRealChapterWords = 150;

// An unmistakable "the body starts here" heading: "Part II", "Prologue",
// "Chapter 4", or a bare numbered heading like "1. The Madness Years".
const QRegularExpression &realChapterLabelRe()
{
    static const QRegularExpression re(
        QStringLiteral("^((chapter|part|prologue|introduction|book)\\b|(chapter\\s+)?[0-9]+[.:)\\s])"),
        QRegularExpression::CaseInsensitiveOption);
    return re;
}

// Common front-matter section names (matched whole, case-insensitively).
const QRegularExpression &frontMatterLabelRe()
{
    static const QRegularExpression re(
        QStringLiteral("^(cover|title\\s*page|half[- ]?title|copyright( notice)?|colophon|contents|toc|"
                       "table of contents|dedication|epigraph|acknowledge?ments?|about the author|"
                       "about the translator|also by|by the same author|other books by.*|praise for.*|"
                       "list of characters|characters|dramatis personae|cast of characters|maps?|"
                       "family tree|chronology|timeline|note on the (text|translation))$"),
        QRegularExpression::CaseInsensitiveOption);
    return re;
}

// --- DOCX ------------------------------------------------------------------

QString docxDocumentToText(const QByteArray &documentXml)
{
    QXmlStreamReader xml(documentXml);
    QString out;
    QString paragraph;
    bool inRun = false;

    while (!xml.atEnd()) {
        switch (xml.readNext()) {
        case QXmlStreamReader::StartElement: {
            const auto name = xml.name();
            if (name == QLatin1String("r")) {
                inRun = true;
            } else if (name == QLatin1String("t")) {
                paragraph += xml.readElementText();
            } else if (inRun && name == QLatin1String("tab")) {
                paragraph += QLatin1Char('\t');
            } else if (inRun && (name == QLatin1String("br") || name == QLatin1String("cr"))) {
                paragraph += QLatin1Char('\n');
            }
            break;
        }
        case QXmlStreamReader::EndElement: {
            const auto name = xml.name();
            if (name == QLatin1String("r")) {
                inRun = false;
            } else if (name == QLatin1String("p")) {
                const QString trimmed = paragraph.trimmed();
                if (!trimmed.isEmpty()) {
                    if (!out.isEmpty()) {
                        out += QStringLiteral("\n\n");
                    }
                    out += trimmed;
                }
                paragraph.clear();
            }
            break;
        }
        default:
            break;
        }
    }
    return out;
}

QString corePropertiesTitle(const QByteArray &coreXml)
{
    QXmlStreamReader xml(coreXml);
    while (!xml.atEnd()) {
        if (xml.readNext() == QXmlStreamReader::StartElement
            && xml.name() == QLatin1String("title")) {
            return xml.readElementText().trimmed();
        }
    }
    return {};
}

} // namespace

namespace DocumentExtractor {

std::optional<ExtractedArticle> extractEpub(const QByteArray &bytes, QString *error,
                                            QVector<Chapter> *chapters,
                                            int *firstRealChapterStartWord,
                                            const ZipLimits &limits)
{
    if (chapters) {
        chapters->clear();
    }
    if (firstRealChapterStartWord) {
        *firstRealChapterStartWord = 0;
    }

    ZipReader zip(bytes);
    if (!zip.ok()) {
        return failWith(error, QStringLiteral("Not a valid ZIP/EPUB archive."));
    }
    if (!zip.fits(limits)) {
        return failWith(error, QStringLiteral("This EPUB is too large to open once unpacked."));
    }

    const QByteArray container = zip.read(QStringLiteral("META-INF/container.xml"));
    if (container.isEmpty()) {
        return failWith(error, QStringLiteral("Not an EPUB: META-INF/container.xml is missing."));
    }

    const QString opfPath = firstRootfilePath(container);
    if (opfPath.isEmpty()) {
        return failWith(error, QStringLiteral("EPUB container.xml lists no rootfile."));
    }

    const QByteArray opfXml = zip.read(opfPath);
    if (opfXml.isEmpty()) {
        return failWith(error, QStringLiteral("EPUB package file not found: %1").arg(opfPath));
    }

    const OpfPackage package = parseOpf(opfXml);
    const QString opfDir = parentDir(opfPath);

    // --- Locate and parse the table of contents (EPUB3 nav, else EPUB2 NCX) ---
    QVector<TocEntry> tocEntries; // document order, fragments kept
    {
        QString navId;
        for (auto it = package.propertiesById.constBegin(); it != package.propertiesById.constEnd(); ++it) {
            if (it.value().split(QLatin1Char(' '), Qt::SkipEmptyParts).contains(QLatin1String("nav"))) {
                navId = it.key();
                break;
            }
        }
        QString ncxId = package.spineTocIdref;
        if (ncxId.isEmpty()) {
            for (auto it = package.mediaTypeById.constBegin(); it != package.mediaTypeById.constEnd(); ++it) {
                if (it.value() == QLatin1String("application/x-dtbncx+xml")) {
                    ncxId = it.key();
                    break;
                }
            }
        }

        QList<QPair<QString, QString>> rawEntries;
        QString tocDir;
        if (!navId.isEmpty() && !package.hrefById.value(navId).isEmpty()) {
            const QString navPath = archivePath(opfDir, package.hrefById.value(navId));
            rawEntries = parseNav(zip.read(navPath));
            tocDir = parentDir(navPath);
        }
        if (rawEntries.isEmpty() && !ncxId.isEmpty() && !package.hrefById.value(ncxId).isEmpty()) {
            const QString ncxPath = archivePath(opfDir, package.hrefById.value(ncxId));
            rawEntries = parseNcx(zip.read(ncxPath));
            tocDir = parentDir(ncxPath);
        }
        for (const auto &entry : rawEntries) {
            tocEntries.append(resolveTocHref(tocDir, entry.first, entry.second));
        }
    }

    // --- Walk the spine, flattening each document and noting where it starts --
    QStringList chapterTexts;
    QHash<QString, int> fileStartWord;               // spine path -> word index of its first word
    QHash<QString, QHash<QString, int>> fileAnchors; // spine path -> (#fragment -> word offset within the file)
    QVector<QPair<QString, QString>> spineDocs;      // (path, firstHeading), spine order
    int runningWordCount = 0;

    for (const QString &idref : package.spine) {
        const QString href = package.hrefById.value(idref);
        if (href.isEmpty()) {
            continue;
        }
        const QString mediaType = package.mediaTypeById.value(idref);
        if (!mediaType.isEmpty() && !mediaType.contains(QLatin1String("html"))) {
            continue; // images, css, fonts, ...
        }

        const QString entryPath = archivePath(opfDir, href);
        if (fileStartWord.contains(entryPath)) {
            continue; // a repeated spine entry would multiply the text
        }
        QByteArray chapterBytes = zip.read(entryPath);
        if (chapterBytes.isEmpty()) {
            chapterBytes = zip.read(href); // last-ditch: href as-is
        }
        if (chapterBytes.isEmpty()) {
            continue;
        }

        const QString html = QString::fromUtf8(chapterBytes);
        QHash<QString, int> anchors;
        const QString plain = HtmlText::toPlainText(html, &anchors).trimmed();
        if (plain.isEmpty()) {
            continue;
        }

        fileStartWord.insert(entryPath, runningWordCount);
        fileAnchors.insert(entryPath, anchors);
        spineDocs.append({entryPath, firstHeading(html)});
        chapterTexts.append(plain);
        runningWordCount += wordCountOf(plain);
    }

    const QString text = chapterTexts.join(QStringLiteral("\n\n")).trimmed();
    if (text.isEmpty()) {
        return failWith(error, QStringLiteral("EPUB contains no readable text."));
    }
    const int totalWords = runningWordCount;

    // --- Chapter markers: one per TOC entry (resolving #fragments to a word
    //     position), falling back to one per spine document when there is no
    //     usable TOC. -----------------------------------------------------------
    QVector<Chapter> chapterList;
    for (const TocEntry &entry : tocEntries) {
        const auto startIt = fileStartWord.constFind(entry.path);
        if (startIt == fileStartWord.constEnd()) {
            continue; // points at something not in the readable spine
        }
        int startWordForEntry = startIt.value();
        if (!entry.fragment.isEmpty()) {
            startWordForEntry += fileAnchors.value(entry.path).value(entry.fragment, 0);
        }
        startWordForEntry = std::clamp(startWordForEntry, 0, totalWords);
        chapterList.append(Chapter{entry.label.trimmed(), startWordForEntry});
    }
    std::stable_sort(chapterList.begin(), chapterList.end(),
                     [](const Chapter &a, const Chapter &b) { return a.startWord < b.startWord; });
    // Drop entries that resolved to the same position (fragment missing, or two
    // TOC rows in one short section) -- keep the first label.
    {
        QVector<Chapter> deduped;
        for (const Chapter &chapter : chapterList) {
            if (!deduped.isEmpty() && deduped.last().startWord == chapter.startWord) {
                continue;
            }
            deduped.append(chapter);
        }
        chapterList = deduped;
    }
    if (chapterList.isEmpty()) {
        int n = 0;
        for (const auto &doc : spineDocs) {
            const QString title = doc.second.isEmpty()
                ? QStringLiteral("Chapter %1").arg(n + 1) : doc.second;
            chapterList.append(Chapter{title, fileStartWord.value(doc.first)});
            ++n;
        }
    }

    // --- Skip front matter: find where the real reading should start ----------
    // Pass 1: the first entry that unmistakably names a chapter or part.
    int startWord = -1;
    for (const Chapter &chapter : chapterList) {
        if (realChapterLabelRe().match(chapter.title).hasMatch()) {
            startWord = chapter.startWord;
            break;
        }
    }
    // Pass 2 (no clear chapter heading anywhere): first substantial section
    // that isn't recognisable front matter.
    if (startWord < 0) {
        startWord = 0;
        for (int i = 0; i < chapterList.size(); ++i) {
            const int span = (i + 1 < chapterList.size() ? chapterList.at(i + 1).startWord : totalWords)
                - chapterList.at(i).startWord;
            if (frontMatterLabelRe().match(chapterList.at(i).title).hasMatch()
                || span < kMinRealChapterWords) {
                continue;
            }
            startWord = chapterList.at(i).startWord;
            break;
        }
    }

    if (chapters) {
        *chapters = chapterList;
    }
    if (firstRealChapterStartWord) {
        *firstRealChapterStartWord = startWord;
    }
    if (error) {
        error->clear();
    }
    return ExtractedArticle{package.title, text};
}

std::optional<ExtractedArticle> extractDocx(const QByteArray &bytes, QString *error,
                                            const ZipLimits &limits)
{
    ZipReader zip(bytes);
    if (!zip.ok()) {
        return failWith(error, QStringLiteral("Not a valid ZIP/DOCX archive."));
    }
    if (!zip.fits(limits)) {
        return failWith(error, QStringLiteral("This DOCX is too large to open once unpacked."));
    }

    const QByteArray documentXml = zip.read(QStringLiteral("word/document.xml"));
    if (documentXml.isEmpty()) {
        return failWith(error, QStringLiteral("Not a DOCX: word/document.xml is missing."));
    }

    const QString text = docxDocumentToText(documentXml).trimmed();
    if (text.isEmpty()) {
        return failWith(error, QStringLiteral("DOCX contains no readable text."));
    }

    QString title;
    const QByteArray coreXml = zip.read(QStringLiteral("docProps/core.xml"));
    if (!coreXml.isEmpty()) {
        title = corePropertiesTitle(coreXml);
    }

    if (error) {
        error->clear();
    }
    return ExtractedArticle{title, text};
}

} // namespace DocumentExtractor
