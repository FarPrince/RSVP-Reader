#pragma once

#include <QMenu>
#include <QObject>
#include <QSystemTrayIcon>

/** A Plasma-visible tray icon (renders as a StatusNotifierItem) with a quick menu. */
class TrayIcon : public QObject
{
    Q_OBJECT
public:
    explicit TrayIcon(QObject *parent = nullptr);

signals:
    void showRequested();
    void readClipboardRequested();
    void quitRequested();

private:
    QSystemTrayIcon m_trayIcon;
    QMenu m_menu;
};
