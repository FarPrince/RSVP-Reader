#include "ArticleExtractor.h"

#include <QHash>
#include <QRegularExpression>
#include <QSet>
#include <QVector>

namespace {

constexpr int kMinParagraphLength = 20;

const QSet<QString> &skipTags()
{
    static const QSet<QString> tags = {
        QStringLiteral("script"), QStringLiteral("style"),  QStringLiteral("nav"),
        QStringLiteral("header"), QStringLiteral("footer"), QStringLiteral("aside"),
        QStringLiteral("noscript"), QStringLiteral("iframe"), QStringLiteral("svg"),
        QStringLiteral("form"),
    };
    return tags;
}

const QSet<QString> &containerTags()
{
    static const QSet<QString> tags = {
        QStringLiteral("div"), QStringLiteral("section"), QStringLiteral("article"),
        QStringLiteral("main"), QStringLiteral("body"), QStringLiteral("ul"), QStringLiteral("ol"),
    };
    return tags;
}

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

QString extractTitle(const QString &html)
{
    static const QRegularExpression titleRe(
        QStringLiteral("<title[^>]*>(.*?)</title>"),
        QRegularExpression::CaseInsensitiveOption | QRegularExpression::DotMatchesEverythingOption);
    const auto match = titleRe.match(html);
    if (!match.hasMatch()) {
        return QString();
    }
    return decodeEntities(stripTags(match.captured(1))).trimmed();
}

struct ParagraphInfo {
    QString text;
    int containerId = 0;
};

} // namespace

namespace ArticleExtractor {

ExtractedArticle extract(const QString &html)
{
    const QString title = extractTitle(html);

    QVector<ParagraphInfo> paragraphs;
    QHash<int, int> containerScore;
    QVector<int> containerStack;
    int nextContainerId = 1;
    containerStack.append(0); // implicit root container

    const int n = html.length();
    int pos = 0;

    while (pos < n) {
        const int lt = html.indexOf(QLatin1Char('<'), pos);
        if (lt < 0) {
            break;
        }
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
        const bool selfClosing = rawTag.endsWith(QLatin1Char('/'));
        if (selfClosing) {
            rawTag.chop(1);
        }

        const int spaceIdx = rawTag.indexOf(QLatin1Char(' '));
        const QString tagName = (spaceIdx >= 0 ? rawTag.left(spaceIdx) : rawTag).trimmed().toLower();
        if (tagName.isEmpty()) {
            continue;
        }

        if (!closing && skipTags().contains(tagName)) {
            const QString closeTag = QStringLiteral("</%1>").arg(tagName);
            const int closeIdx = html.indexOf(closeTag, pos, Qt::CaseInsensitive);
            pos = (closeIdx >= 0) ? closeIdx + closeTag.length() : n;
            continue;
        }

        if (tagName == QLatin1String("p")) {
            if (!closing) {
                const int closeIdx = html.indexOf(QStringLiteral("</p>"), pos, Qt::CaseInsensitive);
                const QString inner = (closeIdx >= 0) ? html.mid(pos, closeIdx - pos) : html.mid(pos);
                pos = (closeIdx >= 0) ? closeIdx + 4 : n;

                const QString text = decodeEntities(stripTags(inner)).simplified();
                if (text.length() >= kMinParagraphLength) {
                    const int containerId = containerStack.last();
                    paragraphs.append({text, containerId});
                    containerScore[containerId] += text.length();
                }
            }
            continue;
        }

        if (containerTags().contains(tagName)) {
            if (!closing && !selfClosing) {
                containerStack.append(nextContainerId++);
            } else if (closing && containerStack.size() > 1) {
                containerStack.removeLast();
            }
        }
    }

    int bestContainer = 0;
    int bestScore = -1;
    for (auto it = containerScore.constBegin(); it != containerScore.constEnd(); ++it) {
        if (it.value() > bestScore) {
            bestScore = it.value();
            bestContainer = it.key();
        }
    }

    QStringList bestParts;
    QStringList allParts;
    for (const auto &paragraph : paragraphs) {
        allParts.append(paragraph.text);
        if (paragraph.containerId == bestContainer) {
            bestParts.append(paragraph.text);
        }
    }

    QString bodyText = bestParts.join(QStringLiteral("\n\n"));
    if (bodyText.trimmed().isEmpty()) {
        bodyText = allParts.join(QStringLiteral("\n\n"));
    }
    if (bodyText.trimmed().isEmpty()) {
        bodyText = decodeEntities(stripTags(html)).simplified();
    }

    return {title, bodyText};
}

} // namespace ArticleExtractor
