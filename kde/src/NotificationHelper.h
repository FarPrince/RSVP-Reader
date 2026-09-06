#pragma once

#include <QObject>
#include <QString>

/**
 * Sends a desktop notification via the freedesktop.org DBus Notifications
 * spec directly (org.freedesktop.Notifications), rather than depending on
 * KNotifications -- works on any spec-compliant desktop, Plasma included.
 */
class NotificationHelper : public QObject
{
    Q_OBJECT
public:
    explicit NotificationHelper(QObject *parent = nullptr);

    Q_INVOKABLE void notify(const QString &summary, const QString &body);
};
