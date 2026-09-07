#pragma once

#include <optional>

#include <QString>

#include "ArticleExtractor.h" // ExtractedArticle

/**
 * Runs a page through the bundled `go-readability` CLI (readeck/go-readability,
 * a line-by-line port of Mozilla's Readability.js) instead of the in-tree
 * heuristic ArticleExtractor.
 *
 * The binary is built from source at build time and installed to
 * `<prefix>/libexec/rsvp-reader/go-readability`; run() also looks next to the
 * executable (dev builds) and on PATH. Any failure -- binary missing, non-zero
 * exit, timeout, empty output -- returns std::nullopt so callers fall back to
 * ArticleExtractor.
 */
namespace ExternalReadability {

std::optional<ExtractedArticle> run(const QString &html);

/** Absolute path to the resolved binary, or an empty string if none was found.
 *  Resolved once and cached. */
QString binaryPath();

} // namespace ExternalReadability
