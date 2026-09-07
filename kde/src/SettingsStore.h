#pragma once

#include <QObject>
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

signals:
    void changed();

private:
    QSettings m_settings;
};
