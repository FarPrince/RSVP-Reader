#pragma once

#include <QRegularExpression>
#include <QString>

/** A saved (or in-progress) piece of text in the reading library/history. */
struct ReadingSession {
    qint64 id = 0;
    QString title;
    QString sourceUrl;
    QString text;
    qint64 createdAtEpochMillis = 0;
    int lastChunkIndex = 0;
    /** Table of contents as a JSON array string (`[{title,startWord}]`); empty
     *  for plain text / articles. QML parses it with JSON.parse(). */
    QString chaptersJson;
    /** Global word index the reader should start at for a fresh open (past an
     *  EPUB's front matter); 0 otherwise. */
    int firstChapterStartWord = 0;

    int wordCount() const
    {
        const QString trimmed = text.trimmed();
        if (trimmed.isEmpty()) {
            return 0;
        }
        static const QRegularExpression whitespace(QStringLiteral("\\s+"));
        return trimmed.split(whitespace, Qt::SkipEmptyParts).size();
    }
};
