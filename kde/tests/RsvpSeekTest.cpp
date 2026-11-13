#include <QSignalSpy>
#include <QTest>
#include <QVariantList>
#include <QVariantMap>

#include "RsvpEngine.h"

namespace {

QVariantList chapters(std::initializer_list<QPair<QString, int>> entries)
{
    QVariantList out;
    for (const auto &entry : entries) {
        out.append(QVariantMap{
            {QStringLiteral("title"), entry.first},
            {QStringLiteral("startWord"), entry.second},
        });
    }
    return out;
}

// 12 plain words, no punctuation -> one word per chunk at chunkSize 1.
const QString kTwelveWords =
    QStringLiteral("wa wb wc wd we wf wg wh wi wj wk wl");

} // namespace

class RsvpSeekTest : public QObject
{
    Q_OBJECT

private slots:
    void seekToWordLandsOnTheContainingChunkAtChunkSizeOne()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords);
        engine.seekToWord(7);
        QCOMPARE(engine.currentIndex(), 7);
        QCOMPARE(engine.currentText(), QStringLiteral("wh"));
    }

    void seekToWordLandsOnTheContainingChunkAtChunkSizeThree()
    {
        RsvpEngine engine;
        RsvpSettings settings;
        settings.chunkSize = 3;
        engine.setSettings(settings);
        engine.loadDocument(kTwelveWords);

        // Chunk 0 = words 0..2, chunk 1 = 3..5, chunk 2 = 6..8, chunk 3 = 9..11.
        engine.seekToWord(5);
        QCOMPARE(engine.currentIndex(), 1);
        engine.seekToWord(6);
        QCOMPARE(engine.currentIndex(), 2);
        engine.seekToWord(11);
        QCOMPARE(engine.currentIndex(), 3);
    }

    void seekToWordClampsOutOfRange()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords);
        engine.seekToWord(999);
        QCOMPARE(engine.currentIndex(), 11);
        engine.seekToWord(-4);
        QCOMPARE(engine.currentIndex(), 0);
    }

    void currentChapterTracksAsThePositionAdvances()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords, chapters({{"One", 0}, {"Two", 4}, {"Three", 9}}));

        QCOMPARE(engine.currentChapter(), 0);
        engine.seekToWord(3);
        QCOMPARE(engine.currentChapter(), 0);
        engine.seekToWord(4);
        QCOMPARE(engine.currentChapter(), 1);
        engine.seekToWord(8);
        QCOMPARE(engine.currentChapter(), 1);
        engine.seekToWord(9);
        QCOMPARE(engine.currentChapter(), 2);
    }

    void seekToChapterJumpsToItsStartWord()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords, chapters({{"One", 0}, {"Two", 4}, {"Three", 9}}));

        engine.seekToChapter(2);
        QCOMPARE(engine.currentIndex(), 9);
        QCOMPARE(engine.currentText(), QStringLiteral("wj"));

        engine.seekToChapter(99); // ignored
        QCOMPARE(engine.currentIndex(), 9);
    }

    void currentChapterIsMinusOneWithoutAToc()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords);
        QCOMPARE(engine.currentChapter(), -1);
    }

    void seekToCharOffsetAtAParagraphBoundaryIsExact()
    {
        RsvpEngine engine;
        const QString text = QStringLiteral("alpha beta gamma\n\ndelta epsilon zeta eta");
        engine.loadDocument(text);

        const int secondParagraphStart = text.indexOf(QStringLiteral("delta"));
        engine.seekToCharOffset(secondParagraphStart);
        QCOMPARE(engine.currentText(), QStringLiteral("delta")); // word index 3

        engine.seekToCharOffset(0);
        QCOMPARE(engine.currentText(), QStringLiteral("alpha"));
    }

    void currentCharOffsetIsTheInverseOfSeekToCharOffset()
    {
        RsvpEngine engine;
        const QString text = QStringLiteral("alpha beta gamma\n\ndelta epsilon zeta eta theta");
        engine.loadDocument(text);

        engine.seekToWord(0);
        QCOMPARE(engine.currentCharOffset(), 0);

        const int deltaAt = text.indexOf(QStringLiteral("delta"));
        engine.seekToCharOffset(deltaAt);
        QCOMPARE(engine.currentCharOffset(), deltaAt);

        const int zetaAt = text.indexOf(QStringLiteral("zeta"));
        engine.seekToCharOffset(zetaAt);
        QCOMPARE(engine.currentCharOffset(), zetaAt);
    }

    void seekToCharOffsetMidWordResolvesToThatVicinity()
    {
        RsvpEngine engine;
        const QString text = QStringLiteral("alpha beta gamma delta epsilon");
        engine.loadDocument(text);

        const int insideGamma = text.indexOf(QStringLiteral("gamma")) + 2;
        engine.seekToCharOffset(insideGamma);
        // Rounds to the next word boundary -- never lands before "gamma".
        QVERIFY(engine.currentIndex() >= 2);
        QVERIFY(engine.currentIndex() <= 3);
    }

    // The library row's time left must be exactly what the reader shows after
    // the same row is reopened -- it used to be a flat words / WPM estimate
    // that ignored every punctuation/paragraph/long-word pause.
    // Main.qml saves the reading position on playingChanged. A seek on a document that isn't playing (opening a
    // library row) must not emit it, or the save writes the pre-seek position 0 over the row's real one.
    void seekWhilePausedDoesNotEmitPlayingChanged()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords);
        QSignalSpy spy(&engine, &RsvpEngine::playingChanged);
        engine.seekToSavedPosition(-1, 7);
        engine.seekToWord(3);
        engine.pause();
        QCOMPARE(spy.count(), 0);
    }

    // Seeking while playing stops playback, and the stop is reported only after the move.
    void seekWhilePlayingReportsThePauseAtTheNewPosition()
    {
        RsvpEngine engine;
        engine.loadDocument(kTwelveWords);
        engine.play();
        int indexAtPause = -1;
        connect(&engine, &RsvpEngine::playingChanged, this, [&]() { indexAtPause = engine.currentIndex(); });
        engine.seekToWord(9);
        QCOMPARE(indexAtPause, 9);
        QVERIFY(!engine.isPlaying());
    }

    void estimateResumeMatchesTheReaderAfterResuming()
    {
        const QString text = QStringLiteral(
            "Hello, world. This is a longer sentence with punctuation!\n\n"
            "A second paragraph follows; extraordinarily verbose vocabulary appears here.");
        const int offset = static_cast<int>(text.indexOf(QStringLiteral("second")));

        for (int chunkSize = 1; chunkSize <= 4; ++chunkSize) {
            RsvpSettings settings;
            settings.chunkSize = chunkSize;
            RsvpEngine library;
            library.setSettings(settings);
            RsvpEngine reader;
            reader.setSettings(settings);

            // Resumed row: LibraryPage's click path.
            reader.loadDocument(text, {}, 0);
            reader.seekToSavedPosition(offset, 5);
            QVariantMap e = library.estimateResume(text, 5, offset, 0);
            QCOMPARE(e.value(QStringLiteral("remainingMillis")).toLongLong(), reader.remainingMillis());
            QCOMPARE(e.value(QStringLiteral("wordsRemaining")).toInt(), reader.wordsRemaining());
            // Resumes at the chunk *containing* "second" -- "A second" from chunk size 2 up.
            const int left = chunkSize == 1 ? 8 : 9;
            QCOMPARE(e.value(QStringLiteral("wordsRemaining")).toInt(), left);
            QCOMPARE(e.value(QStringLiteral("percentLeft")).toInt(), qRound(100.0 * left / 18));

            // Never-read row: starts at the first real chapter.
            reader.loadDocument(text, {}, 9);
            e = library.estimateResume(text, 0, -1, 9);
            QCOMPARE(e.value(QStringLiteral("remainingMillis")).toLongLong(), reader.remainingMillis());
            QCOMPARE(e.value(QStringLiteral("wordsRemaining")).toInt(), 9);
        }
    }

    void estimateResumeCountsPausesAndTracksSettings()
    {
        const QString text = QStringLiteral("One, two. Three!\n\nFour five six.");
        RsvpEngine engine;
        const qint64 at300 =
            engine.estimateResume(text, 0, -1, 0).value(QStringLiteral("remainingMillis")).toLongLong();
        QVERIFY(at300 > 6 * 60000 / 300); // strictly more than 6 words at 300 WPM

        // A cached estimate must not survive a settings change.
        engine.setWordsPerMinute(600);
        const qint64 at600 =
            engine.estimateResume(text, 0, -1, 0).value(QStringLiteral("remainingMillis")).toLongLong();
        QCOMPARE(at600, at300 / 2);
    }
};

QTEST_GUILESS_MAIN(RsvpSeekTest)
#include "RsvpSeekTest.moc"
