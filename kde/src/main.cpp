#include <QApplication>
#include <QClipboard>
#include <QCommandLineParser>
#include <QDir>
#include <QIcon>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QStandardPaths>
#include <QUrl>

#include "ArticleFetcher.h"
#include "DocumentLoader.h"
#include "LibraryModel.h"
#include "NotificationHelper.h"
#include "RsvpEngine.h"
#include "ScreenInhibitor.h"
#include "SettingsStore.h"
#include "SingleInstanceGuard.h"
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
    app.setApplicationVersion(QStringLiteral("0.1.3"));
    app.setOrganizationDomain(QStringLiteral("github.io.farprince"));
    app.setDesktopFileName(QStringLiteral("io.github.farprince.rsvpreader"));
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
    SingleInstanceGuard guard(QStringLiteral("io.github.farprince.rsvpreader"));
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
    qmlEngine.rootContext()->setContextProperty(QStringLiteral("startupResumeId"), startupResumeId);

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

    return app.exec();
}
