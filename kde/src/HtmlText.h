#pragma once

#include <QHash>
#include <QString>

/**
 * Small shared HTML-to-text helpers, factored out of ArticleExtractor so the
 * EPUB/DOCX path in DocumentExtractor can reuse them.
 *
 * These are deliberately not a real HTML parser: stripTags() is a regex tag
 * removal, decodeEntities() only knows the handful of named entities that show
 * up in practice, and toPlainText() is a single left-to-right scan that inserts
 * a blank line between block-level elements so the RSVP tokenizer still sees
 * paragraph boundaries.
 */
namespace HtmlText {

/** Removes every `<...>` tag, leaving the text between them untouched. */
QString stripTags(const QString &htmlFragment);

/** Decodes the common named entities (`&amp;`, `&nbsp;`, `&#39;`, ...). Numeric
 *  entities other than `&#39;` are left as-is, matching the historical
 *  ArticleExtractor behaviour. */
QString decodeEntities(const QString &input);

/** Flattens an HTML/XHTML document (or fragment) to plain text. Block-level
 *  element boundaries become blank lines; `<br>` becomes a single newline;
 *  `<script>`/`<style>`/`<head>` content is dropped; runs of spaces collapse.
 *
 *  If `anchorWordOffsets` is non-null it is filled with `id`/`<a name>` ->
 *  count-of-plain-text-words-before-that-element, so a caller can turn an
 *  `href="file.xhtml#anchor"` into a word position. First writer wins per key. */
QString toPlainText(const QString &html, QHash<QString, int> *anchorWordOffsets = nullptr);

} // namespace HtmlText
