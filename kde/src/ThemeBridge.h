#pragma once

#include <QFileSystemWatcher>
#include <QObject>
#include <QString>

class QDBusVariant;

/**
 * What the desktop says about colour and motion, for the Material 3 Expressive
 * UI:
 *
 *  - `accentColor`: the desktop accent ("#rrggbb"), from the settings portal's
 *    org.freedesktop.appearance accent-color, else kdeglobals'
 *    [General] AccentColor, else Breeze blue. Updated live.
 *  - `prefersDark`: the portal's color-scheme (1 = dark), else the lightness of
 *    kdeglobals' [Colors:Window] BackgroundNormal.
 *  - `motionScale`: kdeglobals' [KDE] AnimationDurationFactor (0 = no
 *    animation), which every M3E duration is multiplied by.
 *
 * `schemeJson()` turns a seed into a scheme (see M3Scheme).
 */
class ThemeBridge : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QString accentColor READ accentColor NOTIFY changed)
    Q_PROPERTY(bool prefersDark READ prefersDark NOTIFY changed)
    Q_PROPERTY(double motionScale READ motionScale NOTIFY changed)

public:
    /** `kdeglobalsPath` empty = ~/.config/kdeglobals. `usePortal` false skips
     *  D-Bus entirely (tests). */
    explicit ThemeBridge(const QString &kdeglobalsPath = QString(), bool usePortal = true,
                         QObject *parent = nullptr);

    QString accentColor() const;
    bool prefersDark() const;
    double motionScale() const { return m_motionScale; }

    /** `seed` is "#rrggbb" (anything QColor parses); an invalid one falls back
     *  to accentColor(). */
    Q_INVOKABLE QString schemeJson(const QString &seed, bool dark, bool black) const;

signals:
    void changed();

private slots:
    void onPortalSettingChanged(const QString &ns, const QString &key, const QDBusVariant &value);

private:
    void readKdeglobals();
    void readPortal();
    void applyPortalValue(const QString &key, const QVariant &value);

    QString m_kdeglobalsPath;
    QFileSystemWatcher m_watcher;

    QString m_portalAccent;    // empty = portal gave none
    int m_portalScheme = -1;   // -1 unknown, 0 no preference, 1 dark, 2 light
    QString m_kdeAccent;
    bool m_kdeDark = false;
    double m_motionScale = 1.0;
};
