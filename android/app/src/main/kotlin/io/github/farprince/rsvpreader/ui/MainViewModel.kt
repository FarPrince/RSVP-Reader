package io.github.farprince.rsvpreader.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.farprince.rsvpreader.RsvpReaderApp
import io.github.farprince.rsvpreader.speech.ReadAloud
import io.github.farprince.rsvpreader.engine.InputLimits
import io.github.farprince.rsvpreader.engine.readBytesLimited
import io.github.farprince.rsvpreader.engine.ArticleExtractor
import io.github.farprince.rsvpreader.engine.Chapter
import io.github.farprince.rsvpreader.engine.DocumentExtractor
import io.github.farprince.rsvpreader.engine.ExtractedArticle
import io.github.farprince.rsvpreader.engine.ReadingSession
import io.github.farprince.rsvpreader.engine.ResumeEstimate
import io.github.farprince.rsvpreader.engine.RsvpChunk
import io.github.farprince.rsvpreader.engine.RsvpEngine
import io.github.farprince.rsvpreader.engine.RsvpSettings
import io.github.farprince.rsvpreader.engine.RsvpTokenizer
import io.github.farprince.rsvpreader.engine.chaptersFromJson
import io.github.farprince.rsvpreader.engine.chaptersToJson
import io.github.farprince.rsvpreader.engine.estimateResume
import io.github.farprince.rsvpreader.engine.seekToSavedPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val EPUB_MIME = "application/epub+zip"
internal const val DOCX_MIME =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

