#include <QSignalSpy>
#include <QTest>

#include "ScreenInhibitor.h"

// The DBus calls are best-effort; this covers the local held/released state
// machine, which must stay correct whether or not a screensaver service
// answers on the bus.
class ScreenInhibitorTest : public QObject
{
    Q_OBJECT

private slots:
    void startsReleased()
    {
        ScreenInhibitor inhibitor;
        QVERIFY(!inhibitor.isInhibited());
    }

    void inhibitThenReleaseTogglesStateAndSignals()
    {
        ScreenInhibitor inhibitor;
        QSignalSpy spy(&inhibitor, &ScreenInhibitor::inhibitedChanged);

        inhibitor.inhibit();
        QVERIFY(inhibitor.isInhibited());
        QCOMPARE(spy.count(), 1);

        inhibitor.release();
        QVERIFY(!inhibitor.isInhibited());
        QCOMPARE(spy.count(), 2);
    }

    void repeatedInhibitIsIdempotent()
    {
        ScreenInhibitor inhibitor;
        QSignalSpy spy(&inhibitor, &ScreenInhibitor::inhibitedChanged);

        inhibitor.inhibit();
        inhibitor.inhibit();
        inhibitor.inhibit();

        QCOMPARE(spy.count(), 1);
        QVERIFY(inhibitor.isInhibited());
    }

    void releaseWithoutInhibitIsSafe()
    {
        ScreenInhibitor inhibitor;
        QSignalSpy spy(&inhibitor, &ScreenInhibitor::inhibitedChanged);

        inhibitor.release();

        QCOMPARE(spy.count(), 0);
        QVERIFY(!inhibitor.isInhibited());
    }
};

QTEST_GUILESS_MAIN(ScreenInhibitorTest)
#include "ScreenInhibitorTest.moc"
