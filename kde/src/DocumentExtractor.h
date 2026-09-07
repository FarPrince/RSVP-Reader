#pragma once

#include <optional>

#include <QByteArray>
#include <QString>

#include "ArticleExtractor.h" // ExtractedArticle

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

std::optional<ExtractedArticle> extractEpub(const QByteArray &bytes, QString *error = nullptr);
std::optional<ExtractedArticle> extractDocx(const QByteArray &bytes, QString *error = nullptr);

} // namespace DocumentExtractor
