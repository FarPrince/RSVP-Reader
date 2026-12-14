#pragma once

#include <optional>

#include <QByteArray>
#include <QString>
#include <QVector>

#include "ArticleExtractor.h" // ExtractedArticle
#include "Chapter.h"

/**
 * Pulls readable text out of EPUB and DOCX files. Both formats are ZIP
 * containers of XML: EPUB is a set of XHTML chapters listed by an OPF package
 * file, DOCX is a single `word/document.xml`. The ZIP step uses the vendored
 * miniz (src/third_party); the XML step uses QXmlStreamReader.
 *
 * Output paragraphs are separated by blank lines so RsvpTokenizer applies its
 * paragraph pause between them. On failure the functions return std::nullopt
 * and, if `error` is non-null, write a human-readable reason into it.
 */
namespace DocumentExtractor {

/** Caps on the unpacked size of an archive, so a zip bomb is refused instead of extracted. */
struct ZipLimits {
    quint64 maxEntryBytes = 50ULL * 1024 * 1024;
    quint64 maxTotalBytes = 200ULL * 1024 * 1024;
};

/**
 * Extract an EPUB's readable text.
 *
 * The optional trailing out-params (same nullable-pointer convention as
 * `error`) surface its structure:
 *  - `chapters` receives one entry per spine document that yielded text, its
 *    `startWord` a global word index into the returned `text`.
 *  - `firstRealChapterStartWord` receives the word index of the first entry
 *    that looks like real body content (front matter -- cover, copyright,
 *    dedication, a too-short TOC page -- skipped), or 0 if none stands out.
 */
std::optional<ExtractedArticle> extractEpub(const QByteArray &bytes,
                                            QString *error = nullptr,
                                            QVector<Chapter> *chapters = nullptr,
                                            int *firstRealChapterStartWord = nullptr,
                                            const ZipLimits &limits = {});
std::optional<ExtractedArticle> extractDocx(const QByteArray &bytes, QString *error = nullptr,
                                            const ZipLimits &limits = {});

} // namespace DocumentExtractor