data class ReaderUiState(
    val title: String = "",
    val chunk: RsvpChunk? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val isFinished: Boolean = false,
    val remainingMillis: Long = 0L,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val wordsRemaining: Int = 0,
    val trailingContext: String = "",
    val chapters: List<Chapter> = emptyList(),
    val currentChapterIndex: Int = -1,
    val currentChapterTitle: String = "",
    val sourceText: String = "",
    val currentCharOffset: Int = 0,
    val totalWords: Int = 0,
    /** Library id of the session open in the reader (0 = none yet); the library's "Continue reading" card. */
    val sessionId: Long = 0L,
    /** What the reader is waiting on while [isLoading] ("Fetching the article…"). */
    val loadingMessage: String = "",
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: RsvpReaderApp get() = getApplication()
    private val settingsRepository get() = app.settingsRepository
    private val libraryRepository get() = app.libraryRepository
    private val articleFetcher get() = app.articleFetcher

    val settings: StateFlow<RsvpSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, RsvpSettings())

    val library: StateFlow<List<ReadingSession>> = libraryRepository.sessions
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Last [estimateResume] per (row, settings), so one row's progress write
     *  doesn't re-tokenize every other book in the library. Only touched from
     *  [libraryEstimates]' single collector. */
    private var estimateCache: Map<Pair<ReadingSession, RsvpSettings>, ResumeEstimate> = emptyMap()

    /**
     * Each library row's time/words left, keyed by session id -- computed the
     * same way the reader's footer is (see [estimateResume]), so the two agree.
     * Tokenizes whole documents, hence [Dispatchers.Default].
     */
    val libraryEstimates: StateFlow<Map<Long, ResumeEstimate>> = combine(library, settings) { sessions, s ->
        val next = sessions.associate { session ->
            val key = session to s
            key to (estimateCache[key] ?: estimateResume(session, s))
        }
        estimateCache = next
        next.entries.associate { (key, estimate) -> key.first.id to estimate }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val engine = RsvpEngine()
    private var tickerJob: Job? = null
    private var activeSession: ReadingSession? = null

    /** Last chunk index written to the library, so [persistProgress] can skip redundant writes. */
    private var lastPersistedIndex: Int = -1

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState

    private val _navigateToReader = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val navigateToReader = _navigateToReader.asSharedFlow()

    /** Library id of the open session after it was removed from the library (0 = none), for Undo. */
    private var detachedSessionId = 0L

    // ── read aloud ──
    private var readAloud: ReadAloud? = null
    /** Incremental char offset -> word index for the spoken word (see [onSpokenWord]). */
    private var spokenOffset = 0
    private var spokenWord = 0

    /** Entry point for share-sheet text/URLs, PROCESS_TEXT selections, and manual paste. */
    fun ingestSharedText(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return
        if (Patterns.WEB_URL.matcher(trimmed).matches()) {
            loadFromUrl(trimmed)
        } else {
            loadText(title = "Shared text", text = trimmed)
        }
    }

    /**
     * Entry point for a file: a `content://`/`file://` [Uri] from "Open with",
     * the in-app picker, or a shared `EXTRA_STREAM`. Dispatches on MIME
     * type / extension to the EPUB, DOCX, HTML, or plain-text path off the main
     * thread, then hands the result to [loadText].
     */
    fun ingestUri(uri: Uri, displayName: String? = null) {
        _uiState.value = _uiState.value.copy(isLoading = true, loadError = null, loadingMessage = "Opening the file…")
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = displayName ?: queryDisplayName(resolver, uri)
                    val fallbackTitle = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Document"
                    val mime = resolver.getType(uri)
                    val lower = (name ?: uri.lastPathSegment.orEmpty()).lowercase()

                    val article = when {
                        mime == EPUB_MIME || lower.endsWith(".epub") ->
                            resolver.openInputStream(uri).use {
                                DocumentExtractor.extractEpub(checkNotNull(it) { "Could not open $uri" })
                            }
                        mime == DOCX_MIME || lower.endsWith(".docx") ->
                            resolver.openInputStream(uri).use {
                                DocumentExtractor.extractDocx(checkNotNull(it) { "Could not open $uri" })
                            }
                        mime == "text/html" || lower.endsWith(".html") || lower.endsWith(".htm") -> {
                            val html = readText(resolver, uri)
                            ArticleExtractor.extract(html)
                        }
                        else -> ExtractedArticle(title = fallbackTitle, text = readText(resolver, uri))
                    }
                    article.copy(title = article.title.ifBlank { fallbackTitle })
                }
            }.onSuccess {
                loadText(
                    title = it.title,
                    text = it.text,
                    sourceUrl = uri.toString(),
                    chapters = it.chapters,
                    firstChapterStartWord = it.firstChapterStartWord,
                )
            }.onFailure {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    loadError = it.message ?: "Couldn't open that document",
                )
            }
        }
    }

    private fun readText(resolver: ContentResolver, uri: Uri): String =
        resolver.openInputStream(uri).use {
            checkNotNull(it) { "Could not open $uri" }
                .readBytesLimited(InputLimits.MAX_TEXT_BYTES, "That file is too large to open.")
                .toString(Charsets.UTF_8)
        }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.lastPathSegment
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    fun loadFromUrl(url: String) {
        _uiState.value = _uiState.value.copy(isLoading = true, loadError = null)
        viewModelScope.launch {
            // articleFetcher.fetch() is a blocking OkHttp call -- viewModelScope defaults to
            // Dispatchers.Main, so without this it throws NetworkOnMainThreadException on every
            // shared URL (e.g. Chrome's "Share" sends the page URL as plain text).
            _uiState.value = _uiState.value.copy(loadingMessage = "Fetching the article…")
            val article = runCatching { withContext(Dispatchers.IO) { articleFetcher.fetch(url) } }
            article.onSuccess {
                loadText(title = it.title.ifBlank { url }, text = it.text, sourceUrl = url)
            }.onFailure {
                _uiState.value = _uiState.value.copy(isLoading = false, loadError = it.message ?: "Failed to fetch article")
            }
        }
    }

    fun loadText(
        title: String,
        text: String,
        sourceUrl: String? = null,
        chapters: List<Chapter> = emptyList(),
        firstChapterStartWord: Int = 0,
    ) {
        pause()
        val session = ReadingSession(
            title = title,
            sourceUrl = sourceUrl,
            text = text,
            createdAtEpochMillis = System.currentTimeMillis(),
            chaptersJson = chaptersToJson(chapters),
            firstChapterStartWord = firstChapterStartWord,
        )
        activeSession = session
        detachedSessionId = 0L
        lastPersistedIndex = -1
        val chunks = RsvpTokenizer.tokenize(session.text, settings.value)
        engine.updateChunks(chunks, preservePosition = false)
        engine.setDocument(session.text, chapters)
        if (firstChapterStartWord > 0) engine.seekToWord(firstChapterStartWord)
        _uiState.value = ReaderUiState(title = session.title, isLoading = false)
        publishState()
        viewModelScope.launch {
            val id = libraryRepository.save(session)
            activeSession = session.copy(id = id)
            _uiState.value = _uiState.value.copy(sessionId = id)
        }
        _navigateToReader.tryEmit(Unit)
    }

    fun openSession(session: ReadingSession) {
        pause()
        activeSession = session
        detachedSessionId = 0L
        val chunks = RsvpTokenizer.tokenize(session.text, settings.value)
        engine.updateChunks(chunks, preservePosition = false)
        engine.setDocument(session.text, chaptersFromJson(session.chaptersJson))
        engine.seekToSavedPosition(session)
        lastPersistedIndex = engine.currentIndex // already stored as this on disk
        _uiState.value = ReaderUiState(title = session.title, sessionId = session.id)
        publishState()
        _navigateToReader.tryEmit(Unit)
    }

    fun deleteSession(session: ReadingSession) = deleteSessions(listOf(session))

    /**
     * Removes [sessions]. If one is open in the reader, the reader stops writing progress to it (the row is gone)
     * but keeps its place in memory, so an Undo can put the row back at wherever the reader got to.
     */
    fun deleteSessions(sessions: List<ReadingSession>) {
        val active = activeSession
        if (active != null && active.id != 0L && sessions.any { it.id == active.id }) {
            pause()
            detachedSessionId = active.id
            activeSession = active.copy(id = 0L)
            _uiState.value = _uiState.value.copy(sessionId = 0L)
        }
        viewModelScope.launch { sessions.forEach { libraryRepository.delete(it) } }
    }

    fun restoreSessions(sessions: List<ReadingSession>) {
        viewModelScope.launch {
            sessions.forEach { libraryRepository.save(it) }
            val detached = detachedSessionId
            val active = activeSession
            if (detached != 0L && active != null && active.id == 0L && sessions.any { it.id == detached }) {
                activeSession = active.copy(id = detached)
                detachedSessionId = 0L
                _uiState.value = _uiState.value.copy(sessionId = detached)
                lastPersistedIndex = -1
                persistProgress() // the reader may have moved on since the delete
            }
        }
    }

    /** Re-inserts a just-deleted [session] at its original id -- backs the Library
     *  screen's swipe-to-delete "Undo" snackbar action. */
    fun restoreSession(session: ReadingSession) = restoreSessions(listOf(session))

    fun play() {
        engine.play()
        publishState()
        if (!engine.isPlaying) return
        if (settings.value.readAloud) startSpeech() else scheduleTick()
    }

    fun pause() {
        engine.pause()
        tickerJob?.cancel()
        readAloud?.stop()
        publishState()
        persistProgress()
    }

    // ── read aloud: the voice drives the position ──

    private fun startSpeech() {
        tickerJob?.cancel()
        val tts = readAloud ?: ReadAloud(
            getApplication(),
            onWord = ::onSpokenWord,
            onFinished = ::onSpeechFinished,
            onFailure = { message ->
                pause()
                _uiState.value = _uiState.value.copy(loadError = message)
            },
        ).also { readAloud = it }
        val from = engine.currentCharOffset
        spokenOffset = 0
        spokenWord = 0
        countWordsTo(from)
        tts.start(engine.sourceText, from, settings.value.wordsPerMinute)
    }

    /** Advances [spokenWord] (the global word index at [spokenOffset]) to [offset]; rewinds by recounting. */
    private fun countWordsTo(offset: Int) {
        val text = engine.sourceText
        val target = offset.coerceIn(0, text.length)
        if (target < spokenOffset) { spokenOffset = 0; spokenWord = 0 }
        var i = spokenOffset
        var words = spokenWord
        while (i < target) {
            // a word starts here: same count as RsvpEngine.seekToCharOffset's split of the prefix
            if (!text[i].isWhitespace() && (i == 0 || text[i - 1].isWhitespace())) words++
            i++
        }
        spokenOffset = target
        spokenWord = words
    }

    private fun onSpokenWord(charOffset: Int) {
        if (!engine.isPlaying) return
        countWordsTo(charOffset)
        val before = engine.currentIndex
        engine.seekToWord(spokenWord)
        if (engine.currentIndex != before) {
            publishState()
            persistProgress()
        }
    }

    private fun onSpeechFinished() {
        if (!engine.isPlaying || engine.size == 0) return
        engine.seekTo(engine.size - 1)
        engine.advance() // past the end: finished, and stops playing
        publishState()
        persistProgress()
    }

    fun togglePlayPause() {
        if (engine.isPlaying) pause() else play()
    }

    fun restart() {
        engine.restart()
        tickerJob?.cancel()
        readAloud?.stop()
        publishState()
        persistProgress()
    }

    fun skipToNextSentence() {
        pause()
        engine.skipToNextSentence()
        publishState()
        persistProgress()
    }

    fun skipToPreviousSentence() {
        pause()
        engine.skipToPreviousSentence()
        publishState()
        persistProgress()
    }

    fun skipToNextParagraph() {
        pause()
        engine.skipToNextParagraph()
        publishState()
        persistProgress()
    }

    fun skipToPreviousParagraph() {
        pause()
        engine.skipToPreviousParagraph()
        publishState()
        persistProgress()
    }

    /** Dismisses a load failure (e.g. a failed shared-URL fetch) after the UI has shown it. */
    fun clearLoadError() {
        _uiState.value = _uiState.value.copy(loadError = null)
    }

    fun seekTo(index: Int) {
        pause()
        engine.seekTo(index)
        publishState()
        persistProgress()
    }

    /** Jumps to [fraction] (0..1) of the way through the document: the reader's progress bar, dragged. */
    fun seekToFraction(fraction: Float) {
        if (engine.size == 0) return
        seekTo((fraction.coerceIn(0f, 1f) * (engine.size - 1)).toInt())
    }

    /** Jumps to the word at character offset [charOffset] in the document's full text (normal view -> reader). */
    fun seekToCharOffset(charOffset: Int) {
        pause()
        engine.seekToCharOffset(charOffset)
        publishState()
        persistProgress()
    }

    /** Jumps to the start of chapter [chapterIndex] (chapter drawer -> reader). */
    fun seekToChapter(chapterIndex: Int) {
        pause()
        engine.seekToChapter(chapterIndex)
        publishState()
        persistProgress()
    }

    /** Applies a settings change and re-tokenizes the active text at the same read-through position. */
    fun updateSettings(transform: (RsvpSettings) -> RsvpSettings) {
        viewModelScope.launch {
            val previous = settings.value
            val updated = transform(previous)
            settingsRepository.save(updated)
            // Only re-tokenize (an O(document length) pass) when a field that
            // actually affects chunk boundaries/delays changed -- pivotFraction,
            // readerOffsetFraction, fontSizeSp, theme, accent, fonts etc. are pure
            // rendering values the tokenizer never looks at (mirrors the KDE app,
            // where those same properties live on SettingsStore, not RsvpEngine's
            // settings, so they never touch its tokenizer either). Retokenizing on
            // every tick of a dragged slider is what made those sliders feel laggy.
            if (affectsTokenization(previous, updated)) {
                val session = activeSession
                if (session != null) {
                    val chunks = RsvpTokenizer.tokenize(session.text, updated)
                    engine.updateChunks(chunks, preservePosition = true)
                }
            }
            // Switching read-aloud, or the speed while the voice is on, restarts playback in the new mode.
            val speechChanged = previous.readAloud != updated.readAloud ||
                (updated.readAloud && previous.wordsPerMinute != updated.wordsPerMinute)
            if (engine.isPlaying && speechChanged) {
                pause()
                play()
            }
            publishState()
        }
    }

    private fun affectsTokenization(old: RsvpSettings, updated: RsvpSettings): Boolean =
        old.wordsPerMinute != updated.wordsPerMinute ||
            old.chunkSize != updated.chunkSize ||
            old.sentenceEndPauseMultiplier != updated.sentenceEndPauseMultiplier ||
            old.commaPauseMultiplier != updated.commaPauseMultiplier ||
            old.paragraphPauseMultiplier != updated.paragraphPauseMultiplier ||
            old.longWordThreshold != updated.longWordThreshold ||
            old.longWordExtraMillisPerChar != updated.longWordExtraMillisPerChar

    private fun scheduleTick() {
        tickerJob?.cancel()
        val chunk = engine.currentChunk ?: return
        tickerJob = viewModelScope.launch {
            delay(chunk.delayMillis)
            engine.advance()
            publishState()
            persistProgress()
            if (engine.isPlaying) scheduleTick()
        }
    }

    private fun persistProgress() {
        val session = activeSession ?: return
        if (session.id == 0L) return
        val index = engine.currentIndex
        if (index == lastPersistedIndex) return
        lastPersistedIndex = index
        val charOffset = engine.currentCharOffset
        viewModelScope.launch { libraryRepository.updateProgress(session.id, index, charOffset) }
    }

    override fun onCleared() {
        readAloud?.shutdown()
        super.onCleared()
    }

    private fun publishState() {
        _uiState.value = _uiState.value.copy(
            chunk = engine.currentChunk,
            isPlaying = engine.isPlaying,
            progress = engine.progress,
            isFinished = engine.isFinished,
            remainingMillis = engine.remainingMillis(),
            isLoading = false,
            loadingMessage = "",
            wordsRemaining = engine.wordsRemaining,
            trailingContext = engine.trailingContext(),
            chapters = engine.chapters,
            currentChapterIndex = engine.currentChapter,
            currentChapterTitle = engine.chapters.getOrNull(engine.currentChapter)?.title.orEmpty(),
            sourceText = engine.sourceText,
            currentCharOffset = engine.currentCharOffset,
            totalWords = engine.totalWords,
        )
    }
}
