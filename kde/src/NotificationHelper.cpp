#include "NotificationHelper.h"

#include <QDBusInterface>
#include <QStringList>
#include <QVariantMap>

NotificationHelper::NotificationHelper(QObject *parent)
    : QObject(parent)
{
}

void NotificationHelper::notify(const QString &summary, const QString &body)
{
    QDBusInterface notifications(
        QStringLiteral("org.freedesktop.Notifications"),
        QStringLiteral("/org/freedesktop/Notifications"),
        QStringLiteral("org.freedesktop.Notifications"));
    if (!notifications.isValid()) {
        return;
    }

    notifications.call(
        QStringLiteral("Notify"),
        QStringLiteral("RSVP Reader"),
        quint32(0),
        QStringLiteral("io.github.farprince.rsvpreader"),
        summary,
        body,
        QStringList(),
        QVariantMap(),
        qint32(5000));
}
