#include <QTest>

#include "RsvpEngine.h"

namespace {
// Two paragraphs, four sentences: "The cat. It ran."(¶) | "Then it jumped. Wow!"(¶)
// Chunk indices: 0=The 1=cat. 2=It 3=ran.(¶) 4=Then 5=it 6=jumped. 7=Wow!(¶)
// (A blank line only between paragraph 1 and 2 -- the tokenizer flags a
// paragraph's *last* word, so splitting "cat."/"It" onto separate paragraphs
// would put a paragraph boundary there too.)
const QString kText = QStringLiteral("The cat. It ran.\n\nThen it jumped. Wow!");
} // namespace

/**
 * RsvpEngine::skipToNext/PreviousSentence/Paragraph -- the reader's arrow-button
 * skip actions (short tap: sentence, long press: paragraph), replacing single-chunk
 * stepping for skimming. Mirrors android/engine's RsvpSkipTest.kt fixture exactly.
 */
class RsvpSkipTest : public QObject
{
    Q_OBJECT

private slots:
    void skipToNextSentenceJumpsToTheStartOfTheNextSentence()
    {
        RsvpEngine engine;
        engine.loadText(kText);
        engine.skipToNextSentence();
        QCOMPARE(engine.currentIndex(), 2); // "It"
        engine.skipToNextSentence();
        QCOMPARE(engine.currentIndex(), 4); // "Then"
    }

    void skipToNextSentenceAtTheLastSentenceStaysPut()
    {
        RsvpEngine engine;
        engine.loadText(kText);
        engine.seekTo(7);
        engine.skipToNextSentence();
        QCOMPARE(engine.currentIndex(), 7);
    }

    void skipToPreviousSentenceGoesToTheCurrentSentencesStartThenThePreviousOnes()
    {
        RsvpEngine engine;
        engine.loadText(kText);
        engine.seekTo(5); // mid "Then it jumped."
        engine.skipToPreviousSentence();
        QCOMPARE(engine.currentIndex(), 4); // start of the current sentence
        engine.skipToPreviousSentence();
        QCOMPARE(engine.currentIndex(), 2); // already at the start -> previous sentence
    }

    void skipToPreviousSentenceAtTheVeryFirstSentenceStaysPut()
    {
        RsvpEngine engine;
        engine.loadText(kText);
        engine.skipToPreviousSentence();
        QCOMPARE(engine.currentIndex(), 0);
    }

    void skipToNextAndPreviousParagraphMoveByParagraphBoundaries()
    {
        RsvpEngine engine;
        engine.loadText(kText);
        engine.skipToNextParagraph();
        QCOMPARE(engine.currentIndex(), 4); // start of paragraph 2
        engine.seekTo(6);
        engine.skipToPreviousParagraph();
        QCOMPARE(engine.currentIndex(), 4); // start of the current paragraph
        engine.skipToPreviousParagraph();
        QCOMPARE(engine.currentIndex(), 0); // already at the start -> previous paragraph
    }

    void skipMethodsOnAnEmptyEngineAreANoOp()
    {
        RsvpEngine engine;
        engine.skipToNextSentence();
        engine.skipToPreviousSentence();
        engine.skipToNextParagraph();
        engine.skipToPreviousParagraph();
        QCOMPARE(engine.currentIndex(), 0);
    }
};

QTEST_GUILESS_MAIN(RsvpSkipTest)
#include "RsvpSkipTest.moc"
