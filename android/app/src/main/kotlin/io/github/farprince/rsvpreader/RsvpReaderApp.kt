package io.github.farprince.rsvpreader

import android.app.Application
import io.github.farprince.rsvpreader.data.LibraryDatabase
import io.github.farprince.rsvpreader.data.LibraryRepository
import io.github.farprince.rsvpreader.data.SettingsRepository
import io.github.farprince.rsvpreader.engine.ArticleFetcher

class RsvpReaderApp : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var libraryRepository: LibraryRepository
        private set

    val articleFetcher: ArticleFetcher = ArticleFetcher()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        libraryRepository = LibraryRepository(LibraryDatabase.getInstance(this).readingSessionDao())
    }
}
