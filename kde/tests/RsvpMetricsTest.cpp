#include <QSignalSpy>
#include <QTest>

#include "RsvpEngine.h"

// Covers the reader-display metrics added for the fixed-pivot UI:
// wordsRemaining / totalWords and the dimmed trailing-context preview.
class RsvpMetricsTest : public QObject
{
    Q_OBJECT

private slots:
    void wordsRemainingCountsDownToZero()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("one two three four five"));
        QCOMPARE(engine.totalWords(), 5);
        QCOMPARE(engine.wordsRemaining(), 5);
        engine.seekTo(2);
        QCOMPARE(engine.wordsRemaining(), 3);
        engine.play();
        while (!engine.isFinished()) {
            engine.advance();
        }
        QCOMPARE(engine.wordsRemaining(), 0);
    }

    void wordsRemainingCountsWordsNotChunks()
    {
        RsvpEngine engine;
        RsvpSettings settings;
        settings.chunkSize = 2;
        engine.setSettings(settings);
        engine.loadText(QStringLiteral("a b c d e"));
        QCOMPARE(engine.totalWords(), 5);
        QCOMPARE(engine.wordsRemaining(), 5);
        engine.seekTo(1); // second chunk is "c d"
        QCOMPARE(engine.wordsRemaining(), 3);
    }

    void trailingContextStopsAtSentenceEnd()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("Alpha beta gamma delta. Epsilon zeta"));
        QCOMPARE(engine.trailingContext(), QStringLiteral("beta gamma delta."));
    }

    void trailingContextEmptyWhenCurrentChunkEndsSentence()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("Alpha beta. Gamma delta"));
        engine.seekTo(1); // "beta."
        QVERIFY(engine.trailingContext().isEmpty());
    }

    void trailingContextEmptyAtDocumentEnd()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("Alpha beta gamma"));
        engine.seekTo(2);
        QVERIFY(engine.trailingContext().isEmpty());
    }

    void trailingContextHonoursCharCap()
    {
        RsvpEngine engine;
        QString run = QStringLiteral("word");
        for (int i = 0; i < 60; ++i) {
            run += QStringLiteral(" word"); // no punctuation anywhere
        }
        engine.loadText(run);
        const QString ctx = engine.trailingContext();
        QVERIFY(!ctx.isEmpty());
        QVERIFY(ctx.length() >= 90);
        QVERIFY(ctx.length() < 90 + 8); // overshoots by at most one " word"
    }

    void currentIndexNotifiesOnSeekAndAdvance()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("one two three four"));
        QSignalSpy spy(&engine, &RsvpEngine::chunkChanged);
        engine.seekTo(2);
        QCOMPARE(engine.currentIndex(), 2);
        QVERIFY(spy.count() >= 1);
        const int before = spy.count();
        engine.play();
        engine.advance();
        QCOMPARE(engine.currentIndex(), 3);
        QVERIFY(spy.count() > before);
    }
};

QTEST_GUILESS_MAIN(RsvpMetricsTest)
#include "RsvpMetricsTest.moc"
