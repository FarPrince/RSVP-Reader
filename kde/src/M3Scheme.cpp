#include "M3Scheme.h"

#include <QJsonDocument>
#include <QJsonObject>

#include <utility>
#include <vector>

#include "cpp/cam/hct.h"
#include "cpp/dynamiccolor/material_dynamic_colors.h"
#include "cpp/scheme/scheme_expressive.h"
#include "cpp/scheme/scheme_tonal_spot.h"
#include "cpp/scheme/scheme_vibrant.h"

namespace mcu = material_color_utilities;
using MDC = mcu::MaterialDynamicColors;

namespace {

using Role = std::pair<const char *, Argb32>;

std::vector<Role> build(Argb32 seed, bool dark, bool black)
{
    const mcu::Hct hct(static_cast<mcu::Argb>(0xFF000000u | (seed & 0xFFFFFFu)));
    const mcu::SchemeTonalSpot calm(hct, dark);
    const mcu::SchemeVibrant vivid(hct, dark);
    const mcu::SchemeExpressive bold(hct, dark);
    auto c = [](mcu::DynamicColor color, const mcu::DynamicScheme &s) {
        return static_cast<Argb32>(color.GetArgb(s));
    };

    std::vector<Role> roles = {
        {"primary", c(MDC::Primary(), vivid)},
        {"onPrimary", c(MDC::OnPrimary(), vivid)},
        {"primaryContainer", c(MDC::PrimaryContainer(), vivid)},
        {"onPrimaryContainer", c(MDC::OnPrimaryContainer(), vivid)},
        {"inversePrimary", c(MDC::InversePrimary(), vivid)},
        {"secondary", c(MDC::Secondary(), bold)},
        {"onSecondary", c(MDC::OnSecondary(), bold)},
        {"secondaryContainer", c(MDC::SecondaryContainer(), bold)},
        {"onSecondaryContainer", c(MDC::OnSecondaryContainer(), bold)},
        {"tertiary", c(MDC::Tertiary(), bold)},
        {"onTertiary", c(MDC::OnTertiary(), bold)},
        {"tertiaryContainer", c(MDC::TertiaryContainer(), bold)},
        {"onTertiaryContainer", c(MDC::OnTertiaryContainer(), bold)},
        {"error", c(MDC::Error(), calm)},
        {"onError", c(MDC::OnError(), calm)},
        {"errorContainer", c(MDC::ErrorContainer(), calm)},
        {"onErrorContainer", c(MDC::OnErrorContainer(), calm)},
        {"surface", c(MDC::Surface(), calm)},
        {"onSurface", c(MDC::OnSurface(), calm)},
        {"onSurfaceVariant", c(MDC::OnSurfaceVariant(), calm)},
        {"surfaceContainerLowest", c(MDC::SurfaceContainerLowest(), calm)},
        {"surfaceContainerLow", c(MDC::SurfaceContainerLow(), calm)},
        {"surfaceContainer", c(MDC::SurfaceContainer(), calm)},
        {"surfaceContainerHigh", c(MDC::SurfaceContainerHigh(), calm)},
        {"surfaceContainerHighest", c(MDC::SurfaceContainerHighest(), calm)},
        {"inverseSurface", c(MDC::InverseSurface(), calm)},
        {"onInverseSurface", c(MDC::InverseOnSurface(), calm)},
        {"outline", c(MDC::Outline(), calm)},
        {"outlineVariant", c(MDC::OutlineVariant(), calm)},
    };

    if (dark && black) {
        auto find = [&roles](const char *name) -> Argb32 & {
            for (auto &r : roles)
                if (qstrcmp(r.first, name) == 0)
                    return r.second;
            Q_UNREACHABLE();
        };
        // Each container steps down to the one below it; the page itself is black.
        const Argb32 lowest = find("surfaceContainerLowest");
        const Argb32 low = find("surfaceContainerLow");
        const Argb32 mid = find("surfaceContainer");
        const Argb32 high = find("surfaceContainerHigh");
        find("surfaceContainerHighest") = high;
        find("surfaceContainerHigh") = mid;
        find("surfaceContainer") = low;
        find("surfaceContainerLow") = lowest;
        find("surfaceContainerLowest") = 0xFF000000u;
        find("surface") = 0xFF000000u;
    }
    return roles;
}

QString hex(Argb32 argb)
{
    return QStringLiteral("#%1").arg(argb, 8, 16, QLatin1Char('0'));
}

} // namespace

QString M3Scheme::json(Argb32 seed, bool dark, bool black)
{
    QJsonObject o;
    for (const auto &r : build(seed, dark, black))
        o.insert(QLatin1String(r.first), hex(r.second));
    return QString::fromUtf8(QJsonDocument(o).toJson(QJsonDocument::Compact));
}

Argb32 M3Scheme::role(Argb32 seed, bool dark, bool black, const QString &name)
{
    for (const auto &r : build(seed, dark, black))
        if (name == QLatin1String(r.first))
            return r.second;
    return 0;
}
