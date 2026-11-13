#include <QJsonDocument>
#include <QJsonObject>
#include <QSignalSpy>
#include <QTemporaryDir>
#include <QTest>

#include "M3Scheme.h"
#include "ThemeBridge.h"

class ThemeBridgeTest : public QObject
{
    Q_OBJECT

private:
    static void writeFile(const QString &path, const QByteArray &body)
    {
        QFile f(path);
        QVERIFY(f.open(QIODevice::WriteOnly | QIODevice::Truncate));
        f.write(body);
    }

private slots:
    void schemeJsonHasEveryRole()
    {
        const QJsonObject o = QJsonDocument::fromJson(M3Scheme::json(0xFF6750A4u, false).toUtf8()).object();
        QCOMPARE(o.size(), 29);
        for (const char *k : {"primary", "onPrimary", "primaryContainer", "secondaryContainer", "tertiary",
                              "surface", "onSurface", "surfaceContainerHighest", "outlineVariant",
                              "inverseSurface", "onInverseSurface", "errorContainer"}) {
            QVERIFY2(o.contains(QLatin1String(k)), k);
            QVERIFY(o.value(QLatin1String(k)).toString().startsWith(QStringLiteral("#ff")));
            QCOMPARE(o.value(QLatin1String(k)).toString().size(), 9);
        }
    }

    // The same mix as material-3-expressive-qt's tools/scheme-gen (Rust
    // material-colors): its examples/gallery/schemes.js "violet" is seed
    // #6750a4. Primary from Vibrant, secondary from Expressive, neutrals from
    // TonalSpot.
    void matchesTheGuidelineGenerator()
    {
        const Argb32 seed = 0xFF6750A4u;
        QCOMPARE(M3Scheme::role(seed, false, false, QStringLiteral("primary")), Argb32(0xFF6F19FFu));
        QCOMPARE(M3Scheme::role(seed, false, false, QStringLiteral("secondaryContainer")), Argb32(0xFFFFD8EDu));
        QCOMPARE(M3Scheme::role(seed, false, false, QStringLiteral("surface")), Argb32(0xFFFDF7FFu));
        QCOMPARE(M3Scheme::role(seed, true, false, QStringLiteral("primary")), Argb32(0xFFCFBCFFu));
        QCOMPARE(M3Scheme::role(seed, true, false, QStringLiteral("onPrimary")), Argb32(0xFF3A0092u));
    }

    void blackShiftsSurfacesDown()
    {
        const Argb32 seed = 0xFF27AE60u;
        QCOMPARE(M3Scheme::role(seed, true, true, QStringLiteral("surface")), Argb32(0xFF000000u));
        QCOMPARE(M3Scheme::role(seed, true, true, QStringLiteral("surfaceContainerLowest")), Argb32(0xFF000000u));
        QCOMPARE(M3Scheme::role(seed, true, true, QStringLiteral("surfaceContainer")),
                 M3Scheme::role(seed, true, false, QStringLiteral("surfaceContainerLow")));
        QCOMPARE(M3Scheme::role(seed, true, true, QStringLiteral("surfaceContainerHighest")),
                 M3Scheme::role(seed, true, false, QStringLiteral("surfaceContainerHigh")));
        // black only applies to a dark scheme
        QCOMPARE(M3Scheme::role(seed, false, true, QStringLiteral("surface")),
                 M3Scheme::role(seed, false, false, QStringLiteral("surface")));
    }

    void readsAccentDarkAndMotionFromKdeglobals()
    {
        QTemporaryDir dir;
        const QString path = dir.path() + QStringLiteral("/kdeglobals");
        writeFile(path,
                  "[General]\nAccentColor=233,84,32\n\n"
                  "[Colors:Window]\nBackgroundNormal=32,35,38\n\n"
                  "[KDE]\nAnimationDurationFactor=0.5\n");
        ThemeBridge bridge(path, false);
        QCOMPARE(bridge.accentColor(), QStringLiteral("#e95420"));
        QVERIFY(bridge.prefersDark());
        QCOMPARE(bridge.motionScale(), 0.5);
    }

    void defaultsWithoutKdeglobals()
    {
        QTemporaryDir dir;
        ThemeBridge bridge(dir.path() + QStringLiteral("/missing"), false);
        QCOMPARE(bridge.accentColor(), QStringLiteral("#3daee9"));
        QVERIFY(!bridge.prefersDark());
        QCOMPARE(bridge.motionScale(), 1.0);
    }

    void followsKdeglobalsEdits()
    {
        QTemporaryDir dir;
        const QString path = dir.path() + QStringLiteral("/kdeglobals");
        writeFile(path, "[Colors:Window]\nBackgroundNormal=239,240,241\n");
        ThemeBridge bridge(path, false);
        QVERIFY(!bridge.prefersDark());
        QSignalSpy spy(&bridge, &ThemeBridge::changed);
        writeFile(path, "[Colors:Window]\nBackgroundNormal=20,20,20\n[KDE]\nAnimationDurationFactor=0\n");
        QTRY_VERIFY(spy.count() > 0);
        QVERIFY(bridge.prefersDark());
        QCOMPARE(bridge.motionScale(), 0.0);
    }

    void schemeJsonFallsBackToTheAccent()
    {
        QTemporaryDir dir;
        const QString path = dir.path() + QStringLiteral("/kdeglobals");
        writeFile(path, "[General]\nAccentColor=103,80,164\n");
        ThemeBridge bridge(path, false);
        const QJsonObject o = QJsonDocument::fromJson(bridge.schemeJson(QString(), false, false).toUtf8()).object();
        QCOMPARE(o.value(QStringLiteral("primary")).toString(), QStringLiteral("#ff6f19ff"));
    }
};

QTEST_GUILESS_MAIN(ThemeBridgeTest)
#include "ThemeBridgeTest.moc"
