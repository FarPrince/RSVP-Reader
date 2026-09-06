#include <QSignalSpy>
#include <QTest>

#include "RsvpEngine.h"

namespace {
// Words picked to avoid triggering punctuation/long-word pause multipliers,
// so every chunk gets exactly one base-delay unit -- makes assertions simple.
const QString kFourWords = QStringLiteral("aa bb cc dd");
} // namespace

class RsvpEngineTest : public QObject
{
    Q_OBJECT

private slots:
    void startsPausedAtTheFirstChunk()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        QVERIFY(!engine.isPlaying());
        QCOMPARE(engine.currentText(), QStringLiteral("aa"));
        QCOMPARE(engine.currentIndex(), 0);
    }

    void playThenAdvanceMovesForwardAndStopsAtTheEnd()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.play();
        engine.advance();
        QCOMPARE(engine.currentText(), QStringLiteral("bb"));
        engine.advance();
        QCOMPARE(engine.currentText(), QStringLiteral("cc"));
        engine.advance();
        QCOMPARE(engine.currentText(), QStringLiteral("dd"));
        engine.advance(); // past the end
        QVERIFY(!engine.isPlaying());
        QVERIFY(engine.isFinished());
    }

    void advanceWithoutPlayDoesNothing()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.advance();
        QCOMPARE(engine.currentIndex(), 0);
    }

    void pauseStopsAdvancing()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.play();
        engine.advance();
        engine.pause();
        engine.advance();
        QCOMPARE(engine.currentText(), QStringLiteral("bb"));
    }

    void restartResetsToTheFirstChunkAndPauses()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.play();
        engine.advance();
        engine.restart();
        QCOMPARE(engine.currentIndex(), 0);
        QVERIFY(!engine.isPlaying());
    }

    void seekToClampsToValidRange()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.seekTo(100);
        QCOMPARE(engine.currentIndex(), 3);
        engine.seekTo(-5);
        QCOMPARE(engine.currentIndex(), 0);
    }

    void stepForwardAndBackwardClampAtEdges()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        engine.stepForward();
        QCOMPARE(engine.currentIndex(), 1);
        engine.stepBackward();
        engine.stepBackward();
        QCOMPARE(engine.currentIndex(), 0);
    }

    void progressReflectsPositionOverTotal()
    {
        RsvpEngine engine;
        engine.loadText(kFourWords);
        QCOMPARE(engine.progress(), 0.25f);
        engine.seekTo(3);
        QCOMPARE(engine.progress(), 1.0f);
    }

    void remainingMillisSumsFromCurrentPosition()
    {
        RsvpEngine engine;
        RsvpSettings settings;
        settings.wordsPerMinute = 600; // 100ms/word base delay, single-word chunks below
        engine.setSettings(settings);
        engine.loadText(kFourWords);
        const qint64 total = engine.remainingMillis();
        QVERIFY(total > 0);
        engine.seekTo(1);
        QVERIFY(engine.remainingMillis() < total);
    }

    void finishedSignalFiresOnceAtTheEnd()
    {
        RsvpEngine engine;
        engine.loadText(QStringLiteral("aa bb"));
        QSignalSpy finishedSpy(&engine, &RsvpEngine::finished);
        engine.play();
        engine.advance();
        QCOMPARE(finishedSpy.count(), 0);
        engine.advance();
        QCOMPARE(finishedSpy.count(), 1);
    }

    void textLoadedFiresOnceOnLoadTextButNotOnAdvance()
    {
        RsvpEngine engine;
        QSignalSpy textLoadedSpy(&engine, &RsvpEngine::textLoaded);
        engine.loadText(kFourWords);
        QCOMPARE(textLoadedSpy.count(), 1);

        engine.play();
        engine.advance();
        engine.advance();
        QCOMPARE(textLoadedSpy.count(), 1);
    }

    void emptyTextIsSafe()
    {
        RsvpEngine engine;
        engine.play();
        QVERIFY(!engine.isPlaying());
        QCOMPARE(engine.currentText(), QString());
        QCOMPARE(engine.progress(), 0.0f);
        QCOMPARE(engine.remainingMillis(), qint64(0));
    }
};

QTEST_GUILESS_MAIN(RsvpEngineTest)
#include "RsvpEngineTest.moc"
