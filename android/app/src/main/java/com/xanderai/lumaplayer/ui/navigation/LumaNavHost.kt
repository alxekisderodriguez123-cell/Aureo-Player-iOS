package com.xanderai.lumaplayer.ui.navigation

import android.os.Build
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xanderai.lumaplayer.LumaApplication
import com.xanderai.lumaplayer.data.model.DynamicArtworkPalette
import com.xanderai.lumaplayer.data.model.EqualizerState
import com.xanderai.lumaplayer.data.model.LyricLine
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.preferences.AppSettings
import com.xanderai.lumaplayer.data.repository.ScanSummary
import com.xanderai.lumaplayer.ui.components.BottomNavTab
import com.xanderai.lumaplayer.ui.components.LiquidGlassBottomNav
import com.xanderai.lumaplayer.ui.components.LumaBackdrop
import com.xanderai.lumaplayer.ui.components.MiniPlayerBar
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.screens.EqualizerScreen
import com.xanderai.lumaplayer.ui.screens.ExpandedPlayerScreen
import com.xanderai.lumaplayer.ui.screens.HomeScreen
import com.xanderai.lumaplayer.ui.screens.MusicLibraryScreen
import com.xanderai.lumaplayer.ui.screens.PlaylistsScreen
import com.xanderai.lumaplayer.ui.screens.QueueScreen
import com.xanderai.lumaplayer.ui.screens.SettingsScreen
import com.xanderai.lumaplayer.ui.screens.SplashScreen
import com.xanderai.lumaplayer.ui.screens.VideoLibraryScreen
import com.xanderai.lumaplayer.ui.screens.VideoPlayerScreen
import com.xanderai.lumaplayer.ui.theme.LocalLumaContentLayer
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import com.xanderai.lumaplayer.ui.theme.defaultDynamicPaletteFor
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val MAIN_TAB_ORDER = listOf(
    BottomNavTab.HOME,
    BottomNavTab.MUSIC,
    BottomNavTab.VIDEOS,
    BottomNavTab.PLAYLISTS,
    BottomNavTab.SETTINGS
)

private val MAIN_TAB_ROUTES = setOf(
    BottomNavTab.HOME.route,
    BottomNavTab.MUSIC.route,
    BottomNavTab.VIDEOS.route,
    BottomNavTab.PLAYLISTS.route,
    BottomNavTab.SETTINGS.route
)

private val TAB_ORDER_MAP = mapOf(
    BottomNavTab.HOME.route to 0,
    BottomNavTab.MUSIC.route to 1,
    BottomNavTab.VIDEOS.route to 2,
    BottomNavTab.PLAYLISTS.route to 3,
    BottomNavTab.SETTINGS.route to 4
)

