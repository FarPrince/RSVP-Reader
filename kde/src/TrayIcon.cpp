#include "TrayIcon.h"

#include <QAction>
#include <QIcon>

TrayIcon::TrayIcon(QObject *parent)
    : QObject(parent)
{
    m_trayIcon.setIcon(
        QIcon::fromTheme(QStringLiteral("io.github.farprince.rsvpreader"),
                          QIcon::fromTheme(QStringLiteral("accessories-text-editor"))));
    m_trayIcon.setToolTip(QStringLiteral("RSVP Reader"));

    QAction *showAction = m_menu.addAction(QStringLiteral("Show"));
    connect(showAction, &QAction::triggered, this, &TrayIcon::showRequested);

    QAction *clipboardAction = m_menu.addAction(QStringLiteral("Read Clipboard"));
    connect(clipboardAction, &QAction::triggered, this, &TrayIcon::readClipboardRequested);

    m_menu.addSeparator();
    QAction *quitAction = m_menu.addAction(QStringLiteral("Quit"));
    connect(quitAction, &QAction::triggered, this, &TrayIcon::quitRequested);

    m_trayIcon.setContextMenu(&m_menu);
    connect(&m_trayIcon, &QSystemTrayIcon::activated, this, [this](QSystemTrayIcon::ActivationReason reason) {
        if (reason == QSystemTrayIcon::Trigger) {
            emit showRequested();
        }
    });

    m_trayIcon.show();
}
