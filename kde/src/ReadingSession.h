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
    /** RsvpEngine::currentCharOffset() at the last save -- chunk-size-
     *  independent, unlike lastChunkIndex, so changing "word(s) per flash"
     *  between sessions can't land a resume on the wrong chunk. -1 = not yet
     *  saved with a char offset (a row from before this field existed). */
    int lastCharOffset = -1;

    /** Cached on first call -- `text` never changes after a session is
     *  created, but this is read on every LibraryModel::data() call for
     *  WordCountRole (every row bind/repaint), and a regex split over a
     *  whole book's text is not something to redo that often. */
    int wordCount() const
    {
        if (m_wordCount < 0) {
            const QString trimmed = text.trimmed();
            if (trimmed.isEmpty()) {
                m_wordCount = 0;
            } else {
                static const QRegularExpression whitespace(QStringLiteral("\\s+"));
                m_wordCount = trimmed.split(whitespace, Qt::SkipEmptyParts).size();
            }
        }
        return m_wordCount;
    }

private:
    mutable int m_wordCount = -1;
};
