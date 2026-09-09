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
};

QTEST_GUILESS_MAIN(RsvpSeekTest)
#include "RsvpSeekTest.moc"
