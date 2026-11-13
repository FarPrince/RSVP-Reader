#include "ThemeBridge.h"

#include <QDBusArgument>
#include <QDBusConnection>
#include <QDBusMessage>
#include <QDBusPendingCallWatcher>
#include <QDBusPendingReply>
#include <QDBusVariant>
#include <QDir>
#include <QFileInfo>
#include <QSettings>
#include <QStandardPaths>

#include "M3Scheme.h"

namespace {

const QString kPortalService = QStringLiteral("org.freedesktop.portal.Desktop");
const QString kPortalPath = QStringLiteral("/org/freedesktop/portal/desktop");
const QString kSettingsIface = QStringLiteral("org.freedesktop.portal.Settings");
const QString kAppearance = QStringLiteral("org.freedesktop.appearance");
const QString kBreezeBlue = QStringLiteral("#3daee9");

QString hexFromRgb(int r, int g, int b)
{
    return QStringLiteral("#%1%2%3")
        .arg(qBound(0, r, 255), 2, 16, QLatin1Char('0'))
        .arg(qBound(0, g, 255), 2, 16, QLatin1Char('0'))
        .arg(qBound(0, b, 255), 2, 16, QLatin1Char('0'));
}

// kdeglobals colours are "r,g,b"; QSettings reads an unquoted comma list as a
// QStringList.
bool rgbFromSetting(const QVariant &v, int &r, int &g, int &b)
{
    QStringList parts = v.toStringList();
    if (parts.size() == 1)
        parts = parts.first().split(QLatin1Char(','));
    if (parts.size() < 3)
        return false;
    bool ok1 = false, ok2 = false, ok3 = false;
    r = parts[0].trimmed().toInt(&ok1);
    g = parts[1].trimmed().toInt(&ok2);
    b = parts[2].trimmed().toInt(&ok3);
    return ok1 && ok2 && ok3;
}

// Unwraps the nested variants the portal returns (Read wraps twice, ReadOne once).
QVariant unwrap(QVariant v)
{
    while (v.canConvert<QDBusVariant>() && v.userType() == qMetaTypeId<QDBusVariant>())
        v = v.value<QDBusVariant>().variant();
    if (v.userType() == qMetaTypeId<QDBusArgument>()) {
        const QDBusArgument arg = v.value<QDBusArgument>();
        if (arg.currentType() == QDBusArgument::VariantType) {
            QDBusVariant inner;
            arg >> inner;
            return unwrap(inner.variant());
        }
    }
    return v;
}

bool parseHex(const QString &s, Argb32 &out)
{
    QString h = s.trimmed();
    if (h.startsWith(QLatin1Char('#')))
        h.remove(0, 1);
    if (h.size() == 8)
        h = h.right(6); // #aarrggbb
    if (h.size() != 6)
        return false;
    bool ok = false;
    const uint v = h.toUInt(&ok, 16);
    if (!ok)
        return false;
    out = 0xFF000000u | v;
    return true;
}

} // namespace

ThemeBridge::ThemeBridge(const QString &kdeglobalsPath, bool usePortal, QObject *parent)
    : QObject(parent)
    , m_kdeglobalsPath(kdeglobalsPath.isEmpty()
                           ? QStandardPaths::writableLocation(QStandardPaths::GenericConfigLocation)
                                 + QStringLiteral("/kdeglobals")
                           : kdeglobalsPath)
{
    readKdeglobals();

    // KDE rewrites kdeglobals by replacing the file, which drops the watch, so
    // watch the directory too and re-add the file each time.
    const QString dir = QFileInfo(m_kdeglobalsPath).absolutePath();
    m_watcher.addPath(dir);
    if (QFileInfo::exists(m_kdeglobalsPath))
        m_watcher.addPath(m_kdeglobalsPath);
    auto reread = [this]() {
        if (QFileInfo::exists(m_kdeglobalsPath) && !m_watcher.files().contains(m_kdeglobalsPath))
            m_watcher.addPath(m_kdeglobalsPath);
        readKdeglobals();
    };
    connect(&m_watcher, &QFileSystemWatcher::fileChanged, this, reread);
    connect(&m_watcher, &QFileSystemWatcher::directoryChanged, this, reread);

    if (usePortal) {
        QDBusConnection::sessionBus().connect(kPortalService, kPortalPath, kSettingsIface,
                                              QStringLiteral("SettingChanged"), this,
                                              SLOT(onPortalSettingChanged(QString, QString, QDBusVariant)));
        readPortal();
    }
}

QString ThemeBridge::accentColor() const
{
    if (!m_portalAccent.isEmpty())
        return m_portalAccent;
    if (!m_kdeAccent.isEmpty())
        return m_kdeAccent;
    return kBreezeBlue;
}

