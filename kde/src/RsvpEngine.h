#pragma once

#include <QHash>
#include <QList>
#include <QObject>
#include <QString>
#include <QTimer>
#include <QVariantList>
#include <QVariantMap>
#include <QVector>

#include "Chapter.h"
#include "RsvpChunk.h"
#include "RsvpSettings.h"

/**
 * Stateful RSVP playback engine, exposed to QML via Q_PROPERTY.
 *
 * The pure tokenizing/timing math lives in RsvpTokenizer; this class owns the
 * play/pause state machine and a QTimer that calls advance() after each
 * chunk's delay. advance() is also safe to call directly (bypassing the
 * timer), which is how the unit tests exercise playback deterministically.
 */
class RsvpEngine : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QString currentText READ currentText NOTIFY chunkChanged)
    Q_PROPERTY(int orpIndex READ orpIndex NOTIFY chunkChanged)
    Q_PROPERTY(bool isPlaying READ isPlaying NOTIFY playingChanged)
    Q_PROPERTY(bool isFinished READ isFinished NOTIFY chunkChanged)
    Q_PROPERTY(float progress READ progress NOTIFY chunkChanged)
    Q_PROPERTY(qint64 remainingMillis READ remainingMillis NOTIFY chunkChanged)
    Q_PROPERTY(int currentIndex READ currentIndex NOTIFY chunkChanged)
    Q_PROPERTY(int chunkCount READ size NOTIFY chunkChanged)
    Q_PROPERTY(int wordsRemaining READ wordsRemaining NOTIFY chunkChanged)
    Q_PROPERTY(int totalWords READ totalWords NOTIFY chunkChanged)
    Q_PROPERTY(QString trailingContext READ trailingContext NOTIFY chunkChanged)
    Q_PROPERTY(QString sourceText READ sourceText NOTIFY textLoaded)
    Q_PROPERTY(QVariantList chapters READ chaptersVariant NOTIFY chaptersChanged)
    Q_PROPERTY(int currentChapter READ currentChapter NOTIFY chunkChanged)
    Q_PROPERTY(int currentCharOffset READ currentCharOffset NOTIFY chunkChanged)
    Q_PROPERTY(int wordsPerMinute READ wordsPerMinute WRITE setWordsPerMinute NOTIFY settingsChanged)
    Q_PROPERTY(int chunkSize READ chunkSize WRITE setChunkSize NOTIFY settingsChanged)
    Q_PROPERTY(double sentenceEndPauseMultiplier READ sentenceEndPauseMultiplier WRITE setSentenceEndPauseMultiplier NOTIFY settingsChanged)
    Q_PROPERTY(double commaPauseMultiplier READ commaPauseMultiplier WRITE setCommaPauseMultiplier NOTIFY settingsChanged)
    Q_PROPERTY(double paragraphPauseMultiplier READ paragraphPauseMultiplier WRITE setParagraphPauseMultiplier NOTIFY settingsChanged)
    Q_PROPERTY(int longWordThreshold READ longWordThreshold WRITE setLongWordThreshold NOTIFY settingsChanged)

