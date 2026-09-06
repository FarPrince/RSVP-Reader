#pragma once

#include <QString>

struct ExtractedArticle {
    QString title;
    QString text;
};

/**
 * Heuristic "readability" extraction: NOT a full HTML5/DOM parser or a port
 * of Mozilla Readability. It does a single left-to-right scan of the markup,
 * skipping script/style/nav/header/footer/aside content outright, and groups
 * surviving `<p>` text by the nearest enclosing block-ish container
 * (div/section/article/main/body/list) to guess which container is the
 * actual article body -- the one whose paragraphs carry the most text.
 *
 * Good enough for most article pages; expected to occasionally mis-pick on
 * unusual layouts, and it does not decode numeric HTML entities (&#NNN;).
 */
namespace ArticleExtractor {

ExtractedArticle extract(const QString &html);

} // namespace ArticleExtractor
