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

QString toPlainText(const QString &html)
{
    static const QRegularExpression wsRe(QStringLiteral("\\s"));

    QString out;
    out.reserve(html.size());

    const int n = html.length();
    int pos = 0;

    while (pos < n) {
        const int lt = html.indexOf(QLatin1Char('<'), pos);
        if (lt < 0) {
            out += QStringView{html}.mid(pos);
            break;
        }
        out += QStringView{html}.mid(pos, lt - pos);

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

        if (blockTags().contains(name)) {
            out += QLatin1Char('\n');
        }
    }

    out = decodeEntities(out);
    out.replace(QRegularExpression(QStringLiteral("[^\\S\\n]+")), QStringLiteral(" "));
    out.replace(QRegularExpression(QStringLiteral(" *\\n *")), QStringLiteral("\n"));
    out.replace(QRegularExpression(QStringLiteral("\\n{2,}")), QStringLiteral("\n\n"));
    return out.trimmed();
}

} // namespace HtmlText
