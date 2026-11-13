#include "RsvpEngine.h"

#include <algorithm>

#include <QRegularExpression>
#include <QVariantMap>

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
    connect(this, &RsvpEngine::settingsChanged, this, [this]() { m_resumeEstimates.clear(); });
}

void RsvpEngine::loadText(const QString &text)
{
    loadDocument(text, {}, 0);
}

void RsvpEngine::loadDocument(const QString &text, const QVariantList &chapters, int startWordIndex)
{
    m_sourceText = text;

    m_chapters.clear();
    m_chapters.reserve(chapters.size());
    for (const QVariant &value : chapters) {
        const QVariantMap map = value.toMap();
        m_chapters.append(Chapter{
            map.value(QStringLiteral("title")).toString(),
            map.value(QStringLiteral("startWord")).toInt(),
        });
    }

    retokenize(false); // resets m_currentIndex to 0, emits chunkChanged
    if (startWordIndex > 0 && !m_chunks.isEmpty()) {
        m_currentIndex = chunkIndexForWord(startWordIndex);
        emit chunkChanged();
    }

    emit chaptersChanged();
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
    m_timer.stop();
    // Only a real play -> pause transition is a change: Main.qml saves the reading position on playingChanged, and
    // a spurious emit from a seek on a freshly loaded document used to save position 0 over the row's real one.
    if (!m_isPlaying) {
        return;
    }
    m_isPlaying = false;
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

int RsvpEngine::indexOfUnitStart(int index, bool (*isUnitEnd)(const RsvpChunk &)) const
{
    int i = index;
    while (i > 0 && !isUnitEnd(m_chunks[i - 1])) {
        --i;
    }
    return i;
}

void RsvpEngine::skipToNextUnit(bool (*isUnitEnd)(const RsvpChunk &))
{
    pause();
    if (m_chunks.isEmpty()) {
        return;
    }
    int i = m_currentIndex;
    while (i < m_chunks.size() - 1 && !isUnitEnd(m_chunks[i])) {
        ++i;
    }
    if (i < m_chunks.size() - 1) {
        ++i;
    }
    m_currentIndex = i;
    emit chunkChanged();
}

void RsvpEngine::skipToPreviousUnit(bool (*isUnitEnd)(const RsvpChunk &))
{
    pause();
    if (m_chunks.isEmpty()) {
        return;
    }
    const int start = indexOfUnitStart(m_currentIndex, isUnitEnd);
    m_currentIndex = (start == m_currentIndex && start > 0) ? indexOfUnitStart(start - 1, isUnitEnd) : start;
    emit chunkChanged();
}

void RsvpEngine::skipToNextSentence()
{
    skipToNextUnit([](const RsvpChunk &c) { return c.isSentenceEnd; });
}

void RsvpEngine::skipToPreviousSentence()
{
    skipToPreviousUnit([](const RsvpChunk &c) { return c.isSentenceEnd; });
}

void RsvpEngine::skipToNextParagraph()
{
    skipToNextUnit([](const RsvpChunk &c) { return c.isParagraphEnd; });
}

void RsvpEngine::skipToPreviousParagraph()
{
    skipToPreviousUnit([](const RsvpChunk &c) { return c.isParagraphEnd; });
}

void RsvpEngine::seekTo(int index)
{
    // Move first, then stop: anything listening for the pause (the position save) sees where we landed.
    m_timer.stop();
    if (m_chunks.isEmpty()) {
        m_currentIndex = 0;
    } else {
        m_currentIndex = std::clamp(index, 0, static_cast<int>(m_chunks.size()) - 1);
    }
    emit chunkChanged();
    pause();
}

int RsvpEngine::chunkIndexForWord(int wordIndex) const
{
    if (m_chunks.isEmpty()) {
        return 0;
    }
    // Last chunk whose wordStart <= wordIndex (chunks are in ascending order).
    int lo = 0;
    int hi = static_cast<int>(m_chunks.size()) - 1;
    int result = 0;
    while (lo <= hi) {
        const int mid = (lo + hi) / 2;
        if (m_chunks.at(mid).wordStart <= wordIndex) {
            result = mid;
            lo = mid + 1;
        } else {
            hi = mid - 1;
        }
    }
    return result;
}

void RsvpEngine::seekToWord(int wordIndex)
{
    seekTo(chunkIndexForWord(wordIndex));
}

void RsvpEngine::seekToChapter(int chapterIndex)
{
    if (chapterIndex < 0 || chapterIndex >= m_chapters.size()) {
        return;
    }
    seekToWord(m_chapters.at(chapterIndex).startWord);
}

void RsvpEngine::seekToCharOffset(int charOffset)
{
    static const QRegularExpression whitespace(QStringLiteral("\\s+"));
    const int clamped = std::clamp(charOffset, 0, static_cast<int>(m_sourceText.size()));
    const int wordIndex =
        static_cast<int>(m_sourceText.left(clamped).split(whitespace, Qt::SkipEmptyParts).size());
    seekToWord(wordIndex);
}

void RsvpEngine::seekToSavedPosition(int charOffset, int chunkIndex)
{
    if (charOffset >= 0) {
        seekToCharOffset(charOffset);
    } else {
        seekTo(chunkIndex);
    }
}

QVariantMap RsvpEngine::estimateResume(const QString &text, int lastChunkIndex,
                                       int lastCharOffset, int firstChapterStartWord) const
{
    const QString key = QStringLiteral("%1:%2:%3:%4:%5")
                            .arg(qHash(text))
                            .arg(text.size())
                            .arg(lastChunkIndex)
                            .arg(lastCharOffset)
                            .arg(firstChapterStartWord);
    if (const auto it = m_resumeEstimates.constFind(key); it != m_resumeEstimates.constEnd()) {
        return it.value();
    }

    RsvpEngine scratch;
    scratch.m_settings = m_settings;
    // Mirrors LibraryPage.qml's row click: resume where we left off, or --
    // never read yet -- start at the first real chapter.
    if (lastChunkIndex > 0 || lastCharOffset > 0) {
        scratch.loadDocument(text, {}, 0);
        scratch.seekToSavedPosition(lastCharOffset, lastChunkIndex);
    } else {
        scratch.loadDocument(text, {}, firstChapterStartWord);
    }

    const int words = scratch.totalWords();
    const int left = scratch.wordsRemaining();
    QVariantMap estimate{
        {QStringLiteral("remainingMillis"), scratch.remainingMillis()},
        {QStringLiteral("wordsRemaining"), left},
        {QStringLiteral("totalWords"), words},
        {QStringLiteral("percentLeft"), words > 0 ? qRound(100.0 * left / words) : 0},
    };
    m_resumeEstimates.insert(key, estimate);
    return estimate;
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

QVariantList RsvpEngine::chaptersVariant() const
{
    QVariantList out;
    out.reserve(m_chapters.size());
    for (const Chapter &chapter : m_chapters) {
        out.append(QVariantMap{
            {QStringLiteral("title"), chapter.title},
            {QStringLiteral("startWord"), chapter.startWord},
        });
    }
    return out;
}

int RsvpEngine::currentCharOffset() const
{
    if (m_currentIndex < 0 || m_currentIndex >= m_chunks.size()) {
        return m_currentIndex >= m_chunks.size() && !m_chunks.isEmpty()
            ? static_cast<int>(m_sourceText.size()) : 0;
    }
    const int targetWord = m_chunks.at(m_currentIndex).wordStart;
    int words = 0;
    bool inWord = false;
    for (int i = 0; i < m_sourceText.size(); ++i) {
        if (m_sourceText.at(i).isSpace()) {
            inWord = false;
        } else if (!inWord) {
            if (words == targetWord) {
                return i;
            }
            ++words;
            inWord = true;
        }
    }
    return static_cast<int>(m_sourceText.size());
}

int RsvpEngine::currentChapter() const
{
    if (m_chapters.isEmpty()) {
        return -1;
    }
    int word = 0;
    if (m_currentIndex >= 0 && m_currentIndex < m_chunks.size()) {
        word = m_chunks.at(m_currentIndex).wordStart;
    } else if (!m_chunks.isEmpty()) {
        word = m_chunks.last().wordStart; // finished -- report the final chapter
    }
    int index = 0;
    for (int i = 0; i < m_chapters.size(); ++i) {
        if (m_chapters.at(i).startWord <= word) {
            index = i;
        } else {
            break;
        }
    }
    return index;
}

void RsvpEngine::setWordsPerMinute(int value)
{
    value = std::clamp(value, 60, 1500);
    if (m_settings.wordsPerMinute == value) {
        return;
    }
    m_settings.wordsPerMinute = value;
    retokenize(true);
    emit settingsChanged();
}

void RsvpEngine::setChunkSize(int value)
{
    // chunkSize <= 0 makes every tokenizer chunk group empty (RsvpTokenizer
    // crashes on group.last()) and never advances i, so this floor is load-
    // bearing, not just UI hardening.
    value = std::clamp(value, 1, 6);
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
    m_settings.wordsPerMinute = std::clamp(m_settings.wordsPerMinute, 60, 1500);
    m_settings.chunkSize = std::clamp(m_settings.chunkSize, 1, 6);
    retokenize(true);
    emit settingsChanged();
}
