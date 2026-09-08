#include "RsvpTokenizer.h"

#include <QRegularExpression>
#include <QStringList>
#include <algorithm>

namespace {

const QRegularExpression &paragraphSplitRegex()
{
    static const QRegularExpression re(QStringLiteral("\\r?\\n\\s*\\r?\\n"));
    return re;
}

const QRegularExpression &whitespaceSplitRegex()
{
    static const QRegularExpression re(QStringLiteral("\\s+"));
    return re;
}

bool isSentenceEndChar(QChar c)
{
    return c == QLatin1Char('.') || c == QLatin1Char('!') || c == QLatin1Char('?');
}

bool isSoftPauseChar(QChar c)
{
    return c == QLatin1Char(',') || c == QLatin1Char(';') || c == QLatin1Char(':');
}

} // namespace

namespace RsvpTokenizer {

int computeOrpIndex(const QString &word)
{
    if (word.isEmpty()) {
        return 0;
    }
    const int len = word.length();
    int pivot;
    if (len <= 1) {
        pivot = 0;
    } else if (len <= 5) {
        pivot = 1;
    } else if (len <= 9) {
        pivot = 2;
    } else if (len <= 13) {
        pivot = 3;
    } else {
        pivot = 4;
    }
    return std::min(pivot, std::max(0, len - 1));
}

QList<RsvpChunk> tokenize(const QString &text, const RsvpSettings &settings)
{
    QList<RsvpChunk> chunks;

    QStringList paragraphs;
    for (const QString &raw : text.split(paragraphSplitRegex())) {
        const QString trimmed = raw.trimmed();
        if (!trimmed.isEmpty()) {
            paragraphs.append(trimmed);
        }
    }
    if (paragraphs.isEmpty()) {
        return chunks;
    }

    int globalWordIndex = 0;

    for (int pIndex = 0; pIndex < paragraphs.size(); ++pIndex) {
        const QStringList words = paragraphs.at(pIndex).split(whitespaceSplitRegex(), Qt::SkipEmptyParts);

        int i = 0;
        while (i < words.size()) {
            const int end = std::min(i + settings.chunkSize, static_cast<int>(words.size()));
            QStringList group;
            group.reserve(end - i);
            for (int w = i; w < end; ++w) {
                group.append(words.at(w));
            }
            const QString displayText = group.join(QLatin1Char(' '));
            const bool isLastGroupInParagraph = end >= words.size();

            double delayMillis = settings.baseDelayMillisPerWord() * group.size();

            QString trimmedLast = group.last();
            while (!trimmedLast.isEmpty() && trimmedLast.back().isSpace()) {
                trimmedLast.chop(1);
            }
            bool endsSentence = false;
            if (!trimmedLast.isEmpty()) {
                const QChar trailingChar = trimmedLast.back();
                if (isSentenceEndChar(trailingChar)) {
                    delayMillis *= settings.sentenceEndPauseMultiplier;
                    endsSentence = true;
                } else if (isSoftPauseChar(trailingChar)) {
                    delayMillis *= settings.commaPauseMultiplier;
                }
            }

            int longestWordLength = 0;
            for (const QString &w : group) {
                longestWordLength = std::max(longestWordLength, static_cast<int>(w.length()));
            }
            if (longestWordLength > settings.longWordThreshold) {
                delayMillis += (longestWordLength - settings.longWordThreshold) * settings.longWordExtraMillisPerChar;
            }

            if (isLastGroupInParagraph && pIndex < paragraphs.size() - 1) {
                delayMillis *= settings.paragraphPauseMultiplier;
            }

            RsvpChunk chunk;
            chunk.displayText = displayText;
            // Pivot on the first word of the group, not the whole joined chunk:
            // a fixed on-screen pivot column reads best when it tracks the start
            // of a multi-word flash rather than drifting into the middle of it.
            chunk.orpIndex = computeOrpIndex(group.first());
            chunk.delayMillis = std::max<qint64>(1, static_cast<qint64>(delayMillis));
            chunk.isParagraphEnd = isLastGroupInParagraph;
            chunk.isSentenceEnd = endsSentence;
            chunk.wordStart = globalWordIndex;
            chunk.wordCount = group.size();
            chunks.append(chunk);

            globalWordIndex += group.size();
            i += settings.chunkSize;
        }
    }

    return chunks;
}

} // namespace RsvpTokenizer
