#include <QApplication>
#include <QClipboard>
#include <QCommandLineParser>
#include <QDir>
#include <QIcon>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QQuickWindow>
#include <QStandardPaths>
#include <QTimer>
#include <QWheelEvent>
#include <QUrl>

#include "ArticleFetcher.h"
#include "DocumentLoader.h"
#include "LibraryModel.h"
#include "NotificationHelper.h"
#include "RsvpEngine.h"
#include "ScreenInhibitor.h"
#include "SettingsStore.h"
#include "SingleInstanceGuard.h"
#include "ThemeBridge.h"
#include "TrayIcon.h"

namespace {

RsvpSettings settingsFromStore(const SettingsStore &store)
{
    return store.load();
}

} // namespace

int main(int argc, char *argv[])
{
    QApplication app(argc, argv);
    app.setApplicationName(QStringLiteral("RSVP Reader"));
#ifdef RSVP_VERSION
    app.setApplicationVersion(QStringLiteral(RSVP_VERSION));
#endif
    app.setOrganizationDomain(QStringLiteral("github.io.farprince"));
    app.setDesktopFileName(QStringLiteral("io.github.farprince.rsvpreader"));
    // Give the window an icon directly, so the Task Manager shows one even for an
    // uninstalled dev build (no .desktop on XDG_DATA_DIRS for KWin to resolve the
    // app_id against). When installed, the themed hicolor icon wins; the embedded
    // SVG is the fallback.
    app.setWindowIcon(QIcon::fromTheme(QStringLiteral("io.github.farprince.rsvpreader"),
                                       QIcon(QStringLiteral(":/io.github.farprince.rsvpreader.svg"))));
    app.setQuitOnLastWindowClosed(false); // keep running in the tray after the window closes

    QCommandLineParser parser;
    parser.setApplicationDescription(QStringLiteral("An RSVP (speed-reading) app for Plasma."));
    parser.addHelpOption();
    parser.addVersionOption();
    parser.addPositionalArgument(QStringLiteral("text-or-url"),
                                  QStringLiteral("Text or a URL to start reading immediately."));
    parser.process(app);
    const QString initialArg = parser.positionalArguments().value(0);

    // A second launch (e.g. "Open With" from Dolphin, or a plain CLI invocation)
    // forwards its argument to this instance instead of opening a second window.
    // The key isn't scoped to a display, so a debug instance on a separate
    // (e.g. virtual) compositor would otherwise forward into a real running
    // one -- RSVP_TEST_INSTANCE_KEY_SUFFIX lets a debug launch opt into its own
    // instance namespace instead.
    QString instanceKey = QStringLiteral("io.github.farprince.rsvpreader");
    if (const QString suffix = qEnvironmentVariable("RSVP_TEST_INSTANCE_KEY_SUFFIX"); !suffix.isEmpty())
        instanceKey += suffix;
    SingleInstanceGuard guard(instanceKey);
    if (!guard.tryBecomePrimary(initialArg)) {
        return 0;
    }

    const QString configDir = QStandardPaths::writableLocation(QStandardPaths::AppConfigLocation);
    QDir().mkpath(configDir);
    SettingsStore settingsStore(configDir + QStringLiteral("/rsvp-reader.ini"));

    RsvpEngine engine;
    engine.setSettings(settingsFromStore(settingsStore));

    // Persist engine settings (WPM, chunk size, pause tuning) whenever they
    // change -- SettingsStore::save() otherwise had no caller, so tuning was
    // lost on restart.
    QObject::connect(&engine, &RsvpEngine::settingsChanged, &settingsStore, [&]() {
        settingsStore.save(engine.settings());
    });

    ScreenInhibitor screenInhibitor;

    const QString dataDir = QStandardPaths::writableLocation(QStandardPaths::AppDataLocation);
    QDir().mkpath(dataDir);
    LibraryModel library(dataDir + QStringLiteral("/library.sqlite"), QStringLiteral("primary"));

    ArticleFetcher fetcher;
    fetcher.setUseExternalReadability(settingsStore.useExternalReadability());
    QObject::connect(&settingsStore, &SettingsStore::changed, &fetcher, [&]() {
        fetcher.setUseExternalReadability(settingsStore.useExternalReadability());
    });

    DocumentLoader documentLoader(&fetcher);

    // The Plasma accent, light/dark preference and animation speed, for the Material 3 Expressive theme.
    ThemeBridge themeBridge(QString(), !qEnvironmentVariableIsSet("RSVP_TEST_NO_PORTAL"));

    NotificationHelper notifications;
    TrayIcon tray;

    // A plain launch (no text/URL argument) resumes the last session read.
    const qint64 startupResumeId = initialArg.isEmpty() ? settingsStore.lastSessionId() : 0;

    QQmlApplicationEngine qmlEngine;
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("rsvpEngine"), &engine);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("settingsStore"), &settingsStore);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("libraryModel"), &library);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("articleFetcher"), &fetcher);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("documentLoader"), &documentLoader);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("notificationHelper"), &notifications);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("screenInhibitor"), &screenInhibitor);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("themeBridge"), &themeBridge);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("startupResumeId"), startupResumeId);
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("uiTestMode"),
        qEnvironmentVariableIsSet("RSVP_TEST_FOCUS_CYCLE"));

    QObject::connect(&tray, &TrayIcon::quitRequested, &qmlEngine, [&]() {
        const auto roots = qmlEngine.rootObjects();
        if (!roots.isEmpty()) {
            QMetaObject::invokeMethod(roots.first(), "saveProgress");
        }
        app.quit();
    });
    QObject::connect(&tray, &TrayIcon::readClipboardRequested, [&]() {
        const QString text = QGuiApplication::clipboard()->text();
        if (!text.isEmpty()) {
            documentLoader.open(text);
        }
    });
    QObject::connect(&tray, &TrayIcon::showRequested, &qmlEngine, [&qmlEngine]() {
        const auto rootObjects = qmlEngine.rootObjects();
        if (!rootObjects.isEmpty()) {
            QMetaObject::invokeMethod(rootObjects.first(), "show");
            QMetaObject::invokeMethod(rootObjects.first(), "raise");
        }
    });

    QObject::connect(&guard, &SingleInstanceGuard::messageReceived, &documentLoader, [&](const QString &message) {
        if (!message.isEmpty()) {
            documentLoader.open(message);
        }
    });

    QObject::connect(&engine, &RsvpEngine::finished, &notifications, [&]() {
        notifications.notify(QStringLiteral("RSVP Reader"), QStringLiteral("Finished reading."));
    });

    // loadFromModule (not a hardcoded qrc: path) resolves the QML module by
    // URI. CMakeLists sets QTP0001 NEW so the compiled-in module lives at
    // qrc:/qt/qml/<URI>, which is on QML's default import path -- so this works
    // from an installed binary, not just the build tree.
    qmlEngine.loadFromModule(QStringLiteral("io.github.farprince.rsvpreader"), QStringLiteral("Main"));
    if (qmlEngine.rootObjects().isEmpty()) {
        return -1;
    }

    if (!initialArg.isEmpty()) {
        documentLoader.open(initialArg);
    }

    // --- Headless UI test harness (env-guarded; no effect in normal use) -------
    // RSVP_TEST_SHOT_DIR: grab the window to <dir>/shot.png every second.
    // RSVP_TEST_OPEN_SETTINGS=1: open the Settings page shortly after launch.
    // RSVP_TEST_GEOMETRY=WxH: resize the window after launch.
    if (auto *win = qobject_cast<QQuickWindow *>(qmlEngine.rootObjects().constFirst())) {
        auto applyGeom = [win](const QString &spec) {
            const auto wh = spec.split(QLatin1Char('x'));
            if (wh.size() == 2) {
                win->setVisibility(QWindow::Windowed);
                win->setGeometry(0, 0, wh[0].toInt(), wh[1].toInt());
            }
        };
        if (const QString geom = qEnvironmentVariable("RSVP_TEST_GEOMETRY"); !geom.isEmpty()) {
            QTimer::singleShot(500, win, [applyGeom, geom]() { applyGeom(geom); });
            QTimer::singleShot(1500, win, [applyGeom, geom]() { applyGeom(geom); });
        }
        // RSVP_TEST_RESIZE=WxH@ms[,WxH@ms...]: schedule follow-up resizes.
        if (const QString seq = qEnvironmentVariable("RSVP_TEST_RESIZE"); !seq.isEmpty()) {
            for (const QString &step : seq.split(QLatin1Char(','))) {
                const auto parts = step.split(QLatin1Char('@'));
                if (parts.size() == 2) {
                    const QString sz = parts[0];
                    QTimer::singleShot(parts[1].toInt(), win, [applyGeom, sz]() { applyGeom(sz); });
                }
            }
        }
        if (qEnvironmentVariableIntValue("RSVP_TEST_OPEN_SETTINGS") == 1) {
            QTimer::singleShot(700, win, [win]() { QMetaObject::invokeMethod(win, "openSettings"); });
        }
        // RSVP_TEST_OPEN_DOCVIEW=1: open the scrollable normal view a moment
        // after launch (pair with a text/URL argument so there is content).
        if (qEnvironmentVariableIntValue("RSVP_TEST_OPEN_DOCVIEW") == 1) {
            QTimer::singleShot(900, win, [win]() { QMetaObject::invokeMethod(win, "openDocumentView"); });
        }
        // RSVP_TEST_OPEN_CHAPTERS=1: open the table-of-contents drawer.
        if (qEnvironmentVariableIntValue("RSVP_TEST_OPEN_CHAPTERS") == 1) {
            QTimer::singleShot(900, win, [win]() { QMetaObject::invokeMethod(win, "openChapters"); });
        }
        // RSVP_TEST_FOCUS_CYCLE=1: toggle focus mode on at 2s, off at 5s, quit at 8s,
        // with window-state transitions logged (see uiTestMode in Main.qml).
        if (qEnvironmentVariableIntValue("RSVP_TEST_FOCUS_CYCLE") == 1) {
            QTimer::singleShot(2000, win, [win]() {
                qWarning("[test] toggle focus ON");
                QMetaObject::invokeMethod(win, "debugToggleFocus");
            });
            QTimer::singleShot(5000, win, [win]() {
                qWarning("[test] toggle focus OFF");
                QMetaObject::invokeMethod(win, "debugToggleFocus");
            });
            QTimer::singleShot(8000, qApp, []() { qApp->quit(); });
        }
        // RSVP_TEST_STEPS="ms:command[:arg];ms:command[:arg];..." -- a scripted, off-screen-friendly driver
        // (pair with QT_QPA_PLATFORM=offscreen and scratch XDG_CONFIG_HOME / XDG_DATA_HOME). Each step calls
        // Main.qml's testStep(command, arg) at its time; "quit" exits. grab:<path> saves the window's pixels.
        if (const QString steps = qEnvironmentVariable("RSVP_TEST_STEPS"); !steps.isEmpty()) {
            for (const QString &step : steps.split(QLatin1Char(';'), Qt::SkipEmptyParts)) {
                const int c1 = step.indexOf(QLatin1Char(':'));
                if (c1 < 0)
                    continue;
                const int at = step.left(c1).toInt();
                const QString rest = step.mid(c1 + 1);
                const int c2 = rest.indexOf(QLatin1Char(':'));
                const QString cmd = c2 < 0 ? rest : rest.left(c2);
                const QString arg = c2 < 0 ? QString() : rest.mid(c2 + 1);
                QTimer::singleShot(at, win, [win, cmd, arg]() {
                    if (cmd == QLatin1String("quit")) {
                        qApp->quit();
                        return;
                    }
                    if (cmd == QLatin1String("wheel")) {
                        // wheel:x,y,angle -- one mouse-wheel notch (angle 120 = one step up) at window point x,y
                        const QStringList p = arg.split(QLatin1Char(','));
                        const QPointF at(p.value(0).toDouble(), p.value(1).toDouble());
                        QWheelEvent ev(at, win->mapToGlobal(at), QPoint(), QPoint(0, p.value(2).toInt()), Qt::NoButton,
                                       Qt::NoModifier, Qt::NoScrollPhase, false);
                        QCoreApplication::sendEvent(win, &ev);
                        return;
                    }
                    if (cmd == QLatin1String("grab")) {
                        const bool ok = win->grabWindow().save(arg);
                        qWarning("[grab] %s %s", qPrintable(arg), ok ? "ok" : "FAILED");
                        return;
                    }
                    QMetaObject::invokeMethod(win, "testStep", Q_ARG(QVariant, cmd), Q_ARG(QVariant, arg));
                });
            }
        }
        if (const QString shotDir = qEnvironmentVariable("RSVP_TEST_SHOT_DIR"); !shotDir.isEmpty()) {
            auto *t = new QTimer(win);
            auto *n = new int(0);
            QObject::connect(t, &QTimer::timeout, win, [win, shotDir, n]() {
                const QImage img = win->grabWindow();
                if (!img.isNull()) {
                    img.save(QStringLiteral("%1/shot-%2.png").arg(shotDir).arg((*n)++ % 20, 2, 10, QLatin1Char('0')));
                }
            });
            t->start(800);
        }
    }

    return app.exec();
}
