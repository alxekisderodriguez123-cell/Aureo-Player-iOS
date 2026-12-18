package com.xanderai.lumaplayer

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.xanderai.lumaplayer.data.ai.LumaAiRepository
import com.xanderai.lumaplayer.data.backup.LumaBackupManager
import com.xanderai.lumaplayer.data.local.LumaDatabase
import com.xanderai.lumaplayer.data.preferences.LumaPreferences
import com.xanderai.lumaplayer.data.repository.ArtworkCacheManager
import com.xanderai.lumaplayer.data.repository.LumaRepository
import com.xanderai.lumaplayer.data.repository.MediaStoreScanner
import com.xanderai.lumaplayer.data.youtube.StandaloneYouTubeAccountManager
import com.xanderai.lumaplayer.data.youtube.YouTubeAccountPort
import com.xanderai.lumaplayer.data.youtube.YouTubeApiService
import com.xanderai.lumaplayer.data.youtube.YouTubeRepository
import com.xanderai.lumaplayer.playback.AudioSpectrumSink
import com.xanderai.lumaplayer.playback.EqualizerManager
import com.xanderai.lumaplayer.playback.PlaybackController

class LumaApplication : Application(), ImageLoaderFactory {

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
    lateinit var backupManager: LumaBackupManager
        private set
    lateinit var audioSpectrumSink: AudioSpectrumSink
        private set
    lateinit var equalizerManager: EqualizerManager
        private set
    lateinit var playbackController: PlaybackController
        private set
    lateinit var youTubeAccountManager: YouTubeAccountPort
        private set
    lateinit var youTubeApiService: YouTubeApiService
        private set
    lateinit var youTubeRepository: YouTubeRepository
        private set
    lateinit var lumaAiRepository: LumaAiRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = LumaDatabase.getInstance(this)
        preferences = LumaPreferences(this)
        artworkCacheManager = ArtworkCacheManager(this)
        scanner = MediaStoreScanner(this, artworkCacheManager)
        repository = LumaRepository(this, scanner, database, artworkCacheManager)
        backupManager = LumaBackupManager(this, database, repository, preferences)
        audioSpectrumSink = AudioSpectrumSink()
        equalizerManager = EqualizerManager()
        playbackController = PlaybackController(this, repository, preferences)
        youTubeAccountManager = StandaloneYouTubeAccountManager()
        youTubeApiService = YouTubeApiService(this)
        youTubeRepository = YouTubeRepository(youTubeApiService, youTubeAccountManager)
        lumaAiRepository = LumaAiRepository(
            context = this,
            database = database,
            mediaRepository = repository,
            playbackController = playbackController,
            preferences = preferences
        )
        lumaAiRepository.initialize()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}