public:
    explicit RsvpEngine(QObject *parent = nullptr);

    /** Q_INVOKABLE: QML calls this directly (library row click, paste field,
     *  drag-drop, and the article/EPUB/DOCX ingest path in Main.qml). A thin
     *  wrapper over loadDocument() with no chapters and no start offset. */
    Q_INVOKABLE void loadText(const QString &text);

    /** Load `text` plus an optional table of contents (`[{title,startWord}]`,
     *  startWord a global word index) and begin at word `startWordIndex`
     *  (0 = the very start). This is the single text->position authority:
     *  callers pass character offsets / word indices, never re-tokenise. */
    Q_INVOKABLE void loadDocument(const QString &text, const QVariantList &chapters = {},
                                  int startWordIndex = 0);

    /** Jump so the flashed chunk is the one containing global word `wordIndex`. */
    Q_INVOKABLE void seekToWord(int wordIndex);
    /** Jump to the start of chapter `chapterIndex` (index into `chapters`). */
    Q_INVOKABLE void seekToChapter(int chapterIndex);
    /** Jump to the word at character offset `charOffset` in `sourceText`. */
    Q_INVOKABLE void seekToCharOffset(int charOffset);
    /** Resume a saved library row in the loaded text: its chunk-size-
     *  independent `charOffset` when it has one, else the legacy
     *  `chunkIndex` (rows saved before charOffset existed store -1). */
    Q_INVOKABLE void seekToSavedPosition(int charOffset, int chunkIndex);

    /** {remainingMillis, wordsRemaining, totalWords, percentLeft} exactly as
     *  the reader will show them the moment a library row is reopened under
     *  the current settings -- re-tokenizes `text` in a scratch engine and
     *  resumes it the way LibraryPage's row click does, so every punctuation,
     *  paragraph and long-word pause is counted (not a flat words / WPM).
     *  Cached per row position; the cache clears whenever settings change. */
    Q_INVOKABLE QVariantMap estimateResume(const QString &text, int lastChunkIndex,
                                           int lastCharOffset, int firstChapterStartWord) const;

    Q_INVOKABLE void play();
    Q_INVOKABLE void pause();
    Q_INVOKABLE void togglePlayPause();
    Q_INVOKABLE void restart();
    Q_INVOKABLE void stepForward();
    Q_INVOKABLE void stepBackward();
    /** Jump to the first chunk of the next/previous sentence (the fixed-column
     *  "arrow buttons"' short-tap action; a single stepForward/stepBackward
     *  only moves by one chunk, too fine-grained to skim with). */
    Q_INVOKABLE void skipToNextSentence();
    Q_INVOKABLE void skipToPreviousSentence();
    /** Same, but by paragraph -- the arrow buttons' long-press action. */
    Q_INVOKABLE void skipToNextParagraph();
    Q_INVOKABLE void skipToPreviousParagraph();
    Q_INVOKABLE void seekTo(int index);

    /** Advances one chunk if currently playing. Public so tests can drive playback
     *  deterministically without waiting on the real timer. */
    void advance();

    QString currentText() const;
    int orpIndex() const;
    bool isPlaying() const { return m_isPlaying; }
    bool isFinished() const;
    float progress() const;
    qint64 remainingMillis() const;
    int currentIndex() const { return m_currentIndex; }
    int size() const { return m_chunks.size(); }

    /** Words from the current chunk to the end (Σ wordCount). 0 once finished. */
    int wordsRemaining() const;
    /** Total words across the whole loaded text. */
    int totalWords() const;
    /** The text that follows the current chunk, up to (and including) the next
     *  sentence/paragraph end or `kTrailingContextMaxChars`, whichever comes
     *  first. Empty when the current chunk itself ends a sentence or the text
     *  is finished. The reader shows this dimmed after the flashed word. */
    QString trailingContext() const;

    QString sourceText() const { return m_sourceText; }
    QVariantList chaptersVariant() const;
    /** Index into `chapters` of the last chapter that has started, or -1 when
     *  the document carries no table of contents. */
    int currentChapter() const;
    /** Character offset in `sourceText` where the current chunk's first word
     *  begins -- the inverse of seekToCharOffset(), for the normal view to
     *  scroll to the reader's position. */
    int currentCharOffset() const;

    int wordsPerMinute() const { return m_settings.wordsPerMinute; }
    void setWordsPerMinute(int value);
    int chunkSize() const { return m_settings.chunkSize; }
    void setChunkSize(int value);
    double sentenceEndPauseMultiplier() const { return m_settings.sentenceEndPauseMultiplier; }
    void setSentenceEndPauseMultiplier(double value);
    double commaPauseMultiplier() const { return m_settings.commaPauseMultiplier; }
    void setCommaPauseMultiplier(double value);
    double paragraphPauseMultiplier() const { return m_settings.paragraphPauseMultiplier; }
    void setParagraphPauseMultiplier(double value);
    int longWordThreshold() const { return m_settings.longWordThreshold; }
    void setLongWordThreshold(int value);

    const RsvpSettings &settings() const { return m_settings; }
    void setSettings(const RsvpSettings &settings);

signals:
    void chunkChanged();
    void playingChanged();
    void settingsChanged();
    void chaptersChanged();
    void finished();
    /** Fired once when loadText() sets brand-new content (not on every chunk
     *  advance) -- the UI's cue to navigate to the reader page. */
    void textLoaded();

private:
    void scheduleTick();
    void retokenize(bool preservePosition);
    /** Index of the chunk containing global word `wordIndex` (clamped). */
    int chunkIndexForWord(int wordIndex) const;
    /** Index of the first chunk of the unit (sentence/paragraph) containing `index`. */
    int indexOfUnitStart(int index, bool (*isUnitEnd)(const RsvpChunk &)) const;
    void skipToNextUnit(bool (*isUnitEnd)(const RsvpChunk &));
    void skipToPreviousUnit(bool (*isUnitEnd)(const RsvpChunk &));

    QString m_sourceText;
    QVector<Chapter> m_chapters;
    RsvpSettings m_settings;
    QList<RsvpChunk> m_chunks;
    int m_currentIndex = 0;
    bool m_isPlaying = false;
    QTimer m_timer;
    mutable QHash<QString, QVariantMap> m_resumeEstimates;
};
