#include "ScreenInhibitor.h"

#include <QDBusInterface>
#include <QDBusReply>

ScreenInhibitor::ScreenInhibitor(QObject *parent)
    : QObject(parent)
{
}

ScreenInhibitor::~ScreenInhibitor()
{
    if (m_held) {
        release();
    }
}

void ScreenInhibitor::inhibit()
{
    if (m_held) {
        return;
    }
    // Record intent first, so isInhibited() is right even where no bus answers.
    m_held = true;
    m_cookie = 0;

    QDBusInterface screenSaver(
        QStringLiteral("org.freedesktop.ScreenSaver"),
        QStringLiteral("/org/freedesktop/ScreenSaver"),
        QStringLiteral("org.freedesktop.ScreenSaver"));
    if (screenSaver.isValid()) {
        const QDBusReply<uint> reply = screenSaver.call(
            QStringLiteral("Inhibit"),
            QStringLiteral("io.github.farprince.rsvpreader"),
            QStringLiteral("Reading in progress"));
        if (reply.isValid()) {
            m_cookie = reply.value();
        }
    }
    emit inhibitedChanged();
}

void ScreenInhibitor::release()
{
    if (!m_held) {
        return;
    }
    m_held = false;

    if (m_cookie != 0) {
        QDBusInterface screenSaver(
            QStringLiteral("org.freedesktop.ScreenSaver"),
            QStringLiteral("/org/freedesktop/ScreenSaver"),
            QStringLiteral("org.freedesktop.ScreenSaver"));
        if (screenSaver.isValid()) {
            screenSaver.call(QStringLiteral("UnInhibit"), m_cookie);
        }
    }
    m_cookie = 0;
    emit inhibitedChanged();
}
