#include "SettingsStore.h"

SettingsStore::SettingsStore(const QString &filePath, QObject *parent)
    : QObject(parent)
    , m_settings(filePath, QSettings::IniFormat)
{
}

RsvpSettings SettingsStore::load() const
{
    RsvpSettings settings;
    // Clamp: an out-of-range or corrupt ini value (chunkSize <= 0, or
    // wordsPerMinute <= 0) would otherwise reach RsvpTokenizer::tokenize()
    // unchecked -- chunkSize <= 0 makes every chunk group empty (crash on
    // group.last()) and wordsPerMinute <= 0 divides by zero in
    // baseDelayMillisPerWord().
    settings.wordsPerMinute = qBound(
        60, m_settings.value(QStringLiteral("wordsPerMinute"), settings.wordsPerMinute).toInt(), 1500);
    settings.chunkSize = qBound(
        1, m_settings.value(QStringLiteral("chunkSize"), settings.chunkSize).toInt(), 6);
    settings.sentenceEndPauseMultiplier =
        m_settings.value(QStringLiteral("sentenceEndPauseMultiplier"), settings.sentenceEndPauseMultiplier).toDouble();
    settings.commaPauseMultiplier =
        m_settings.value(QStringLiteral("commaPauseMultiplier"), settings.commaPauseMultiplier).toDouble();
    settings.paragraphPauseMultiplier =
        m_settings.value(QStringLiteral("paragraphPauseMultiplier"), settings.paragraphPauseMultiplier).toDouble();
    settings.longWordThreshold =
        m_settings.value(QStringLiteral("longWordThreshold"), settings.longWordThreshold).toInt();
    settings.longWordExtraMillisPerChar =
        m_settings.value(QStringLiteral("longWordExtraMillisPerChar"), settings.longWordExtraMillisPerChar).toDouble();
    return settings;
}

void SettingsStore::save(const RsvpSettings &settings)
{
    m_settings.setValue(QStringLiteral("wordsPerMinute"), settings.wordsPerMinute);
    m_settings.setValue(QStringLiteral("chunkSize"), settings.chunkSize);
    m_settings.setValue(QStringLiteral("sentenceEndPauseMultiplier"), settings.sentenceEndPauseMultiplier);
    m_settings.setValue(QStringLiteral("commaPauseMultiplier"), settings.commaPauseMultiplier);
    m_settings.setValue(QStringLiteral("paragraphPauseMultiplier"), settings.paragraphPauseMultiplier);
    m_settings.setValue(QStringLiteral("longWordThreshold"), settings.longWordThreshold);
    m_settings.setValue(QStringLiteral("longWordExtraMillisPerChar"), settings.longWordExtraMillisPerChar);
    m_settings.sync();
    emit changed();
}

QString SettingsStore::fontFamily() const
{
    return m_settings.value(QStringLiteral("fontFamily"), QStringLiteral("sans")).toString();
}

void SettingsStore::setFontFamily(const QString &value)
{
    m_settings.setValue(QStringLiteral("fontFamily"), value);
    emit changed();
}

int SettingsStore::fontSizeSp() const
{
    return m_settings.value(QStringLiteral("fontSizeSp"), 42).toInt();
}

void SettingsStore::setFontSizeSp(int value)
{
    m_settings.setValue(QStringLiteral("fontSizeSp"), value);
    emit changed();
}

bool SettingsStore::highlightOrp() const
{
    return m_settings.value(QStringLiteral("highlightOrp"), true).toBool();
}

void SettingsStore::setHighlightOrp(bool value)
{
    m_settings.setValue(QStringLiteral("highlightOrp"), value);
    emit changed();
}

bool SettingsStore::useExternalReadability() const
{
    return m_settings.value(QStringLiteral("useExternalReadability"), true).toBool();
}

void SettingsStore::setUseExternalReadability(bool value)
{
    m_settings.setValue(QStringLiteral("useExternalReadability"), value);
    emit changed();
}

double SettingsStore::pivotFraction() const
{
    return m_settings.value(QStringLiteral("pivotFraction"), 0.35).toDouble();
}

void SettingsStore::setPivotFraction(double value)
{
    if (qAbs(pivotFraction() - value) < 1e-6) {
        return;
    }
    m_settings.setValue(QStringLiteral("pivotFraction"), value);
    emit changed();
}

double SettingsStore::readerVerticalFraction() const
{
    return m_settings.value(QStringLiteral("readerVerticalFraction"), 0.5).toDouble();
}

void SettingsStore::setReaderVerticalFraction(double value)
{
    if (qAbs(readerVerticalFraction() - value) < 1e-6) {
        return;
    }
    m_settings.setValue(QStringLiteral("readerVerticalFraction"), value);
    emit changed();
}

bool SettingsStore::anchorFirstLetter() const
{
    return m_settings.value(QStringLiteral("anchorFirstLetter"), false).toBool();
}

void SettingsStore::setAnchorFirstLetter(bool value)
{
    m_settings.setValue(QStringLiteral("anchorFirstLetter"), value);
    emit changed();
}

qint64 SettingsStore::lastSessionId() const
{
    return m_settings.value(QStringLiteral("lastSessionId"), 0).toLongLong();
}

void SettingsStore::setLastSessionId(qint64 value)
{
    if (lastSessionId() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("lastSessionId"), value);
    emit changed();
}

QRect SettingsStore::windowGeometry() const
{
    return m_settings.value(QStringLiteral("windowGeometry")).toRect();
}

void SettingsStore::setWindowGeometry(const QRect &value)
{
    if (windowGeometry() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("windowGeometry"), value);
    emit changed();
}

bool SettingsStore::windowMaximized() const
{
    return m_settings.value(QStringLiteral("windowMaximized"), true).toBool();
}

void SettingsStore::setWindowMaximized(bool value)
{
    if (windowMaximized() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("windowMaximized"), value);
    emit changed();
}

QString SettingsStore::themeName() const
{
    return m_settings.value(QStringLiteral("themeName"), QStringLiteral("system")).toString();
}

void SettingsStore::setThemeName(const QString &value)
{
    if (themeName() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("themeName"), value);
    emit changed();
}

QString SettingsStore::accentColor() const
{
    return m_settings.value(QStringLiteral("accentColor"), QString()).toString();
}

void SettingsStore::setAccentColor(const QString &value)
{
    if (accentColor() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("accentColor"), value);
    emit changed();
}

QString SettingsStore::readerFontFamily() const
{
    return m_settings.value(QStringLiteral("readerFontFamily"), QString()).toString();
}

void SettingsStore::setReaderFontFamily(const QString &value)
{
    if (readerFontFamily() == value) {
        return;
    }
    m_settings.setValue(QStringLiteral("readerFontFamily"), value);
    emit changed();
}
