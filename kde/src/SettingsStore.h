#pragma once

#include <QObject>
#include <QRect>
#include <QSettings>
#include <QString>

#include "RsvpSettings.h"

/** Persists RsvpSettings to an INI file under XDG_CONFIG_HOME via QSettings. */
class SettingsStore : public QObject
{
    Q_OBJECT
    Q_PROPERTY(QString fontFamily READ fontFamily WRITE setFontFamily NOTIFY changed)
    Q_PROPERTY(int fontSizeSp READ fontSizeSp WRITE setFontSizeSp NOTIFY changed)
    Q_PROPERTY(bool highlightOrp READ highlightOrp WRITE setHighlightOrp NOTIFY changed)
    Q_PROPERTY(bool useExternalReadability READ useExternalReadability WRITE setUseExternalReadability NOTIFY changed)
    Q_PROPERTY(double pivotFraction READ pivotFraction WRITE setPivotFraction NOTIFY changed)
    Q_PROPERTY(double readerVerticalFraction READ readerVerticalFraction WRITE setReaderVerticalFraction NOTIFY changed)
    Q_PROPERTY(bool anchorFirstLetter READ anchorFirstLetter WRITE setAnchorFirstLetter NOTIFY changed)
    Q_PROPERTY(qint64 lastSessionId READ lastSessionId WRITE setLastSessionId NOTIFY changed)
    Q_PROPERTY(QRect windowGeometry READ windowGeometry WRITE setWindowGeometry NOTIFY changed)
    Q_PROPERTY(bool windowMaximized READ windowMaximized WRITE setWindowMaximized NOTIFY changed)
    Q_PROPERTY(QString themeName READ themeName WRITE setThemeName NOTIFY changed)
    Q_PROPERTY(QString accentColor READ accentColor WRITE setAccentColor NOTIFY changed)
    Q_PROPERTY(QString readerFontFamily READ readerFontFamily WRITE setReaderFontFamily NOTIFY changed)

public:
    /** `filePath` is an explicit INI file path (not QSettings' app-name-derived
     *  default location), so tests can point it at a QTemporaryDir. */
    explicit SettingsStore(const QString &filePath, QObject *parent = nullptr);

    RsvpSettings load() const;
    void save(const RsvpSettings &settings);

    QString fontFamily() const;
    void setFontFamily(const QString &value);

    int fontSizeSp() const;
    void setFontSizeSp(int value);

    bool highlightOrp() const;
    void setHighlightOrp(bool value);

    bool useExternalReadability() const;
    void setUseExternalReadability(bool value);

    /** Fixed letter's x as a fraction of the reader band width (0.15–0.6). */
    double pivotFraction() const;
    void setPivotFraction(double value);

    /** Word centre's y as a fraction of the reader band height: 0 = top,
     *  0.5 = centred, 1 = bottom. */
    double readerVerticalFraction() const;
    void setReaderVerticalFraction(double value);

    /** Pin (and highlight) the word's first letter at the fixed column instead
     *  of its ORP pivot letter. */
    bool anchorFirstLetter() const;
    void setAnchorFirstLetter(bool value);

    /** Library id of the last session read, reopened on the next plain launch.
     *  0 = none. */
    qint64 lastSessionId() const;
    void setLastSessionId(qint64 value);

    /** Last non-maximized window geometry; empty/invalid if never saved. */
    QRect windowGeometry() const;
    void setWindowGeometry(const QRect &value);

    /** Whether the window was maximized when last closed. Default true, so a
     *  first run opens maximized. */
    bool windowMaximized() const;
    void setWindowMaximized(bool value);

    /** UI colour scheme: "system" (follow Plasma), "light", "dark" or "black"
     *  (OLED). Default "system". */
    QString themeName() const;
    void setThemeName(const QString &value);

    /** Highlight/accent colour for the reader (pivot letter, focus tick,
     *  progress fill), as a "#rrggbb" string. Empty = use the theme's own
     *  highlight colour. */
    QString accentColor() const;
    void setAccentColor(const QString &value);

    /** Installed font family for the flashed word. Empty = fall back to the
     *  generic fontFamily ("sans"/"serif"/"monospace"). */
    QString readerFontFamily() const;
    void setReaderFontFamily(const QString &value);

signals:
    void changed();

private:
    QSettings m_settings;
};
