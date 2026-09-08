#include "RsvpEngine.h"

#include <algorithm>

#include "RsvpTokenizer.h"

namespace {
// Upper bound on the dimmed trailing-context preview, in characters. Keeps the
// reader from rendering a whole long sentence after the flashed word.
constexpr int kTrailingContextMaxChars = 90;
} // namespace

RsvpEngine::RsvpEngine(QObject *parent)
    : QObject(parent)
{
    m_timer.setSingleShot(true);
    connect(&m_timer, &QTimer::timeout, this, [this]() {
        advance();
        if (m_isPlaying) {
            scheduleTick();
        }
    });
}

void RsvpEngine::loadText(const QString &text)
{
    m_sourceText = text;
    retokenize(false);
    emit textLoaded();
}

void RsvpEngine::retokenize(bool preservePosition)
{
    const float fraction = (preservePosition && !m_chunks.isEmpty())
        ? static_cast<float>(m_currentIndex) / m_chunks.size()
        : 0.0f;

    m_chunks = RsvpTokenizer::tokenize(m_sourceText, m_settings);

    if (preservePosition && !m_chunks.isEmpty()) {
        const int chunkCount = static_cast<int>(m_chunks.size());
        m_currentIndex = std::clamp(static_cast<int>(fraction * chunkCount), 0, chunkCount - 1);
    } else {
        m_currentIndex = 0;
    }
    emit chunkChanged();
}

void RsvpEngine::play()
{
    if (m_chunks.isEmpty() || isFinished()) {
        return;
    }
    m_isPlaying = true;
    emit playingChanged();
    scheduleTick();
}

void RsvpEngine::pause()
{
    m_isPlaying = false;
    m_timer.stop();
    emit playingChanged();
}

void RsvpEngine::togglePlayPause()
{
    if (m_isPlaying) {
        pause();
    } else {
        play();
    }
}

void RsvpEngine::restart()
{
    m_timer.stop();
    m_isPlaying = false;
    m_currentIndex = 0;
    emit playingChanged();
    emit chunkChanged();
}

void RsvpEngine::stepForward()
{
    pause();
    if (m_currentIndex < m_chunks.size() - 1) {
        ++m_currentIndex;
    }
    emit chunkChanged();
}

void RsvpEngine::stepBackward()
{
    pause();
    if (m_currentIndex > 0) {
        --m_currentIndex;
    }
    emit chunkChanged();
}

void RsvpEngine::seekTo(int index)
{
    pause();
    if (m_chunks.isEmpty()) {
        m_currentIndex = 0;
    } else {
        m_currentIndex = std::clamp(index, 0, static_cast<int>(m_chunks.size()) - 1);
    }
    emit chunkChanged();
}

void RsvpEngine::advance()
{
    if (!m_isPlaying) {
        return;
    }
    if (m_currentIndex >= m_chunks.size() - 1) {
        m_isPlaying = false;
        m_currentIndex = m_chunks.size();
        emit playingChanged();
        emit chunkChanged();
        emit finished();
        return;
    }
    ++m_currentIndex;
    emit chunkChanged();
}

void RsvpEngine::scheduleTick()
{
    if (m_currentIndex < 0 || m_currentIndex >= m_chunks.size()) {
        return;
    }
    m_timer.start(static_cast<int>(m_chunks.at(m_currentIndex).delayMillis));
}

QString RsvpEngine::currentText() const
{
    return (m_currentIndex >= 0 && m_currentIndex < m_chunks.size()) ? m_chunks.at(m_currentIndex).displayText : QString();
}

int RsvpEngine::orpIndex() const
{
    return (m_currentIndex >= 0 && m_currentIndex < m_chunks.size()) ? m_chunks.at(m_currentIndex).orpIndex : 0;
}

bool RsvpEngine::isFinished() const
{
    return !m_chunks.isEmpty() && m_currentIndex >= m_chunks.size();
}

float RsvpEngine::progress() const
{
    if (m_chunks.isEmpty()) {
        return 0.0f;
    }
    return static_cast<float>(std::min(m_currentIndex + 1, static_cast<int>(m_chunks.size()))) / m_chunks.size();
}

qint64 RsvpEngine::remainingMillis() const
{
    qint64 total = 0;
    for (int i = m_currentIndex; i < m_chunks.size(); ++i) {
        total += m_chunks.at(i).delayMillis;
    }
    return total;
}

int RsvpEngine::wordsRemaining() const
{
    int total = 0;
    for (int i = std::max(0, m_currentIndex); i < m_chunks.size(); ++i) {
        total += m_chunks.at(i).wordCount;
    }
    return total;
}

int RsvpEngine::totalWords() const
{
    if (m_chunks.isEmpty()) {
        return 0;
    }
    const RsvpChunk &last = m_chunks.last();
    return last.wordStart + last.wordCount;
}

QString RsvpEngine::trailingContext() const
{
    if (m_currentIndex < 0 || m_currentIndex >= m_chunks.size()) {
        return QString();
    }
    // Nothing to preview if the flashed chunk already closes a sentence or
    // paragraph -- the next words belong to a new thought.
    if (m_chunks.at(m_currentIndex).isSentenceEnd || m_chunks.at(m_currentIndex).isParagraphEnd) {
        return QString();
    }

    QString context;
    for (int i = m_currentIndex + 1; i < m_chunks.size(); ++i) {
        const RsvpChunk &chunk = m_chunks.at(i);
        if (!context.isEmpty()) {
            context += QLatin1Char(' ');
        }
        context += chunk.displayText;
        if (chunk.isSentenceEnd || chunk.isParagraphEnd || context.length() >= kTrailingContextMaxChars) {
            break;
        }
    }
    return context;
}

void RsvpEngine::setWordsPerMinute(int value)
{
    if (m_settings.wordsPerMinute == value) {
        return;
    }
    m_settings.wordsPerMinute = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setChunkSize(int value)
{
    if (m_settings.chunkSize == value) {
        return;
    }
    m_settings.chunkSize = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setSentenceEndPauseMultiplier(double value)
{
    if (qFuzzyCompare(m_settings.sentenceEndPauseMultiplier, value)) {
        return;
    }
    m_settings.sentenceEndPauseMultiplier = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setCommaPauseMultiplier(double value)
{
    if (qFuzzyCompare(m_settings.commaPauseMultiplier, value)) {
        return;
    }
    m_settings.commaPauseMultiplier = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setParagraphPauseMultiplier(double value)
{
    if (qFuzzyCompare(m_settings.paragraphPauseMultiplier, value)) {
        return;
    }
    m_settings.paragraphPauseMultiplier = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setLongWordThreshold(int value)
{
    if (m_settings.longWordThreshold == value) {
        return;
    }
    m_settings.longWordThreshold = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setSettings(const RsvpSettings &settings)
{
    m_settings = settings;
    retokenize(true);
    emit settingsChanged();
}
