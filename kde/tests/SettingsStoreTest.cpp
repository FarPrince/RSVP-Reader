#include <QSignalSpy>
#include <QTemporaryDir>
#include <QTest>

#include "SettingsStore.h"

class SettingsStoreTest : public QObject
{
    Q_OBJECT

private slots:
    void defaultsMatchTheDocumentedValues()
    {
        QTemporaryDir dir;
        SettingsStore store(dir.path() + QStringLiteral("/s.ini"));

        QCOMPARE(store.themeName(), QStringLiteral("system"));
        QCOMPARE(store.accentColor(), QString());
        QCOMPARE(store.readerFontFamily(), QString());
        QCOMPARE(store.fontFamily(), QStringLiteral("sans"));
        QCOMPARE(store.fontSizeSp(), 42);
        QVERIFY(store.highlightOrp());
        QVERIFY(!store.anchorFirstLetter());
        QCOMPARE(store.lastSessionId(), qint64(0));
        QVERIFY(qAbs(store.pivotFraction() - 0.35) < 1e-9);
        QVERIFY(qAbs(store.readerVerticalFraction() - 0.5) < 1e-9);
    }

    void valuesPersistAcrossInstancesOnTheSamePath()
    {
        QTemporaryDir dir;
        const QString path = dir.path() + QStringLiteral("/s.ini");
        {
            SettingsStore store(path);
            store.setThemeName(QStringLiteral("black"));
            store.setAccentColor(QStringLiteral("#27AE60"));
            store.setReaderFontFamily(QStringLiteral("DejaVu Serif"));
            store.setFontSizeSp(60);
            store.setHighlightOrp(false);
            store.setAnchorFirstLetter(true);
            store.setPivotFraction(0.42);
            store.setReaderVerticalFraction(0.2);
            store.setLastSessionId(1234);
        }
        SettingsStore reloaded(path);
        QCOMPARE(reloaded.themeName(), QStringLiteral("black"));
        QCOMPARE(reloaded.accentColor(), QStringLiteral("#27AE60"));
        QCOMPARE(reloaded.readerFontFamily(), QStringLiteral("DejaVu Serif"));
        QCOMPARE(reloaded.fontSizeSp(), 60);
        QVERIFY(!reloaded.highlightOrp());
        QVERIFY(reloaded.anchorFirstLetter());
        QVERIFY(qAbs(reloaded.pivotFraction() - 0.42) < 1e-9);
        QVERIFY(qAbs(reloaded.readerVerticalFraction() - 0.2) < 1e-9);
        QCOMPARE(reloaded.lastSessionId(), qint64(1234));
    }

    void changedFiresOnRealChangesOnly()
    {
        QTemporaryDir dir;
        SettingsStore store(dir.path() + QStringLiteral("/s.ini"));
        QSignalSpy spy(&store, &SettingsStore::changed);

        store.setThemeName(QStringLiteral("dark"));
        QCOMPARE(spy.count(), 1);
        store.setThemeName(QStringLiteral("dark")); // unchanged -> guarded
        QCOMPARE(spy.count(), 1);

        store.setReaderFontFamily(QStringLiteral("Noto Sans"));
        QCOMPARE(spy.count(), 2);

        store.setPivotFraction(store.pivotFraction()); // unchanged -> guarded
        QCOMPARE(spy.count(), 2);

        store.setLastSessionId(7);
        QCOMPARE(spy.count(), 3);
    }

    void engineSettingsRoundTripThroughSaveAndLoad()
    {
        QTemporaryDir dir;
        const QString path = dir.path() + QStringLiteral("/s.ini");

        RsvpSettings written;
        written.wordsPerMinute = 480;
        written.chunkSize = 3;
        written.sentenceEndPauseMultiplier = 2.75;
        written.longWordThreshold = 9;
        {
            SettingsStore store(path);
            store.save(written);
        }
        const RsvpSettings read = SettingsStore(path).load();
        QCOMPARE(read.wordsPerMinute, 480);
        QCOMPARE(read.chunkSize, 3);
        QVERIFY(qAbs(read.sentenceEndPauseMultiplier - 2.75) < 1e-9);
        QCOMPARE(read.longWordThreshold, 9);
    }
};

QTEST_GUILESS_MAIN(SettingsStoreTest)
#include "SettingsStoreTest.moc"
