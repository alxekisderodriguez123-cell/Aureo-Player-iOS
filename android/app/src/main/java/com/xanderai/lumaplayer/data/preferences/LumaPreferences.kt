package com.xanderai.lumaplayer.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xanderai.lumaplayer.data.model.AccentPreset
import com.xanderai.lumaplayer.data.model.EqualizerState
import com.xanderai.lumaplayer.data.model.GestureSensitivity
import com.xanderai.lumaplayer.data.model.LibraryViewStyle
import com.xanderai.lumaplayer.data.model.MotionIntensity
import com.xanderai.lumaplayer.data.model.QueueBehavior
import com.xanderai.lumaplayer.data.model.RepeatMode
import com.xanderai.lumaplayer.data.model.ThemeMode
import com.xanderai.lumaplayer.data.model.VisualizerMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "luma_preferences")

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.SKY_BLUE,
    val customBackgroundPath: String? = null,
    val backgroundBlur: Float = 0.35f,       // 0f..1f -> up to 36.dp
    val backgroundDim: Float = 0.42f,        // 0f..0.85f
    val backgroundBrightness: Float = 1.0f,  // 0.4f..1.35f
    val cardTransparency: Float = 0.65f,     // 0.15f..1.0f
    val glassBlurLevel: Float = 0.72f,       // 0f..1f -> backdrop crystal blur intensity
    val animationsEnabled: Boolean = true,
    val motionIntensity: MotionIntensity = MotionIntensity.FULL,
    val reducedMotion: Boolean = false,
    val batterySaverMode: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val artworkAnimationEnabled: Boolean = true,
    val dynamicBackgroundEnabled: Boolean = true,
    val lightingEffectsEnabled: Boolean = true,
    val visualizerEnabled: Boolean = true,
    val gestureSensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val coverFlowEnabled: Boolean = true,
    val libraryViewStyle: LibraryViewStyle = LibraryViewStyle.COVER_FLOW,
    val transitionSpeed: Float = 1.0f,
    val coverFlowPerspective: Float = 0.78f,
    val cardScale: Float = 1.0f,
    val verticalStackEnabled: Boolean = false,
    val verticalStackPerspective: Float = 0.85f,
    val verticalStackCardScale: Float = 1.0f,
    val verticalStackOverlap: Float = 0.34f,
    val verticalStackSpeed: Float = 1.0f,
    val verticalStackMotionIntensity: MotionIntensity = MotionIntensity.FULL,
    val pinchZoomEnabled: Boolean = true,
    val songsZoomLevel: Int = 1,
    val albumsZoomColumns: Int = 2,
    val artistsZoomColumns: Int = 2,
    val videosZoomColumns: Int = 2,
    val playlistsZoomColumns: Int = 1,
    val reactiveBackgroundEnabled: Boolean = true,
    val dynamicColorsEnabled: Boolean = true,
    val lyricsAutoScrollEnabled: Boolean = true,
    val lyricsKaraokeEnabled: Boolean = true,
    val lyricsFontScale: Float = 1.0f,
    val videoEffectsEnabled: Boolean = true,
    val gestureHapticsEnabled: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val visualizerMode: VisualizerMode = VisualizerMode.SPECTRUM,
    val gaplessPlayback: Boolean = true,
    val crossfadeSeconds: Int = 0,           // 0..12 seconds
    val resumePlaybackOnStart: Boolean = true,
    val queueBehavior: QueueBehavior = QueueBehavior.REPLACE_WITH_LIST,
    val autoScanOnStart: Boolean = true,
    val defaultSleepMinutes: Int = 0
)

@Immutable
data class SavedSessionState(
    val lastMediaId: Long = -1L,
    val lastPositionMs: Long = 0L,
    val lastQueueIndex: Int = 0,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val volume: Float = 0.85f
)

class LumaPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_BG_PATH = stringPreferencesKey("custom_bg_path")
        val BG_BLUR = floatPreferencesKey("bg_blur")
        val BG_DIM = floatPreferencesKey("bg_dim")
        val BG_BRIGHTNESS = floatPreferencesKey("bg_brightness")
        val CARD_TRANSPARENCY = floatPreferencesKey("card_transparency")
        val GLASS_BLUR_LEVEL = floatPreferencesKey("glass_blur_level")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val MOTION_INTENSITY = stringPreferencesKey("motion_intensity")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val BATTERY_SAVER_MODE = booleanPreferencesKey("battery_saver_mode")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ARTWORK_ANIMATION_ENABLED = booleanPreferencesKey("artwork_animation_enabled")
        val DYNAMIC_BACKGROUND_ENABLED = booleanPreferencesKey("dynamic_background_enabled")
        val LIGHTING_EFFECTS_ENABLED = booleanPreferencesKey("lighting_effects_enabled")
        val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")
        val GESTURE_SENSITIVITY = stringPreferencesKey("gesture_sensitivity")

        val COVER_FLOW_ENABLED = booleanPreferencesKey("cover_flow_enabled")
        val LIBRARY_VIEW_STYLE = stringPreferencesKey("library_view_style")
        val TRANSITION_SPEED = floatPreferencesKey("transition_speed")
        val COVER_FLOW_PERSPECTIVE = floatPreferencesKey("cover_flow_perspective")
        val CARD_SCALE = floatPreferencesKey("card_scale")
        val VERTICAL_STACK_ENABLED = booleanPreferencesKey("vertical_stack_enabled")
        val VERTICAL_STACK_PERSPECTIVE = floatPreferencesKey("vertical_stack_perspective")
        val VERTICAL_STACK_CARD_SCALE = floatPreferencesKey("vertical_stack_card_scale")
        val VERTICAL_STACK_OVERLAP = floatPreferencesKey("vertical_stack_overlap")
        val VERTICAL_STACK_SPEED = floatPreferencesKey("vertical_stack_speed")
        val VERTICAL_STACK_MOTION_INTENSITY = stringPreferencesKey("vertical_stack_motion_intensity")
        val PINCH_ZOOM_ENABLED = booleanPreferencesKey("pinch_zoom_enabled")
        val SONGS_ZOOM_LEVEL = intPreferencesKey("songs_zoom_level")
        val ALBUMS_ZOOM_COLUMNS = intPreferencesKey("albums_zoom_columns")
        val ARTISTS_ZOOM_COLUMNS = intPreferencesKey("artists_zoom_columns")
        val VIDEOS_ZOOM_COLUMNS = intPreferencesKey("videos_zoom_columns")
        val PLAYLISTS_ZOOM_COLUMNS = intPreferencesKey("playlists_zoom_columns")
        val REACTIVE_BG_ENABLED = booleanPreferencesKey("reactive_bg_enabled")
        val DYNAMIC_COLORS_ENABLED = booleanPreferencesKey("dynamic_colors_enabled")
        val LYRICS_AUTO_SCROLL = booleanPreferencesKey("lyrics_auto_scroll")
        val LYRICS_KARAOKE = booleanPreferencesKey("lyrics_karaoke")
        val LYRICS_FONT_SCALE = floatPreferencesKey("lyrics_font_scale")
        val VIDEO_EFFECTS_ENABLED = booleanPreferencesKey("video_effects_enabled")
        val GESTURE_HAPTICS_ENABLED = booleanPreferencesKey("gesture_haptics_enabled")

        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val VISUALIZER_MODE = stringPreferencesKey("visualizer_mode")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val RESUME_ON_START = booleanPreferencesKey("resume_on_start")
        val QUEUE_BEHAVIOR = stringPreferencesKey("queue_behavior")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan")
        val SLEEP_MINUTES = intPreferencesKey("sleep_minutes")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        val EQ_VIRTUALIZER = intPreferencesKey("eq_virtualizer")

        val LAST_MEDIA_ID = longPreferencesKey("last_media_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val VOLUME = floatPreferencesKey("volume")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
                .getOrDefault(ThemeMode.DARK),
            accentPreset = AccentPreset.entries.find { it.id == prefs[Keys.ACCENT_PRESET] }
                ?: AccentPreset.SKY_BLUE,
            customBackgroundPath = prefs[Keys.CUSTOM_BG_PATH]?.takeIf { it.isNotBlank() },
            backgroundBlur = prefs[Keys.BG_BLUR] ?: 0.35f,
            backgroundDim = prefs[Keys.BG_DIM] ?: 0.42f,
            backgroundBrightness = prefs[Keys.BG_BRIGHTNESS] ?: 1.0f,
            cardTransparency = prefs[Keys.CARD_TRANSPARENCY] ?: 0.65f,
            glassBlurLevel = prefs[Keys.GLASS_BLUR_LEVEL] ?: 0.72f,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            motionIntensity = runCatching {
                MotionIntensity.valueOf(prefs[Keys.MOTION_INTENSITY] ?: MotionIntensity.FULL.name)
            }.getOrDefault(MotionIntensity.FULL),
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            batterySaverMode = prefs[Keys.BATTERY_SAVER_MODE] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            artworkAnimationEnabled = prefs[Keys.ARTWORK_ANIMATION_ENABLED] ?: true,
            dynamicBackgroundEnabled = prefs[Keys.DYNAMIC_BACKGROUND_ENABLED] ?: true,
            lightingEffectsEnabled = prefs[Keys.LIGHTING_EFFECTS_ENABLED] ?: true,
            visualizerEnabled = prefs[Keys.VISUALIZER_ENABLED] ?: true,
            gestureSensitivity = runCatching {
                GestureSensitivity.valueOf(prefs[Keys.GESTURE_SENSITIVITY] ?: GestureSensitivity.MEDIUM.name)
            }.getOrDefault(GestureSensitivity.MEDIUM),
            libraryViewStyle = runCatching {
                val raw = prefs[Keys.LIBRARY_VIEW_STYLE]
                if (!raw.isNullOrBlank()) {
                    LibraryViewStyle.valueOf(raw)
                } else if (prefs[Keys.COVER_FLOW_ENABLED] == false) {
                    LibraryViewStyle.TRADITIONAL
                } else {
                    LibraryViewStyle.COVER_FLOW
                }
            }.getOrDefault(LibraryViewStyle.COVER_FLOW),
            coverFlowEnabled = runCatching {
                val raw = prefs[Keys.LIBRARY_VIEW_STYLE]
                if (!raw.isNullOrBlank()) {
                    LibraryViewStyle.valueOf(raw) == LibraryViewStyle.COVER_FLOW
                } else {
                    prefs[Keys.COVER_FLOW_ENABLED] ?: true
                }
            }.getOrDefault(true),
            transitionSpeed = (prefs[Keys.TRANSITION_SPEED] ?: 1.0f).coerceIn(0.55f, 1.5f),
            coverFlowPerspective = (prefs[Keys.COVER_FLOW_PERSPECTIVE] ?: 0.78f).coerceIn(0.25f, 1.4f),
            cardScale = (prefs[Keys.CARD_SCALE] ?: 1.0f).coerceIn(0.85f, 1.2f),
            verticalStackEnabled = prefs[Keys.VERTICAL_STACK_ENABLED] ?: false,
            verticalStackPerspective = (prefs[Keys.VERTICAL_STACK_PERSPECTIVE] ?: 0.85f).coerceIn(0.25f, 1.45f),
            verticalStackCardScale = (prefs[Keys.VERTICAL_STACK_CARD_SCALE] ?: 1.0f).coerceIn(0.85f, 1.20f),
            verticalStackOverlap = (prefs[Keys.VERTICAL_STACK_OVERLAP] ?: 0.34f).coerceIn(0f, 0.75f),
            verticalStackSpeed = (prefs[Keys.VERTICAL_STACK_SPEED] ?: 1.0f).coerceIn(0.55f, 1.50f),
            verticalStackMotionIntensity = runCatching {
                MotionIntensity.valueOf(prefs[Keys.VERTICAL_STACK_MOTION_INTENSITY] ?: MotionIntensity.FULL.name)
            }.getOrDefault(MotionIntensity.FULL),
            pinchZoomEnabled = prefs[Keys.PINCH_ZOOM_ENABLED] ?: true,
            songsZoomLevel = (prefs[Keys.SONGS_ZOOM_LEVEL] ?: 1).coerceIn(0, 2),
            albumsZoomColumns = (prefs[Keys.ALBUMS_ZOOM_COLUMNS] ?: 2).coerceIn(1, 4),
            artistsZoomColumns = (prefs[Keys.ARTISTS_ZOOM_COLUMNS] ?: 2).coerceIn(1, 4),
            videosZoomColumns = (prefs[Keys.VIDEOS_ZOOM_COLUMNS] ?: 2).coerceIn(1, 3),
            playlistsZoomColumns = (prefs[Keys.PLAYLISTS_ZOOM_COLUMNS] ?: 1).coerceIn(1, 2),
            reactiveBackgroundEnabled = prefs[Keys.REACTIVE_BG_ENABLED] ?: true,
            dynamicColorsEnabled = prefs[Keys.DYNAMIC_COLORS_ENABLED] ?: true,
            lyricsAutoScrollEnabled = prefs[Keys.LYRICS_AUTO_SCROLL] ?: true,
            lyricsKaraokeEnabled = prefs[Keys.LYRICS_KARAOKE] ?: true,
            lyricsFontScale = (prefs[Keys.LYRICS_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
            videoEffectsEnabled = prefs[Keys.VIDEO_EFFECTS_ENABLED] ?: true,
            gestureHapticsEnabled = prefs[Keys.GESTURE_HAPTICS_ENABLED] ?: true,
            backgroundPlayback = prefs[Keys.BACKGROUND_PLAYBACK] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            visualizerMode = runCatching {
                VisualizerMode.valueOf(prefs[Keys.VISUALIZER_MODE] ?: VisualizerMode.SPECTRUM.name)
            }.getOrDefault(VisualizerMode.SPECTRUM),
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            crossfadeSeconds = prefs[Keys.CROSSFADE_SECONDS] ?: 0,
            resumePlaybackOnStart = prefs[Keys.RESUME_ON_START] ?: true,
            queueBehavior = runCatching {
                QueueBehavior.valueOf(prefs[Keys.QUEUE_BEHAVIOR] ?: QueueBehavior.REPLACE_WITH_LIST.name)
            }.getOrDefault(QueueBehavior.REPLACE_WITH_LIST),
            autoScanOnStart = prefs[Keys.AUTO_SCAN] ?: true,
            defaultSleepMinutes = prefs[Keys.SLEEP_MINUTES] ?: 0
        )
    }

    val equalizerFlow: Flow<EqualizerState> = context.dataStore.data.map { prefs ->
        val rawBands = prefs[Keys.EQ_BANDS]
        val parsedBands = rawBands?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 10 }
            ?: List(10) { 0 }
        EqualizerState(
            enabled = prefs[Keys.EQ_ENABLED] ?: true,
            presetName = prefs[Keys.EQ_PRESET] ?: "Personalizado",
            bandLevelsMb = parsedBands,
            bassBoostStrength = prefs[Keys.EQ_BASS_BOOST] ?: 350,
            virtualizerStrength = prefs[Keys.EQ_VIRTUALIZER] ?: 300
        )
    }

    val sessionFlow: Flow<SavedSessionState> = context.dataStore.data.map { prefs ->
        SavedSessionState(
            lastMediaId = prefs[Keys.LAST_MEDIA_ID] ?: -1L,
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastQueueIndex = prefs[Keys.LAST_QUEUE_INDEX] ?: 0,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = runCatching {
                RepeatMode.valueOf(prefs[Keys.REPEAT_MODE] ?: RepeatMode.OFF.name)
            }.getOrDefault(RepeatMode.OFF),
            volume = prefs[Keys.VOLUME] ?: 0.85f
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit { it[Keys.ACCENT_PRESET] = preset.id }
    }

    suspend fun setCustomBackgroundPath(path: String?) {
        context.dataStore.edit {
            if (path.isNullOrBlank()) it.remove(Keys.CUSTOM_BG_PATH)
            else it[Keys.CUSTOM_BG_PATH] = path
        }
    }

    suspend fun setBackgroundBlur(value: Float) {
        context.dataStore.edit { it[Keys.BG_BLUR] = value.coerceIn(0f, 1f) }
    }

    suspend fun setBackgroundDim(value: Float) {
        context.dataStore.edit { it[Keys.BG_DIM] = value.coerceIn(0f, 0.88f) }
    }

    suspend fun setBackgroundBrightness(value: Float) {
        context.dataStore.edit { it[Keys.BG_BRIGHTNESS] = value.coerceIn(0.4f, 1.35f) }
    }

    suspend fun setCardTransparency(value: Float) {
        context.dataStore.edit { it[Keys.CARD_TRANSPARENCY] = value.coerceIn(0.15f, 1f) }
    }

    suspend fun setGlassBlurLevel(value: Float) {
        context.dataStore.edit { it[Keys.GLASS_BLUR_LEVEL] = value.coerceIn(0f, 1f) }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setMotionIntensity(intensity: MotionIntensity) {
        context.dataStore.edit { it[Keys.MOTION_INTENSITY] = intensity.name }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setBatterySaverMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BATTERY_SAVER_MODE] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setArtworkAnimationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ARTWORK_ANIMATION_ENABLED] = enabled }
    }

    suspend fun setDynamicBackgroundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_BACKGROUND_ENABLED] = enabled }
    }

    suspend fun setLightingEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIGHTING_EFFECTS_ENABLED] = enabled }
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VISUALIZER_ENABLED] = enabled }
    }

    suspend fun setGestureSensitivity(sensitivity: GestureSensitivity) {
        context.dataStore.edit { it[Keys.GESTURE_SENSITIVITY] = sensitivity.name }
    }

    suspend fun setCoverFlowEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COVER_FLOW_ENABLED] = enabled
            val currentStyle = prefs[Keys.LIBRARY_VIEW_STYLE]?.let { raw ->
                runCatching { LibraryViewStyle.valueOf(raw) }.getOrNull()
            }
            if (enabled) {
                prefs[Keys.LIBRARY_VIEW_STYLE] = LibraryViewStyle.COVER_FLOW.name
            } else if (currentStyle == null || currentStyle == LibraryViewStyle.COVER_FLOW) {
                prefs[Keys.LIBRARY_VIEW_STYLE] = LibraryViewStyle.TRADITIONAL.name
            }
        }
    }

    suspend fun setLibraryViewStyle(style: LibraryViewStyle) {
        context.dataStore.edit {
            it[Keys.LIBRARY_VIEW_STYLE] = style.name
            it[Keys.COVER_FLOW_ENABLED] = style == LibraryViewStyle.COVER_FLOW
        }
    }

    suspend fun setTransitionSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.TRANSITION_SPEED] = speed.coerceIn(0.55f, 1.5f) }
    }

    suspend fun setCoverFlowPerspective(value: Float) {
        context.dataStore.edit { it[Keys.COVER_FLOW_PERSPECTIVE] = value.coerceIn(0.25f, 1.4f) }
    }

    suspend fun setCardScale(value: Float) {
        context.dataStore.edit { it[Keys.CARD_SCALE] = value.coerceIn(0.85f, 1.2f) }
    }

    suspend fun setVerticalStackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_ENABLED] = enabled }
    }

    suspend fun setVerticalStackPerspective(value: Float) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_PERSPECTIVE] = value.coerceIn(0.25f, 1.45f) }
    }

    suspend fun setVerticalStackCardScale(value: Float) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_CARD_SCALE] = value.coerceIn(0.85f, 1.20f) }
    }

    suspend fun setVerticalStackOverlap(value: Float) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_OVERLAP] = value.coerceIn(0f, 0.75f) }
    }

    suspend fun setVerticalStackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_SPEED] = speed.coerceIn(0.55f, 1.50f) }
    }

    suspend fun setVerticalStackMotionIntensity(intensity: MotionIntensity) {
        context.dataStore.edit { it[Keys.VERTICAL_STACK_MOTION_INTENSITY] = intensity.name }
    }

    suspend fun setPinchZoomEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PINCH_ZOOM_ENABLED] = enabled }
    }

    suspend fun setSongsZoomLevel(level: Int) {
        context.dataStore.edit { it[Keys.SONGS_ZOOM_LEVEL] = level.coerceIn(0, 2) }
    }

    suspend fun setAlbumsZoomColumns(columns: Int) {
        context.dataStore.edit { it[Keys.ALBUMS_ZOOM_COLUMNS] = columns.coerceIn(1, 4) }
    }

    suspend fun setArtistsZoomColumns(columns: Int) {
        context.dataStore.edit { it[Keys.ARTISTS_ZOOM_COLUMNS] = columns.coerceIn(1, 4) }
    }

    suspend fun setVideosZoomColumns(columns: Int) {
        context.dataStore.edit { it[Keys.VIDEOS_ZOOM_COLUMNS] = columns.coerceIn(1, 3) }
    }

    suspend fun setPlaylistsZoomColumns(columns: Int) {
        context.dataStore.edit { it[Keys.PLAYLISTS_ZOOM_COLUMNS] = columns.coerceIn(1, 2) }
    }

    suspend fun setReactiveBackgroundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REACTIVE_BG_ENABLED] = enabled }
    }

    suspend fun setDynamicColorsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLORS_ENABLED] = enabled }
    }

    suspend fun setLyricsAutoScrollEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LYRICS_AUTO_SCROLL] = enabled }
    }

    suspend fun setLyricsKaraokeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LYRICS_KARAOKE] = enabled }
    }

    suspend fun setLyricsFontScale(value: Float) {
        context.dataStore.edit { it[Keys.LYRICS_FONT_SCALE] = value.coerceIn(0.85f, 1.35f) }
    }

    suspend fun setVideoEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VIDEO_EFFECTS_ENABLED] = enabled }
    }

    suspend fun setGestureHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GESTURE_HAPTICS_ENABLED] = enabled }
    }

    suspend fun restoreDefaultAppearance() {
        context.dataStore.edit {
            it[Keys.THEME_MODE] = ThemeMode.DARK.name
            it[Keys.ACCENT_PRESET] = AccentPreset.SKY_BLUE.id
            it.remove(Keys.CUSTOM_BG_PATH)
            it[Keys.BG_BLUR] = 0.35f
            it[Keys.BG_DIM] = 0.42f
            it[Keys.BG_BRIGHTNESS] = 1.0f
            it[Keys.CARD_TRANSPARENCY] = 0.65f
            it[Keys.GLASS_BLUR_LEVEL] = 0.72f
            it[Keys.ANIMATIONS_ENABLED] = true
            it[Keys.MOTION_INTENSITY] = MotionIntensity.FULL.name
            it[Keys.REDUCED_MOTION] = false
            it[Keys.BATTERY_SAVER_MODE] = false
            it[Keys.HAPTICS_ENABLED] = true
            it[Keys.ARTWORK_ANIMATION_ENABLED] = true
            it[Keys.DYNAMIC_BACKGROUND_ENABLED] = true
            it[Keys.LIGHTING_EFFECTS_ENABLED] = true
            it[Keys.VISUALIZER_ENABLED] = true
            it[Keys.GESTURE_SENSITIVITY] = GestureSensitivity.MEDIUM.name
            it[Keys.COVER_FLOW_ENABLED] = true
            it[Keys.LIBRARY_VIEW_STYLE] = LibraryViewStyle.COVER_FLOW.name
            it[Keys.TRANSITION_SPEED] = 1.0f
            it[Keys.COVER_FLOW_PERSPECTIVE] = 0.78f
            it[Keys.CARD_SCALE] = 1.0f
            it[Keys.VERTICAL_STACK_ENABLED] = false
            it[Keys.VERTICAL_STACK_PERSPECTIVE] = 0.85f
            it[Keys.VERTICAL_STACK_CARD_SCALE] = 1.0f
            it[Keys.VERTICAL_STACK_OVERLAP] = 0.34f
            it[Keys.VERTICAL_STACK_SPEED] = 1.0f
            it[Keys.VERTICAL_STACK_MOTION_INTENSITY] = MotionIntensity.FULL.name
            it[Keys.PINCH_ZOOM_ENABLED] = true
            it[Keys.REACTIVE_BG_ENABLED] = true
            it[Keys.DYNAMIC_COLORS_ENABLED] = true
            it[Keys.LYRICS_AUTO_SCROLL] = true
            it[Keys.LYRICS_KARAOKE] = true
            it[Keys.LYRICS_FONT_SCALE] = 1.0f
            it[Keys.VIDEO_EFFECTS_ENABLED] = true
            it[Keys.GESTURE_HAPTICS_ENABLED] = true
        }
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_PLAYBACK] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setVisualizerMode(mode: VisualizerMode) {
        context.dataStore.edit { it[Keys.VISUALIZER_MODE] = mode.name }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) }
    }

    suspend fun setResumePlaybackOnStart(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESUME_ON_START] = enabled }
    }

    suspend fun setQueueBehavior(behavior: QueueBehavior) {
        context.dataStore.edit { it[Keys.QUEUE_BEHAVIOR] = behavior.name }
    }

    suspend fun setAutoScanOnStart(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SCAN] = enabled }
    }

    suspend fun saveEqualizerState(state: EqualizerState) {
        context.dataStore.edit {
            it[Keys.EQ_ENABLED] = state.enabled
            it[Keys.EQ_PRESET] = state.presetName
            it[Keys.EQ_BANDS] = state.bandLevelsMb.joinToString(",")
            it[Keys.EQ_BASS_BOOST] = state.bassBoostStrength
            it[Keys.EQ_VIRTUALIZER] = state.virtualizerStrength
        }
    }

    suspend fun saveSession(
        mediaId: Long,
        positionMs: Long,
        queueIndex: Int,
        shuffle: Boolean,
        repeat: RepeatMode,
        volume: Float
    ) {
        context.dataStore.edit {
            it[Keys.LAST_MEDIA_ID] = mediaId
            it[Keys.LAST_POSITION_MS] = positionMs
            it[Keys.LAST_QUEUE_INDEX] = queueIndex
            it[Keys.SHUFFLE_ENABLED] = shuffle
            it[Keys.REPEAT_MODE] = repeat.name
            it[Keys.VOLUME] = volume
        }
    }
}
