package io.github.farprince.rsvpreader.speech

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * "Listen and read": Android text-to-speech speaks the document while the RSVP display follows the voice.
 *
 * The voice is the clock. Each word the engine reports through [UtteranceProgressListener.onRangeStart] is handed
 * to [onWord] as a character offset into the document, and the reader jumps the flashed word there; the engine's
 * own timer is not running meanwhile. Text is spoken in sentence-aligned segments (TTS has an input limit), with
 * the next segment queued as soon as the current one starts so there's no gap between them.
 *
 * All callbacks arrive on the main thread.
 */
class ReadAloud(
    context: Context,
    private val onWord: (charOffset: Int) -> Unit,
    private val onFinished: () -> Unit,
    private val onFailure: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pendingStart: (() -> Unit)? = null

    private var text: String = ""
    private var generation = 0 // bumps on every start/stop, so callbacks from an old run are ignored
    private val segments = HashMap<String, IntRange>() // utterance id -> char range in [text]
    private var nextSegmentStart = 0

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts.setOnUtteranceProgressListener(listener)
                pendingStart?.invoke()
            } else {
                onFailure("Text-to-speech isn't available")
            }
            pendingStart = null
        }
    }

    val isSpeaking: Boolean get() = activeGeneration != -1
    private var activeGeneration = -1

    /** Starts speaking [document] from [fromChar] at roughly [wordsPerMinute]. */
    fun start(document: String, fromChar: Int, wordsPerMinute: Int) {
        stop()
        val run = {
            text = document
            generation++
            activeGeneration = generation
            segments.clear()
            tts.language = Locale.getDefault()
            // Android's normal rate (1.0) is about 165 words a minute for English voices.
            tts.setSpeechRate((wordsPerMinute / 165f).coerceIn(0.5f, 4f))
            nextSegmentStart = skipSpace(fromChar.coerceIn(0, text.length))
            if (!enqueueNext(TextToSpeech.QUEUE_FLUSH)) finish()
        }
        if (ready) run() else pendingStart = run
    }

    fun stop() {
        pendingStart = null
        activeGeneration = -1
        generation++
        segments.clear()
        if (ready) tts.stop()
    }

    fun shutdown() {
        stop()
        tts.shutdown()
    }

    private fun finish() {
        activeGeneration = -1
        onFinished()
    }

    /** Queues the next sentence-aligned segment; false once the text is used up. */
    private fun enqueueNext(mode: Int): Boolean {
        val start = nextSegmentStart
        if (start >= text.length) return false
        val limit = (TextToSpeech.getMaxSpeechInputLength() - 1).coerceAtMost(SEGMENT_CHARS)
        var end = (start + limit).coerceAtMost(text.length)
        if (end < text.length) {
            // Prefer ending at a paragraph, then a sentence, then a space, in the back half of the window.
            val window = text.substring(start, end)
            val cut = window.lastIndexOf("\n\n").takeIf { it > limit / 2 }
                ?: Regex("[.!?][\"”’)]?\\s").findAll(window).lastOrNull()?.range?.last?.takeIf { it > limit / 2 }
                ?: window.lastIndexOf(' ').takeIf { it > 0 }
            if (cut != null) end = start + cut + 1
        }
        val id = "$generation:$start"
        segments[id] = start until end
        nextSegmentStart = skipSpace(end)
        tts.speak(text.substring(start, end), mode, Bundle(), id)
        return true
    }

    private fun skipSpace(from: Int): Int {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    private fun isCurrent(id: String) = id.substringBefore(':').toIntOrNull() == activeGeneration

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {
            main.post {
                if (!isCurrent(utteranceId)) return@post
                // Not every TTS engine reports word ranges; this keeps the display (and the saved position)
                // moving at least segment by segment on one that doesn't.
                segments[utteranceId]?.let { onWord(it.first) }
                enqueueNext(TextToSpeech.QUEUE_ADD)
            }
        }

        override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
            main.post {
                val range = segments[utteranceId] ?: return@post
                if (isCurrent(utteranceId)) onWord(range.first + start)
            }
        }

        override fun onDone(utteranceId: String) {
            main.post {
                if (!isCurrent(utteranceId)) return@post
                val range = segments.remove(utteranceId) ?: return@post
                if (range.last + 1 >= text.length || segments.isEmpty() && nextSegmentStart >= text.length) finish()
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) {
            main.post { if (isCurrent(utteranceId)) { activeGeneration = -1; onFailure("Text-to-speech stopped with an error") } }
        }

        override fun onError(utteranceId: String, errorCode: Int) {
            main.post { if (isCurrent(utteranceId)) { activeGeneration = -1; onFailure("Text-to-speech stopped (error $errorCode)") } }
        }
    }

    private companion object {
        const val SEGMENT_CHARS = 2000
    }
}
