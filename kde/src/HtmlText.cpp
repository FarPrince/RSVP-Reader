#include "HtmlText.h"

#include <QRegularExpression>
#include <QSet>

namespace {

const QSet<QString> &blockTags()
{
    static const QSet<QString> tags = {
        QStringLiteral("p"),          QStringLiteral("div"),        QStringLiteral("section"),
        QStringLiteral("article"),    QStringLiteral("header"),     QStringLiteral("footer"),
        QStringLiteral("aside"),      QStringLiteral("main"),       QStringLiteral("body"),
        QStringLiteral("h1"),         QStringLiteral("h2"),         QStringLiteral("h3"),
        QStringLiteral("h4"),         QStringLiteral("h5"),         QStringLiteral("h6"),
        QStringLiteral("li"),         QStringLiteral("ul"),         QStringLiteral("ol"),
        QStringLiteral("dl"),         QStringLiteral("dd"),         QStringLiteral("dt"),
        QStringLiteral("blockquote"), QStringLiteral("pre"),        QStringLiteral("figure"),
        QStringLiteral("figcaption"), QStringLiteral("table"),      QStringLiteral("tr"),
        QStringLiteral("hr"),         QStringLiteral("br"),
    };
    return tags;
}

const QSet<QString> &dropTags()
{
    static const QSet<QString> tags = {
        QStringLiteral("script"), QStringLiteral("style"), QStringLiteral("noscript"),
        QStringLiteral("head"),   QStringLiteral("title"),
    };
    return tags;
}

/** Value of `attr` in a raw tag body (`img src="x" alt='y'`), quote styles and
 *  bare values handled; empty if absent. */
QString attrValue(const QString &rawTag, QLatin1String attr)
{
    const QRegularExpression re(
        QStringLiteral("\\b%1\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))").arg(attr),
        QRegularExpression::CaseInsensitiveOption);
    const auto match = re.match(rawTag);
    if (!match.hasMatch()) {
        return {};
    }
    for (int group = 1; group <= 3; ++group) {
        if (!match.captured(group).isNull()) {
            return match.captured(group);
        }
    }
    return {};
}

} // namespace

namespace HtmlText {

QString stripTags(const QString &htmlFragment)
{
    static const QRegularExpression tagRe(QStringLiteral("<[^>]*>"));
    QString result = htmlFragment;
    result.remove(tagRe);
    return result;
}

QString decodeEntities(const QString &input)
{
    QString s = input;
    s.replace(QStringLiteral("&nbsp;"), QStringLiteral(" "));
    s.replace(QStringLiteral("&amp;"), QStringLiteral("&"));
    s.replace(QStringLiteral("&lt;"), QStringLiteral("<"));
    s.replace(QStringLiteral("&gt;"), QStringLiteral(">"));
    s.replace(QStringLiteral("&quot;"), QStringLiteral("\""));
    s.replace(QStringLiteral("&#39;"), QStringLiteral("'"));
    s.replace(QStringLiteral("&apos;"), QStringLiteral("'"));
    return s;
}

QString toPlainText(const QString &html, QHash<QString, int> *anchorWordOffsets)
{
    static const QRegularExpression wsRe(QStringLiteral("\\s"));

    QString out;
    out.reserve(html.size());

    const int n = html.length();
    int pos = 0;

    // Running count of whitespace-delimited words emitted so far, maintained
    // only when a caller wants anchor offsets (free otherwise).
    int wordCount = 0;
    bool inWord = false;
    const auto countWords = [&](QStringView run) {
        for (const QChar c : run) {
            if (c.isSpace()) {
                inWord = false;
            } else if (!inWord) {
                inWord = true;
                ++wordCount;
            }
        }
    };

    while (pos < n) {
        const int lt = html.indexOf(QLatin1Char('<'), pos);
        if (lt < 0) {
            const QStringView tail = QStringView{html}.mid(pos);
            if (anchorWordOffsets) {
                countWords(tail);
            }
            out += tail;
            break;
        }
        const QStringView run = QStringView{html}.mid(pos, lt - pos);
        if (anchorWordOffsets) {
            countWords(run);
        }
        out += run;

        const int gt = html.indexOf(QLatin1Char('>'), lt);
        if (gt < 0) {
            break;
        }

        QString rawTag = html.mid(lt + 1, gt - lt - 1).trimmed();
        pos = gt + 1;

        if (rawTag.startsWith(QLatin1Char('!')) || rawTag.startsWith(QLatin1Char('?'))) {
            continue; // comment / doctype / processing instruction
        }

        const bool closing = rawTag.startsWith(QLatin1Char('/'));
        if (closing) {
            rawTag.remove(0, 1);
        }
        if (rawTag.endsWith(QLatin1Char('/'))) {
            rawTag.chop(1);
        }

        const int spaceIdx = rawTag.indexOf(wsRe);
        const QString name = (spaceIdx >= 0 ? rawTag.left(spaceIdx) : rawTag).trimmed().toLower();
        if (name.isEmpty()) {
            continue;
        }

        if (!closing && dropTags().contains(name)) {
            const QString closeTag = QStringLiteral("</%1>").arg(name);
            const int closeIdx = html.indexOf(closeTag, pos, Qt::CaseInsensitive);
            pos = (closeIdx >= 0) ? closeIdx + closeTag.length() : n;
            continue;
        }

        if (anchorWordOffsets && !closing) {
            const QString id = attrValue(rawTag, QLatin1String("id"));
            if (!id.isEmpty() && !anchorWordOffsets->contains(id)) {
                anchorWordOffsets->insert(id, wordCount);
            }
            if (name == QLatin1String("a")) {
                const QString anchorName = attrValue(rawTag, QLatin1String("name"));
                if (!anchorName.isEmpty() && !anchorWordOffsets->contains(anchorName)) {
                    anchorWordOffsets->insert(anchorName, wordCount);
                }
            }
        }

        if (blockTags().contains(name)) {
            out += QLatin1Char('\n');
            inWord = false; // a block boundary is a word separator for the count
        }
    }

    out = decodeEntities(out);
    out.replace(QRegularExpression(QStringLiteral("[^\\S\\n]+")), QStringLiteral(" "));
    out.replace(QRegularExpression(QStringLiteral(" *\\n *")), QStringLiteral("\n"));
    out.replace(QRegularExpression(QStringLiteral("\\n{2,}")), QStringLiteral("\n\n"));
    return out.trimmed();
}

} // namespace HtmlText
