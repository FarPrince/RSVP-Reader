#pragma once

#include <QObject>
#include <QString>

/**
 * Suspends the screensaver / display blanking while text is playing, via the
 * org.freedesktop.ScreenSaver DBus interface (honoured by Plasma, GNOME, and
 * any spec-compliant desktop). Mirrors NotificationHelper: a plain
 * QDBusInterface call guarded by isValid(), no KDE Frameworks dependency.
 *
 * The held/released state is tracked locally regardless of whether a session
 * bus answers, so the state machine stays correct (and unit-testable) on a
 * headless host -- the DBus calls simply become no-ops there.
 */
class ScreenInhibitor : public QObject
{
    Q_OBJECT
    Q_PROPERTY(bool inhibited READ isInhibited NOTIFY inhibitedChanged)

public:
    explicit ScreenInhibitor(QObject *parent = nullptr);
    ~ScreenInhibitor() override;

    bool isInhibited() const { return m_held; }

    /** Ask the desktop to keep the screen awake. No-op if already holding. */
    Q_INVOKABLE void inhibit();
    /** Release a previously acquired inhibition. No-op if not holding. */
    Q_INVOKABLE void release();

signals:
    void inhibitedChanged();

private:
    bool m_held = false;
    uint m_cookie = 0;
};
