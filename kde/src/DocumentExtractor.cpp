#include "DocumentExtractor.h"

#include <cstring>

#include <QHash>
#include <QList>
#include <QPair>
#include <QStringList>
#include <QUrl>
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
    QStringList spine; // idrefs, in reading order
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
            }
        } else if (name == QLatin1String("itemref")) {
            const QString idref = xml.attributes().value(QLatin1String("idref")).toString();
            if (!idref.isEmpty()) {
                package.spine.append(idref);
            }
        }
    }
    return package;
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

std::optional<ExtractedArticle> extractEpub(const QByteArray &bytes, QString *error)
{
    ZipReader zip(bytes);
    if (!zip.ok()) {
        return failWith(error, QStringLiteral("Not a valid ZIP/EPUB archive."));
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
    const int lastSlash = opfPath.lastIndexOf(QLatin1Char('/'));
    const QString opfDir = lastSlash >= 0 ? opfPath.left(lastSlash) : QString();

    QStringList chapters;
    for (const QString &idref : package.spine) {
        const QString href = package.hrefById.value(idref);
        if (href.isEmpty()) {
            continue;
        }
        const QString mediaType = package.mediaTypeById.value(idref);
        if (!mediaType.isEmpty() && !mediaType.contains(QLatin1String("html"))) {
            continue; // images, css, fonts, ...
        }

        QString entryPath = opfDir.isEmpty() ? href : opfDir + QLatin1Char('/') + href;
        entryPath = normalizePath(QUrl::fromPercentEncoding(entryPath.toUtf8()));
        const int hashIdx = entryPath.indexOf(QLatin1Char('#'));
        if (hashIdx >= 0) {
            entryPath = entryPath.left(hashIdx);
        }

        QByteArray chapterBytes = zip.read(entryPath);
        if (chapterBytes.isEmpty()) {
            chapterBytes = zip.read(href); // last-ditch: href as-is
        }
        if (chapterBytes.isEmpty()) {
            continue;
        }

        const QString plain = HtmlText::toPlainText(QString::fromUtf8(chapterBytes)).trimmed();
        if (!plain.isEmpty()) {
            chapters.append(plain);
        }
    }

    const QString text = chapters.join(QStringLiteral("\n\n")).trimmed();
    if (text.isEmpty()) {
        return failWith(error, QStringLiteral("EPUB contains no readable text."));
    }

    if (error) {
        error->clear();
    }
    return ExtractedArticle{package.title, text};
}

std::optional<ExtractedArticle> extractDocx(const QByteArray &bytes, QString *error)
{
    ZipReader zip(bytes);
    if (!zip.ok()) {
        return failWith(error, QStringLiteral("Not a valid ZIP/DOCX archive."));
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
