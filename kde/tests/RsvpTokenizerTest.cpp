#include <QTest>

#include "RsvpTokenizer.h"

class RsvpTokenizerTest : public QObject
{
    Q_OBJECT

private slots:
    void chunkSizeOneProducesOneChunkPerWord()
    {
        RsvpSettings settings;
        settings.chunkSize = 1;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("The quick brown fox"), settings);
        QCOMPARE(chunks.size(), 4);
        QCOMPARE(chunks[0].displayText, QStringLiteral("The"));
        QCOMPARE(chunks[3].displayText, QStringLiteral("fox"));
    }

    void chunkSizeTwoGroupsWordsAndHandlesRemainder()
    {
        RsvpSettings settings;
        settings.chunkSize = 2;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("one two three four five"), settings);
        QCOMPARE(chunks.size(), 3);
        QCOMPARE(chunks[0].displayText, QStringLiteral("one two"));
        QCOMPARE(chunks[1].displayText, QStringLiteral("three four"));
        QCOMPARE(chunks[2].displayText, QStringLiteral("five"));
    }

    void sentenceEndingPunctuationIncreasesDelay()
    {
        RsvpSettings settings;
        settings.wordsPerMinute = 300;
        settings.sentenceEndPauseMultiplier = 2.0;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("Hello there. Goodbye now"), settings);
        const double base = settings.baseDelayMillisPerWord();
        QVERIFY(chunks[1].delayMillis >= static_cast<qint64>(base * 1.9));
        QVERIFY(chunks[0].delayMillis < static_cast<qint64>(base * 1.5));
    }

    void commaIncreasesDelayLessThanSentenceEnd()
    {
        RsvpSettings settings;
        settings.sentenceEndPauseMultiplier = 3.0;
        settings.commaPauseMultiplier = 1.5;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("wait, stop."), settings);
        QVERIFY(chunks[0].delayMillis < chunks[1].delayMillis);
    }

    void longWordsAddExtraDelay()
    {
        RsvpSettings settings;
        settings.longWordThreshold = 4;
        settings.longWordExtraMillisPerChar = 10.0;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("hi supercalifragilistic"), settings);
        QVERIFY(chunks[1].delayMillis > chunks[0].delayMillis);
    }

    void paragraphBoundaryAppliesPauseExceptAfterLastParagraph()
    {
        RsvpSettings settings;
        settings.paragraphPauseMultiplier = 5.0;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("first paragraph\n\nsecond paragraph"), settings);

        const RsvpChunk *endOfFirstParagraph = nullptr;
        for (const auto &chunk : chunks) {
            if (chunk.displayText == QStringLiteral("paragraph") && chunk.isParagraphEnd && !endOfFirstParagraph) {
                endOfFirstParagraph = &chunk;
                break;
            }
        }
        QVERIFY(endOfFirstParagraph != nullptr);
        QVERIFY(endOfFirstParagraph->delayMillis > static_cast<qint64>(settings.baseDelayMillisPerWord() * 2));

        const RsvpChunk &lastChunk = chunks.last();
        QVERIFY(lastChunk.isParagraphEnd);
        QVERIFY(lastChunk.delayMillis < static_cast<qint64>(settings.baseDelayMillisPerWord() * 2));
    }

    void blankInputYieldsNoChunks()
    {
        RsvpSettings settings;
        QCOMPARE(RsvpTokenizer::tokenize(QStringLiteral("   \n\n  "), settings).size(), 0);
    }

    void orpIndexFollowsPivotHeuristic()
    {
        QCOMPARE(RsvpTokenizer::computeOrpIndex(QStringLiteral("a")), 0);
        QCOMPARE(RsvpTokenizer::computeOrpIndex(QStringLiteral("cat")), 1);
        QCOMPARE(RsvpTokenizer::computeOrpIndex(QStringLiteral("planet")), 2);
        QCOMPARE(RsvpTokenizer::computeOrpIndex(QStringLiteral("wonderfully")), 3);
        QCOMPARE(RsvpTokenizer::computeOrpIndex(QStringLiteral("characteristics")), 4);
    }

    void sourceWordRangesAreContiguous()
    {
        RsvpSettings settings;
        settings.chunkSize = 2;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("a b c d e"), settings);
        QCOMPARE(chunks[0].wordStart, 0);
        QCOMPARE(chunks[0].wordCount, 2);
        QCOMPARE(chunks[1].wordStart, 2);
        QCOMPARE(chunks[1].wordCount, 2);
        QCOMPARE(chunks[2].wordStart, 4);
        QCOMPARE(chunks[2].wordCount, 1);
    }

    void sentenceEndFlagTracksTerminatingPunctuation()
    {
        RsvpSettings settings;
        settings.chunkSize = 1;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("Hello there. Goodbye now"), settings);
        QCOMPARE(chunks.size(), 4);
        QVERIFY(!chunks[0].isSentenceEnd);
        QVERIFY(chunks[1].isSentenceEnd); // "there."
        QVERIFY(!chunks[2].isSentenceEnd);
        QVERIFY(!chunks[3].isSentenceEnd);
    }

    void questionAndExclamationAlsoEndSentences()
    {
        RsvpSettings settings;
        settings.chunkSize = 1;
        const auto chunks = RsvpTokenizer::tokenize(QStringLiteral("Really? Wow! ok"), settings);
        QVERIFY(chunks[0].isSentenceEnd);
        QVERIFY(chunks[1].isSentenceEnd);
        QVERIFY(!chunks[2].isSentenceEnd);
    }

    void multiWordChunkPivotsOnItsFirstWord()
    {
        RsvpSettings settings;
        settings.chunkSize = 3;
        const auto chunks =
            RsvpTokenizer::tokenize(QStringLiteral("a characteristic wonderfully odd phrase here"), settings);
        QCOMPARE(chunks.size(), 2);
        QCOMPARE(chunks[0].orpIndex, RsvpTokenizer::computeOrpIndex(QStringLiteral("a")));
        QCOMPARE(chunks[1].orpIndex, RsvpTokenizer::computeOrpIndex(QStringLiteral("odd")));
    }
};

QTEST_GUILESS_MAIN(RsvpTokenizerTest)
#include "RsvpTokenizerTest.moc"