bool ThemeBridge::prefersDark() const
{
    if (m_portalScheme == 1)
        return true;
    if (m_portalScheme == 2)
        return false;
    return m_kdeDark;
}

QString ThemeBridge::schemeJson(const QString &seed, bool dark, bool black) const
{
    Argb32 rgb = 0;
    if (!parseHex(seed, rgb) && !parseHex(accentColor(), rgb))
        rgb = 0xFF3DAEE9u;
    return M3Scheme::json(rgb, dark, black);
}

void ThemeBridge::readKdeglobals()
{
    const QString oldAccent = accentColor();
    const bool oldDark = prefersDark();
    const double oldScale = m_motionScale;

    QSettings kg(m_kdeglobalsPath, QSettings::IniFormat);
    int r = 0, g = 0, b = 0;
    // QSettings' INI format maps [General] to the top level, so it's plain "AccentColor".
    m_kdeAccent = rgbFromSetting(kg.value(QStringLiteral("AccentColor")), r, g, b)
                      ? hexFromRgb(r, g, b)
                      : QString();
    if (rgbFromSetting(kg.value(QStringLiteral("Colors:Window/BackgroundNormal")), r, g, b)) {
        // relative luminance (sRGB weights, no gamma: plenty for light vs dark)
        m_kdeDark = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0 < 0.5;
    } else {
        m_kdeDark = false;
    }
    bool ok = false;
    const double f = kg.value(QStringLiteral("KDE/AnimationDurationFactor")).toDouble(&ok);
    m_motionScale = ok ? qBound(0.0, f, 4.0) : 1.0;

    if (oldAccent != accentColor() || oldDark != prefersDark() || !qFuzzyCompare(oldScale + 1, m_motionScale + 1))
        emit changed();
}

void ThemeBridge::readPortal()
{
    for (const QString &key : {QStringLiteral("accent-color"), QStringLiteral("color-scheme")}) {
        QDBusMessage msg = QDBusMessage::createMethodCall(kPortalService, kPortalPath, kSettingsIface,
                                                          QStringLiteral("ReadOne"));
        msg << kAppearance << key;
        auto *watcher = new QDBusPendingCallWatcher(QDBusConnection::sessionBus().asyncCall(msg, 2000), this);
        connect(watcher, &QDBusPendingCallWatcher::finished, this, [this, key](QDBusPendingCallWatcher *w) {
            w->deleteLater();
            QDBusPendingReply<QDBusVariant> reply = *w;
            if (!reply.isError()) {
                applyPortalValue(key, unwrap(reply.argumentAt(0)));
                return;
            }
            // Older portals only have Read, which wraps the value once more.
            QDBusMessage legacy = QDBusMessage::createMethodCall(kPortalService, kPortalPath, kSettingsIface,
                                                                 QStringLiteral("Read"));
            legacy << kAppearance << key;
            auto *w2 = new QDBusPendingCallWatcher(QDBusConnection::sessionBus().asyncCall(legacy, 2000), this);
            connect(w2, &QDBusPendingCallWatcher::finished, this, [this, key](QDBusPendingCallWatcher *w2) {
                w2->deleteLater();
                QDBusPendingReply<QDBusVariant> r2 = *w2;
                if (!r2.isError())
                    applyPortalValue(key, unwrap(r2.argumentAt(0)));
            });
        });
    }
}

void ThemeBridge::onPortalSettingChanged(const QString &ns, const QString &key, const QDBusVariant &value)
{
    if (ns == kAppearance)
        applyPortalValue(key, unwrap(value.variant()));
}

void ThemeBridge::applyPortalValue(const QString &key, const QVariant &value)
{
    if (key == QLatin1String("color-scheme")) {
        bool ok = false;
        const int v = value.toInt(&ok);
        const int next = ok ? v : -1;
        if (next != m_portalScheme) {
            m_portalScheme = next;
            emit changed();
        }
        return;
    }
    if (key != QLatin1String("accent-color"))
        return;
    QString next;
    if (value.userType() == qMetaTypeId<QDBusArgument>()) {
        const QDBusArgument arg = value.value<QDBusArgument>();
        double r = -1, g = -1, b = -1;
        arg.beginStructure();
        arg >> r >> g >> b;
        arg.endStructure();
        // The spec says out-of-range values mean "no accent".
        if (r >= 0 && r <= 1 && g >= 0 && g <= 1 && b >= 0 && b <= 1)
            next = hexFromRgb(qRound(r * 255), qRound(g * 255), qRound(b * 255));
    }
    if (next != m_portalAccent) {
        m_portalAccent = next;
        emit changed();
    }
}
