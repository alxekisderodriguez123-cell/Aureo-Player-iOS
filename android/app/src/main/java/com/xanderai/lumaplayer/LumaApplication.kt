package com.xanderai.lumaplayer

import android.app.Application
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
import com.xanderai.lumaplayer.data.repository.ArtworkCacheManager
import com.xanderai.lumaplayer.data.repository.LumaRepository
import com.xanderai.lumaplayer.data.repository.MediaStoreScanner
import com.xanderai.lumaplayer.playback.AudioSpectrumSink
import com.xanderai.lumaplayer.playback.EqualizerManager
import com.xanderai.lumaplayer.playback.PlaybackController

class LumaApplication : Application() {

    lateinit var database: LumaDatabase
        private set
    lateinit var preferences: LumaPreferences
        private set
    lateinit var artworkCacheManager: ArtworkCacheManager
        private set
    lateinit var scanner: MediaStoreScanner
        private set
    lateinit var repository: LumaRepository
        private set
    lateinit var audioSpectrumSink: AudioSpectrumSink
        private set
    lateinit var equalizerManager: EqualizerManager
        private set
    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        database = LumaDatabase.getInstance(this)
        preferences = LumaPreferences(this)
        artworkCacheManager = ArtworkCacheManager(this)
        scanner = MediaStoreScanner(this, artworkCacheManager)
        repository = LumaRepository(this, scanner, database, artworkCacheManager)
        audioSpectrumSink = AudioSpectrumSink()
        equalizerManager = EqualizerManager()
        playbackController = PlaybackController(this, repository, preferences)
    }
}
