package io.github.farprince.rsvpreader.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.farprince.rsvpreader.engine.AppTheme
import io.github.farprince.rsvpreader.engine.ReaderFontFamily
import io.github.farprince.rsvpreader.engine.RsvpSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "rsvp_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val WPM = intPreferencesKey("wpm")
        val CHUNK_SIZE = intPreferencesKey("chunk_size")
        val SENTENCE_PAUSE = doublePreferencesKey("sentence_pause")
        val COMMA_PAUSE = doublePreferencesKey("comma_pause")
        val PARAGRAPH_PAUSE = doublePreferencesKey("paragraph_pause")
        val LONG_WORD_THRESHOLD = intPreferencesKey("long_word_threshold")
        val LONG_WORD_EXTRA_MS = doublePreferencesKey("long_word_extra_ms")
        val THEME = stringPreferencesKey("theme")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val FONT_SIZE = intPreferencesKey("font_size")
        val HIGHLIGHT_ORP = booleanPreferencesKey("highlight_orp")
        val ANCHOR_FIRST_LETTER = booleanPreferencesKey("anchor_first_letter")
        val PIVOT_FRACTION = doublePreferencesKey("pivot_fraction")
        val READER_OFFSET_FRACTION = doublePreferencesKey("reader_offset_fraction")
        val ACCENT_ARGB = longPreferencesKey("accent_argb")
        val READER_TYPEFACE = stringPreferencesKey("reader_typeface")
        val READ_ALOUD = booleanPreferencesKey("read_aloud")
    }

    val settingsFlow: Flow<RsvpSettings> = context.settingsDataStore.data.map { prefs ->
        // RsvpSettings' constructor throws on an out-of-range field (a stale
        // value from a version with wider bounds, or external tampering with
        // the DataStore file); since this flow feeds a `stateIn(..., Eagerly,
        // ...)` with no collector-side catch, an uncaught throw here would
        // crash the app on every launch instead of just falling back to
        // defaults for the one bad field.
        runCatching {
            RsvpSettings(
                wordsPerMinute = prefs[Keys.WPM] ?: 300,
                chunkSize = prefs[Keys.CHUNK_SIZE] ?: 1,
                sentenceEndPauseMultiplier = prefs[Keys.SENTENCE_PAUSE] ?: 2.5,
                commaPauseMultiplier = prefs[Keys.COMMA_PAUSE] ?: 1.5,
                paragraphPauseMultiplier = prefs[Keys.PARAGRAPH_PAUSE] ?: 3.0,
                longWordThreshold = prefs[Keys.LONG_WORD_THRESHOLD] ?: 7,
                longWordExtraMillisPerChar = prefs[Keys.LONG_WORD_EXTRA_MS] ?: 15.0,
                theme = prefs[Keys.THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.SYSTEM,
                fontFamily = prefs[Keys.FONT_FAMILY]?.let { runCatching { ReaderFontFamily.valueOf(it) }.getOrNull() }
                    ?: ReaderFontFamily.SANS_SERIF,
                fontSizeSp = prefs[Keys.FONT_SIZE] ?: 42,
                highlightOrp = prefs[Keys.HIGHLIGHT_ORP] ?: true,
                anchorFirstLetter = prefs[Keys.ANCHOR_FIRST_LETTER] ?: false,
                pivotFraction = prefs[Keys.PIVOT_FRACTION] ?: 0.35,
                readerOffsetFraction = prefs[Keys.READER_OFFSET_FRACTION] ?: 0.0,
                accentArgb = prefs[Keys.ACCENT_ARGB] ?: 0L,
                readerTypeface = prefs[Keys.READER_TYPEFACE] ?: "",
                readAloud = prefs[Keys.READ_ALOUD] ?: false,
            )
        }.getOrDefault(RsvpSettings())
    }

    suspend fun save(settings: RsvpSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WPM] = settings.wordsPerMinute
            prefs[Keys.CHUNK_SIZE] = settings.chunkSize
            prefs[Keys.SENTENCE_PAUSE] = settings.sentenceEndPauseMultiplier
            prefs[Keys.COMMA_PAUSE] = settings.commaPauseMultiplier
            prefs[Keys.PARAGRAPH_PAUSE] = settings.paragraphPauseMultiplier
            prefs[Keys.LONG_WORD_THRESHOLD] = settings.longWordThreshold
            prefs[Keys.LONG_WORD_EXTRA_MS] = settings.longWordExtraMillisPerChar
            prefs[Keys.THEME] = settings.theme.name
            prefs[Keys.FONT_FAMILY] = settings.fontFamily.name
            prefs[Keys.FONT_SIZE] = settings.fontSizeSp
            prefs[Keys.HIGHLIGHT_ORP] = settings.highlightOrp
            prefs[Keys.ANCHOR_FIRST_LETTER] = settings.anchorFirstLetter
            prefs[Keys.PIVOT_FRACTION] = settings.pivotFraction
            prefs[Keys.READER_OFFSET_FRACTION] = settings.readerOffsetFraction
            prefs[Keys.ACCENT_ARGB] = settings.accentArgb
            prefs[Keys.READER_TYPEFACE] = settings.readerTypeface
            prefs[Keys.READ_ALOUD] = settings.readAloud
        }
    }
}