@Composable
fun LumaNavHost(
    app: LumaApplication,
    permissionState: MediaPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val playbackState by app.playbackController.uiState.collectAsState()
    val settings by app.preferences.settingsFlow.collectAsState(initial = AppSettings())

    val tracks by app.repository.audioTracks.collectAsState()
    val videos by app.repository.videos.collectAsState()
    val isScanning by app.repository.isScanning.collectAsState()
    val scanSummary by app.repository.lastScanSummary.collectAsState(initial = ScanSummary())
    val albums by app.repository.albumsFlow.collectAsState(initial = emptyList())
    val artists by app.repository.artistsFlow.collectAsState(initial = emptyList())
    val playlists by app.repository.playlistsFlow.collectAsState(initial = emptyList())
    val favoriteIds by app.repository.favoriteIdsFlow.collectAsState(initial = emptySet())
    val recentTracks by app.repository.recentHistoryTracksFlow.collectAsState(initial = emptyList())
    val duplicates by app.repository.duplicatesFlow.collectAsState(initial = emptyList())
    val excludedPaths by app.repository.excludedPathsFlow.collectAsState(initial = emptyList())
    val customOrders by app.repository.customOrdersFlow.collectAsState(initial = emptyMap())

    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val density = LocalDensity.current
    val edgeZonePx = remember(density) { with(density) { 28.dp.toPx() } }
    val fallbackDynamic = remember(palette) { defaultDynamicPaletteFor(palette) }

    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var currentLyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var dynamicPalette by remember { mutableStateOf(fallbackDynamic) }

    LaunchedEffect(playbackState.currentMediaId, tracks) {
        val currentTrack = tracks.find { it.id == playbackState.currentMediaId }
        currentLyrics = if (currentTrack != null) {
            app.repository.loadLyrics(currentTrack)
        } else emptyList()
    }

    LaunchedEffect(
        playbackState.currentArtUri,
        palette.isDark,
        settings.dynamicColorsEnabled,
        effects.batterySaverMode
    ) {
        dynamicPalette = if (settings.dynamicColorsEnabled && !effects.batterySaverMode) {
            app.artworkCacheManager.extractDynamicPalette(
                artUri = playbackState.currentArtUri,
                isDark = palette.isDark
            ) ?: fallbackDynamic
        } else {
            fallbackDynamic
        }
    }

    val ambientColors: Pair<Color, Color>? = remember(dynamicPalette) {
        if (dynamicPalette.hasArtwork) dynamicPalette.primary to dynamicPalette.secondary else null
    }
    val activeAccentColor: Color? = remember(effects.effectiveDynamicColors, dynamicPalette) {
        if (effects.effectiveDynamicColors && dynamicPalette.hasArtwork) dynamicPalette.secondary else null
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "splash"

    val showChrome = currentRoute in MAIN_TAB_ROUTES
    val canSwipeTabs = showChrome && selectedPlaylistId == null
    val contentLayer = rememberGraphicsLayer()
    val recordChromeLayer = showChrome && effects.effectiveBlurLevel > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val selectMainTab: (BottomNavTab) -> Unit = remember(navController) {
        { tab ->
            if (tab == BottomNavTab.PLAYLISTS) selectedPlaylistId = null
            navController.navigate(tab.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val latestRoute by rememberUpdatedState(currentRoute)
    val latestCanSwipeTabs by rememberUpdatedState(canSwipeTabs)
    val latestSensitivity by rememberUpdatedState(effects.gestureSensitivity)
    val latestGestureHaptics by rememberUpdatedState(effects.effectiveGestureHaptics)

    LumaBackdrop(
        customBackgroundPath = settings.customBackgroundPath,
        backgroundBlur = settings.backgroundBlur,
        backgroundDim = settings.backgroundDim,
        backgroundBrightness = settings.backgroundBrightness,
        ambientColors = if (settings.dynamicBackgroundEnabled) ambientColors else null
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(if (currentRoute != "video_player") Modifier.statusBarsPadding() else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(navController, edgeZonePx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                if (!latestCanSwipeTabs) return@awaitEachGesture

                                val isEdgeSwipe = down.position.x <= edgeZonePx ||
                                    down.position.x >= size.width - edgeZonePx
                                val pass = if (isEdgeSwipe) PointerEventPass.Initial else PointerEventPass.Main

                                var accumX = 0f
                                var accumY = 0f
                                var axisLocked = false
                                val slop = viewConfiguration.touchSlop
                                val threshold = latestSensitivity.thresholdPx

                                while (true) {
                                    val event = awaitPointerEvent(pass = pass)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.size >= 2) break

                                    val tracked = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!tracked.pressed) break
                                    if (!isEdgeSwipe && tracked.isConsumed) break

                                    val delta = tracked.positionChange()
                                    accumX += delta.x
                                    accumY += delta.y

                                    if (!axisLocked) {
                                        if (abs(accumX) > slop || abs(accumY) > slop) {
                                            if (abs(accumX) > abs(accumY) * 1.45f) {
                                                axisLocked = true
                                            } else {
                                                break
                                            }
                                        }
                                    }

                                    if (axisLocked && abs(accumX) >= threshold) {
                                        val curIdx = TAB_ORDER_MAP[latestRoute]
                                        if (curIdx != null) {
                                            val nextIdx = if (accumX < 0f) curIdx + 1 else curIdx - 1
                                            if (nextIdx in MAIN_TAB_ORDER.indices) {
                                                if (latestGestureHaptics) haptics.tick()
                                                selectMainTab(MAIN_TAB_ORDER[nextIdx])
                                            }
                                        }
                                        tracked.consume()
                                        break
                                    }
                                }
                            }
                        }
                        .then(
                            if (recordChromeLayer) {
                                Modifier.drawWithContent {
                                    contentLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(contentLayer)
                                }
                            } else Modifier
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = "splash",
                        enterTransition = {
                            val dur = effects.duration(300)
                            if (!settings.animationsEnabled || effects.batterySaverMode) {
                                EnterTransition.None
                            } else if (effects.reducedMotion) {
                                fadeIn(tween(dur))
                            } else {
                                val fromIdx = TAB_ORDER_MAP[initialState.destination.route]
                                val toIdx = TAB_ORDER_MAP[targetState.destination.route]
                                if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * it / 6 } +
                                        fadeIn(tween(dur)) +
                                        scaleIn(tween(dur), initialScale = 0.985f)
                                } else {
                                    fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.985f)
                                }
                            }
                        },
                        exitTransition = {
                            val dur = effects.duration(260)
                            if (!settings.animationsEnabled || effects.batterySaverMode) {
                                ExitTransition.None
                            } else if (effects.reducedMotion) {
                                fadeOut(tween(dur))
                            } else {
                                val fromIdx = TAB_ORDER_MAP[initialState.destination.route]
                                val toIdx = TAB_ORDER_MAP[targetState.destination.route]
                                if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                                    val dir = if (toIdx > fromIdx) -1 else 1
                                    slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { dir * it / 7 } +
                                        fadeOut(tween(dur))
                                } else {
                                    fadeOut(tween(dur))
                                }
                            }
                        },
                        popEnterTransition = {
                            val dur = effects.duration(280)
                            if (!settings.animationsEnabled || effects.batterySaverMode) EnterTransition.None
                            else if (effects.reducedMotion) fadeIn(tween(dur))
                            else fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.98f)
                        },
                        popExitTransition = {
                            val dur = effects.duration(240)
                            if (!settings.animationsEnabled || effects.batterySaverMode) ExitTransition.None
                            else if (effects.reducedMotion) fadeOut(tween(dur))
                            else fadeOut(tween(dur)) + scaleOut(tween(dur), targetScale = 0.97f)
                        }
                    ) {
                        composable("splash") {
                            SplashScreen(
                                onFinished = {
                                    navController.navigate(BottomNavTab.HOME.route) {
                                        popUpTo("splash") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(BottomNavTab.HOME.route) {
                            HomeScreen(
                                playbackState = playbackState,
                                tracks = tracks,
                                recentTracks = recentTracks,
                                albums = albums,
                                videos = videos,
                                playlists = playlists,
                                favoriteCount = favoriteIds.size,
                                customOrders = customOrders,
                                onSaveCustomOrder = { key, order ->
                                    scope.launch { app.repository.saveCustomOrder(key, order) }
                                },
                                permissionState = permissionState,
                                onRequestPermission = onRequestPermission,
                                onOpenAppSettings = onOpenAppSettings,
                                onOpenSearch = { navController.navigate("music_search") },
                                onNavigateMusic = { selectMainTab(BottomNavTab.MUSIC) },
                                onNavigateFavorites = { navController.navigate("music_favorites") },
                                onNavigateVideos = { selectMainTab(BottomNavTab.VIDEOS) },
                                onNavigatePlaylists = { selectMainTab(BottomNavTab.PLAYLISTS) },
                                onNavigateQueue = { navController.navigate("queue") },
                                onNavigateEqualizer = { navController.navigate("equalizer") },
                                onNavigateSettings = { selectMainTab(BottomNavTab.SETTINGS) },
                                onOpenPlayer = {
                                    if (playbackState.currentKind == MediaKind.VIDEO && !playbackState.videoMinimizedToAudio) {
                                        navController.navigate("video_player")
                                    } else {
                                        navController.navigate("player")
                                    }
                                },
                                onTogglePlayPause = { app.playbackController.togglePlayPause() },
                                onPlayTracks = { list, idx -> app.playbackController.playTracks(list, idx) },
                                onPlayVideo = { video ->
                                    app.playbackController.playVideo(video)
                                    navController.navigate("video_player")
                                },
                                onOpenPlaylist = { playlistId ->
                                    selectedPlaylistId = playlistId
                                    navController.navigate(BottomNavTab.PLAYLISTS.route)
                                }
                            )
                        }

                    composable(BottomNavTab.MUSIC.route) {
                        MusicLibraryScreen(
                            tracks = tracks,
                            albums = albums,
                            artists = artists,
                            favoriteIds = favoriteIds,
                            playlists = playlists,
                            currentPlayingId = playbackState.currentMediaId,
                            isPlayingNow = playbackState.isPlaying,
                            activeAccentColor = activeAccentColor,
                            songsZoomLevel = settings.songsZoomLevel,
                            albumsZoomColumns = settings.albumsZoomColumns,
                            artistsZoomColumns = settings.artistsZoomColumns,
                            onChangeSongsZoom = { v -> scope.launch { app.preferences.setSongsZoomLevel(v) } },
                            onChangeAlbumsZoom = { v -> scope.launch { app.preferences.setAlbumsZoomColumns(v) } },
                            onChangeArtistsZoom = { v -> scope.launch { app.preferences.setArtistsZoomColumns(v) } },
                            customOrders = customOrders,
                            onSaveCustomOrder = { key, order ->
                                scope.launch { app.repository.saveCustomOrder(key, order) }
                            },
                            isScanning = isScanning,
                            permissionState = permissionState,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onRefresh = { scope.launch { app.repository.refreshLibrary() } },
                            onPlayTracks = { list, idx -> app.playbackController.playTracks(list, idx) },
                            onEnqueueNext = { app.playbackController.enqueueNext(it) },
                            onEnqueueEnd = { app.playbackController.enqueueAtEnd(it) },
                            onToggleFavorite = { id -> scope.launch { app.repository.toggleFavorite(id) } },
                            onAddToPlaylist = { pid, tid -> scope.launch { app.repository.addTrackToPlaylist(pid, tid) } },
                            onUpdateTrackMetadata = { t, title, artist, album ->
                                scope.launch { app.repository.updateTrackMetadata(t, title, artist, album) }
                            },
                            onSetCustomCover = { t, uri ->
                                scope.launch { app.repository.setCustomTrackCover(t, uri) }
                            },
                            onExcludeFolder = { path ->
                                scope.launch { app.repository.addExcludedPath(path) }
                            }
                        )
                    }

                    composable("music_search") {
                        MusicLibraryScreen(
                            tracks = tracks,
                            albums = albums,
                            artists = artists,
                            favoriteIds = favoriteIds,
                            playlists = playlists,
                            currentPlayingId = playbackState.currentMediaId,
                            isPlayingNow = playbackState.isPlaying,
                            activeAccentColor = activeAccentColor,
                            songsZoomLevel = settings.songsZoomLevel,
                            albumsZoomColumns = settings.albumsZoomColumns,
                            artistsZoomColumns = settings.artistsZoomColumns,
                            onChangeSongsZoom = { v -> scope.launch { app.preferences.setSongsZoomLevel(v) } },
                            onChangeAlbumsZoom = { v -> scope.launch { app.preferences.setAlbumsZoomColumns(v) } },
                            onChangeArtistsZoom = { v -> scope.launch { app.preferences.setArtistsZoomColumns(v) } },
                            customOrders = customOrders,
                            onSaveCustomOrder = { key, order ->
                                scope.launch { app.repository.saveCustomOrder(key, order) }
                            },
                            isScanning = isScanning,
                            permissionState = permissionState,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            initialSearchOpen = true,
                            onRefresh = { scope.launch { app.repository.refreshLibrary() } },
                            onPlayTracks = { list, idx -> app.playbackController.playTracks(list, idx) },
                            onEnqueueNext = { app.playbackController.enqueueNext(it) },
                            onEnqueueEnd = { app.playbackController.enqueueAtEnd(it) },
                            onToggleFavorite = { id -> scope.launch { app.repository.toggleFavorite(id) } },
                            onAddToPlaylist = { pid, tid -> scope.launch { app.repository.addTrackToPlaylist(pid, tid) } },
                            onUpdateTrackMetadata = { t, title, artist, album ->
                                scope.launch { app.repository.updateTrackMetadata(t, title, artist, album) }
                            },
                            onSetCustomCover = { t, uri ->
                                scope.launch { app.repository.setCustomTrackCover(t, uri) }
                            },
                            onExcludeFolder = { path ->
                                scope.launch { app.repository.addExcludedPath(path) }
                            }
                        )
                    }

                    composable("music_favorites") {
                        MusicLibraryScreen(
                            tracks = tracks,
                            albums = albums,
                            artists = artists,
                            favoriteIds = favoriteIds,
                            playlists = playlists,
                            currentPlayingId = playbackState.currentMediaId,
                            isPlayingNow = playbackState.isPlaying,
                            activeAccentColor = activeAccentColor,
                            songsZoomLevel = settings.songsZoomLevel,
                            albumsZoomColumns = settings.albumsZoomColumns,
                            artistsZoomColumns = settings.artistsZoomColumns,
                            onChangeSongsZoom = { v -> scope.launch { app.preferences.setSongsZoomLevel(v) } },
                            onChangeAlbumsZoom = { v -> scope.launch { app.preferences.setAlbumsZoomColumns(v) } },
                            onChangeArtistsZoom = { v -> scope.launch { app.preferences.setArtistsZoomColumns(v) } },
                            customOrders = customOrders,
                            onSaveCustomOrder = { key, order ->
                                scope.launch { app.repository.saveCustomOrder(key, order) }
                            },
                            isScanning = isScanning,
                            permissionState = permissionState,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            initialOnlyFavorites = true,
                            favoritesOnlyMode = true,
                            onBack = { navController.popBackStack() },
                            onRefresh = { scope.launch { app.repository.refreshLibrary() } },
                            onPlayTracks = { list, idx -> app.playbackController.playTracks(list, idx) },
                            onEnqueueNext = { app.playbackController.enqueueNext(it) },
                            onEnqueueEnd = { app.playbackController.enqueueAtEnd(it) },
                            onToggleFavorite = { id -> scope.launch { app.repository.toggleFavorite(id) } },
                            onAddToPlaylist = { pid, tid -> scope.launch { app.repository.addTrackToPlaylist(pid, tid) } },
                            onUpdateTrackMetadata = { t, title, artist, album ->
                                scope.launch { app.repository.updateTrackMetadata(t, title, artist, album) }
                            },
                            onSetCustomCover = { t, uri ->
                                scope.launch { app.repository.setCustomTrackCover(t, uri) }
                            },
                            onExcludeFolder = { path ->
                                scope.launch { app.repository.addExcludedPath(path) }
                            }
                        )
                    }

                    composable(BottomNavTab.VIDEOS.route) {
                        VideoLibraryScreen(
                            videos = videos,
                            isScanning = isScanning,
                            permissionState = permissionState,
                            videosZoomColumns = settings.videosZoomColumns,
                            onChangeVideosZoom = { v -> scope.launch { app.preferences.setVideosZoomColumns(v) } },
                            customOrders = customOrders,
                            onSaveCustomOrder = { key, order ->
                                scope.launch { app.repository.saveCustomOrder(key, order) }
                            },
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onRefresh = { scope.launch { app.repository.refreshLibrary() } },
                            onPlayVideo = { video ->
                                app.playbackController.playVideo(video)
                                navController.navigate("video_player")
                            }
                        )
                    }

                    composable(BottomNavTab.PLAYLISTS.route) {
                        PlaylistsScreen(
                            playlists = playlists,
                            allTracks = tracks,
                            selectedPlaylistId = selectedPlaylistId,
                            currentPlayingId = playbackState.currentMediaId,
                            isPlayingNow = playbackState.isPlaying,
                            activeAccentColor = activeAccentColor,
                            playlistsZoomColumns = settings.playlistsZoomColumns,
                            onChangePlaylistsZoom = { v -> scope.launch { app.preferences.setPlaylistsZoomColumns(v) } },
                            customOrders = customOrders,
                            onSaveCustomOrder = { key, order ->
                                scope.launch { app.repository.saveCustomOrder(key, order) }
                            },
                            onSelectPlaylist = { selectedPlaylistId = it },
                            onCreatePlaylist = { name -> scope.launch { app.repository.createPlaylist(name) } },
                            onRenamePlaylist = { id, name -> scope.launch { app.repository.renamePlaylist(id, name) } },
                            onDeletePlaylist = { id -> scope.launch { app.repository.deletePlaylist(id) } },
                            onPlayPlaylist = { pl, idx ->
                                if (pl.tracks.isNotEmpty()) app.playbackController.playTracks(pl.tracks, idx)
                            },
                            onAddTrackToPlaylist = { pid, tid ->
                                scope.launch { app.repository.addTrackToPlaylist(pid, tid) }
                            },
                            onRemoveTrackFromPlaylist = { pid, tid ->
                                scope.launch { app.repository.removeTrackFromPlaylist(pid, tid) }
                            },
                            onReorderPlaylist = { pid, orderedIds ->
                                scope.launch { app.repository.reorderPlaylist(pid, orderedIds) }
                            },
                            onExportPlaylist = { pl, destUri ->
                                scope.launch(Dispatchers.IO) {
                                    val json = app.repository.exportPlaylistToJson(pl)
                                    runCatching {
                                        context.contentResolver.openOutputStream(destUri)?.bufferedWriter()?.use {
                                            it.write(json)
                                        }
                                    }
                                }
                            },
                            onImportPlaylist = { rawContent, fallback ->
                                scope.launch { app.repository.importPlaylistFromContent(rawContent, fallback) }
                            }
                        )
                    }

                    composable(BottomNavTab.SETTINGS.route) {
                        SettingsScreen(
                            settings = settings,
                            sleepTimer = playbackState.sleepTimer,
                            scanSummary = scanSummary,
                            permissionState = permissionState,
                            duplicates = duplicates,
                            excludedPaths = excludedPaths,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onSetThemeMode = { mode -> scope.launch { app.preferences.setThemeMode(mode) } },
                            onSetAccentPreset = { preset -> scope.launch { app.preferences.setAccentPreset(preset) } },
                            onPickCustomBackground = { uri ->
                                scope.launch {
                                    val path = app.artworkCacheManager.savePersistentBackgroundImage(uri)
                                    app.preferences.setCustomBackgroundPath(path)
                                }
                            },
                            onRemoveCustomBackground = {
                                scope.launch { app.preferences.setCustomBackgroundPath(null) }
                            },
                            onSetBackgroundBlur = { v -> scope.launch { app.preferences.setBackgroundBlur(v) } },
                            onSetBackgroundDim = { v -> scope.launch { app.preferences.setBackgroundDim(v) } },
                            onSetBackgroundBrightness = { v -> scope.launch { app.preferences.setBackgroundBrightness(v) } },
                            onSetCardTransparency = { v -> scope.launch { app.preferences.setCardTransparency(v) } },
                            onSetGlassBlurLevel = { v -> scope.launch { app.preferences.setGlassBlurLevel(v) } },
                            onSetAnimationsEnabled = { v -> scope.launch { app.preferences.setAnimationsEnabled(v) } },
                            onSetMotionIntensity = { i -> scope.launch { app.preferences.setMotionIntensity(i) } },
                            onSetReducedMotion = { v -> scope.launch { app.preferences.setReducedMotion(v) } },
                            onSetBatterySaverMode = { v -> scope.launch { app.preferences.setBatterySaverMode(v) } },
                            onSetHapticsEnabled = { v -> scope.launch { app.preferences.setHapticsEnabled(v) } },
                            onSetArtworkAnimationEnabled = { v -> scope.launch { app.preferences.setArtworkAnimationEnabled(v) } },
                            onSetDynamicBackgroundEnabled = { v -> scope.launch { app.preferences.setDynamicBackgroundEnabled(v) } },
                            onSetLightingEffectsEnabled = { v -> scope.launch { app.preferences.setLightingEffectsEnabled(v) } },
                            onSetVisualizerEnabled = { v -> scope.launch { app.preferences.setVisualizerEnabled(v) } },
                            onSetGestureSensitivity = { s -> scope.launch { app.preferences.setGestureSensitivity(s) } },
                            onSetCoverFlowEnabled = { v -> scope.launch { app.preferences.setCoverFlowEnabled(v) } },
                            onSetLibraryViewStyle = { style -> scope.launch { app.preferences.setLibraryViewStyle(style) } },
                            onSetTransitionSpeed = { speed -> scope.launch { app.preferences.setTransitionSpeed(speed) } },
                            onSetCoverFlowPerspective = { v -> scope.launch { app.preferences.setCoverFlowPerspective(v) } },
                            onSetCardScale = { v -> scope.launch { app.preferences.setCardScale(v) } },
                            onSetVerticalStackEnabled = { v -> scope.launch { app.preferences.setVerticalStackEnabled(v) } },
                            onSetVerticalStackPerspective = { v -> scope.launch { app.preferences.setVerticalStackPerspective(v) } },
                            onSetVerticalStackCardScale = { v -> scope.launch { app.preferences.setVerticalStackCardScale(v) } },
                            onSetVerticalStackOverlap = { v -> scope.launch { app.preferences.setVerticalStackOverlap(v) } },
                            onSetVerticalStackSpeed = { v -> scope.launch { app.preferences.setVerticalStackSpeed(v) } },
                            onSetVerticalStackMotionIntensity = { i -> scope.launch { app.preferences.setVerticalStackMotionIntensity(i) } },
                            onSetPinchZoomEnabled = { v -> scope.launch { app.preferences.setPinchZoomEnabled(v) } },
                            onSetReactiveBackgroundEnabled = { v -> scope.launch { app.preferences.setReactiveBackgroundEnabled(v) } },
                            onSetDynamicColorsEnabled = { v -> scope.launch { app.preferences.setDynamicColorsEnabled(v) } },
                            onSetLyricsAutoScrollEnabled = { v -> scope.launch { app.preferences.setLyricsAutoScrollEnabled(v) } },
                            onSetLyricsKaraokeEnabled = { v -> scope.launch { app.preferences.setLyricsKaraokeEnabled(v) } },
                            onSetLyricsFontScale = { v -> scope.launch { app.preferences.setLyricsFontScale(v) } },
                            onSetVideoEffectsEnabled = { v -> scope.launch { app.preferences.setVideoEffectsEnabled(v) } },
                            onSetGestureHapticsEnabled = { v -> scope.launch { app.preferences.setGestureHapticsEnabled(v) } },
                            onRestoreDefaultAppearance = {
                                scope.launch { app.preferences.restoreDefaultAppearance() }
                            },
                            onSetBackgroundPlayback = { v -> scope.launch { app.preferences.setBackgroundPlayback(v) } },
                            onSetGaplessPlayback = { v -> scope.launch { app.preferences.setGaplessPlayback(v) } },
                            onSetCrossfadeSeconds = { s -> scope.launch { app.preferences.setCrossfadeSeconds(s) } },
                            onSetResumePlayback = { v -> scope.launch { app.preferences.setResumePlaybackOnStart(v) } },
                            onSetQueueBehavior = { b -> scope.launch { app.preferences.setQueueBehavior(b) } },
                            onSetAutoScan = { v -> scope.launch { app.preferences.setAutoScanOnStart(v) } },
                            onScanNow = { scope.launch { app.repository.refreshLibrary() } },
                            onClearArtworkCache = { scope.launch { app.repository.clearArtworkCache() } },
                            onRemoveExcludedPath = { path -> scope.launch { app.repository.removeExcludedPath(path) } },
                            onSetNotifications = { v -> scope.launch { app.preferences.setNotificationsEnabled(v) } },
                            onSetVisualizerMode = { m -> scope.launch { app.preferences.setVisualizerMode(m) } },
                            onSetSleepTimer = { mins -> app.playbackController.startSleepTimer(mins) },
                            onOpenEqualizer = { navController.navigate("equalizer") }
                        )
                    }

                    composable(
                        route = "player",
                        enterTransition = {
                            val dur = effects.duration(360)
                            if (!effects.effectiveAnimations) fadeIn(tween(1))
                            else slideInVertically(tween(dur, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.96f)
                        },
                        exitTransition = {
                            val dur = effects.duration(280)
                            if (!effects.effectiveAnimations) fadeOut(tween(1))
                            else slideOutVertically(tween(dur, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(dur)) + scaleOut(tween(dur), targetScale = 0.96f)
                        },
                        popEnterTransition = {
                            val dur = effects.duration(280)
                            if (!effects.effectiveAnimations) fadeIn(tween(1)) else fadeIn(tween(dur))
                        },
                        popExitTransition = {
                            val dur = effects.duration(280)
                            if (!effects.effectiveAnimations) fadeOut(tween(1))
                            else slideOutVertically(tween(dur, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(dur))
                        }
                    ) {
                        val needSpectrum = effects.effectiveVisualizer || effects.effectiveReactiveBg
                        DisposableEffect(needSpectrum) {
                            app.audioSpectrumSink.visualizerActive = needSpectrum
                            onDispose {
                                app.audioSpectrumSink.visualizerActive = false
                            }
                        }
                        ExpandedPlayerScreen(
                            playbackState = playbackState,
                            progressFlow = app.playbackController.progressState,
                            visualizerFrameFlow = app.audioSpectrumSink.visualizerFrame,
                            visualizerMode = settings.visualizerMode,
                            isFavorite = playbackState.currentMediaId?.let { favoriteIds.contains(it) } == true,
                            lyrics = currentLyrics,
                            ambientColors = ambientColors,
                            dynamicPalette = dynamicPalette,
                            lyricsAutoScroll = settings.lyricsAutoScrollEnabled,
                            lyricsKaraoke = settings.lyricsKaraokeEnabled,
                            lyricsFontScale = settings.lyricsFontScale,
                            onToggleLyricsAutoScroll = { v -> scope.launch { app.preferences.setLyricsAutoScrollEnabled(v) } },
                            onCollapse = { navController.popBackStack() },
                            onTogglePlayPause = { app.playbackController.togglePlayPause() },
                            onNext = { app.playbackController.seekNext() },
                            onPrevious = { app.playbackController.seekPrevious() },
                            onSeekTo = { app.playbackController.seekTo(it) },
                            onVolumeChange = { app.playbackController.setVolume(it) },
                            onToggleShuffle = { app.playbackController.toggleShuffle() },
                            onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                            onToggleFavorite = {
                                playbackState.currentMediaId?.let { id ->
                                    scope.launch { app.repository.toggleFavorite(id) }
                                }
                            },
                            onOpenQueue = { navController.navigate("queue") },
                            onOpenEqualizer = { navController.navigate("equalizer") },
                            onChangeVisualizerMode = { mode ->
                                scope.launch { app.preferences.setVisualizerMode(mode) }
                            },
                            onSetSleepTimer = { mins -> app.playbackController.startSleepTimer(mins) }
                        )
                    }

                    composable("video_player") {
                        VideoPlayerScreen(
                            player = app.playbackController.playerInstance,
                            playbackState = playbackState,
                            progressFlow = app.playbackController.progressState,
                            onBack = { navController.popBackStack() },
                            onMinimizeToAudio = {
                                app.playbackController.setVideoMinimizedToAudio(true)
                                navController.popBackStack()
                            },
                            onTogglePlayPause = { app.playbackController.togglePlayPause() },
                            onSeekTo = { app.playbackController.seekTo(it) },
                            onSeekBy = { app.playbackController.seekBy(it) },
                            onVolumeChange = { app.playbackController.setVolume(it) }
                        )
                    }

                    composable("queue") {
                        QueueScreen(
                            playbackState = playbackState,
                            activeAccentColor = activeAccentColor,
                            onBack = { navController.popBackStack() },
                            onJumpToIndex = { app.playbackController.jumpToQueueIndex(it) },
                            onMoveItem = { from, to -> app.playbackController.moveQueueItem(from, to) },
                            onRemoveItem = { app.playbackController.removeQueueItem(it) },
                            onClearQueue = { app.playbackController.clearQueue() },
                            onSaveQueueAsPlaylist = { name ->
                                scope.launch {
                                    app.repository.createPlaylistFromQueue(name, playbackState.queue)
                                }
                            }
                        )
                    }

                    composable("equalizer") {
                        val eqState by app.preferences.equalizerFlow.collectAsState(initial = EqualizerState())
                        EqualizerScreen(
                            state = eqState,
                            onBack = { navController.popBackStack() },
                            onUpdateState = { next ->
                                scope.launch { app.preferences.saveEqualizerState(next) }
                            }
                        )
                    }
                }
                }

                if (showChrome) {
                    CompositionLocalProvider(LocalLumaContentLayer provides contentLayer) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                progressFlow = app.playbackController.progressState,
                                onOpenPlayer = {
                                    if (playbackState.currentKind == MediaKind.VIDEO && !playbackState.videoMinimizedToAudio) {
                                        navController.navigate("video_player")
                                    } else if (playbackState.currentKind == MediaKind.VIDEO && playbackState.videoMinimizedToAudio) {
                                        app.playbackController.setVideoMinimizedToAudio(false)
                                        navController.navigate("video_player")
                                    } else {
                                        navController.navigate("player")
                                    }
                                },
                                onTogglePlayPause = { app.playbackController.togglePlayPause() },
                                onNext = { app.playbackController.seekNext() }
                            )
                            LiquidGlassBottomNav(
                                currentRoute = currentRoute,
                                onSelectTab = selectMainTab
                            )
                        }
                    }
                }
            }
        }
    }
}
