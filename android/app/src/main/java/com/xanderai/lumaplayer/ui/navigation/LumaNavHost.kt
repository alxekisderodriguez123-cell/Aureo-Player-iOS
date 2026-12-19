package com.xanderai.lumaplayer.ui.navigation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.xanderai.lumaplayer.LumaApplication
import com.xanderai.lumaplayer.data.backup.DriveAuthOutcome
import com.xanderai.lumaplayer.data.backup.GoogleSignInOutcome
import com.xanderai.lumaplayer.data.backup.RemoteBackupSummary
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.CustomBackgroundType
import com.xanderai.lumaplayer.data.model.DynamicArtworkPalette
import com.xanderai.lumaplayer.data.model.EqualizerState
import com.xanderai.lumaplayer.data.model.LyricLine
import com.xanderai.lumaplayer.data.model.MediaKind
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.VideoResizeOption
import com.xanderai.lumaplayer.data.preferences.AppSettings
import com.xanderai.lumaplayer.data.repository.BackgroundMediaSaveResult
import com.xanderai.lumaplayer.data.repository.DeleteMediaOutcome
import com.xanderai.lumaplayer.data.repository.MediaDeleteHelper
import com.xanderai.lumaplayer.data.repository.MediaLibraryNotifier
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
import com.xanderai.lumaplayer.ui.screens.YouTubePlayerScreen
import com.xanderai.lumaplayer.ui.screens.YouTubeScreen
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

private enum class PendingDriveAction {
    AUTHORIZE_ONLY,
    BACKUP,
    LOAD_LIST,
    RESTORE
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val EDGE_SWIPE_BACK_ROUTES = setOf(
    "music_search",
    "music_favorites",
    "queue",
    "equalizer"
)

@Composable
fun LumaNavHost(
    app: LumaApplication,
    permissionState: MediaPermissionState,
    isInPipMode: Boolean = false,
    onEnterPip: () -> Unit = {},
    onPipEligibilityChanged: (Boolean, Int, Int) -> Unit = { _, _, _ -> },
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    notificationsPermissionGranted: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    pendingNotificationTab: String? = null,
    onConsumeNotificationTab: () -> Unit = {}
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
    val backupState by app.backupManager.uiState.collectAsState()

    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val density = LocalDensity.current
    val edgeZonePx = remember(density) { with(density) { 28.dp.toPx() } }
    val fallbackDynamic = remember(palette) { defaultDynamicPaletteFor(palette) }

    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var pendingAlbumKey by remember { mutableStateOf<String?>(null) }
    var currentLyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var dynamicPalette by remember { mutableStateOf(fallbackDynamic) }

    // Permanent deletion states & launchers
    var pendingDeleteTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var pendingManageMediaTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var showManageMediaExplainDialog by remember { mutableStateOf(false) }
    var noticeDialogTitle by remember { mutableStateOf<String?>(null) }
    var noticeDialogMessage by remember { mutableStateOf<String?>(null) }

    // Google Drive authorization & backup/restore orchestration
    var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<RemoteBackupSummary?>(null) }

    val finishConfirmedDelete: suspend (AudioTrack) -> Unit = { track ->
        app.playbackController.onTrackPermanentlyDeleted(track.id)
        app.repository.finalizeTrackDeletion(track)
        pendingDeleteTrack = null
        noticeDialogTitle = "Canción eliminada"
        noticeDialogMessage = "«${track.title}» se eliminó definitivamente del dispositivo."
    }

    val proceedSystemDeleteRef = remember { mutableStateOf<(AudioTrack) -> Unit>({}) }

    val deleteIntentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val track = pendingDeleteTrack ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                val alreadyGone = MediaDeleteHelper.verifyUriDeleted(context, track.contentUri)
                if (alreadyGone) {
                    finishConfirmedDelete(track)
                } else {
                    when (val retry = MediaDeleteHelper.attemptPermanentAudioDelete(context, track)) {
                        is DeleteMediaOutcome.Deleted -> finishConfirmedDelete(track)
                        is DeleteMediaOutcome.Failed -> {
                            pendingDeleteTrack = null
                            noticeDialogTitle = "No se pudo eliminar"
                            noticeDialogMessage = retry.message
                        }
                        else -> {
                            pendingDeleteTrack = null
                        }
                    }
                }
            }
        } else {
            // User declined system prompt: preserve audio file, DB and playback untouched
            pendingDeleteTrack = null
        }
    }

    val legacyWriteDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val track = pendingDeleteTrack ?: return@rememberLauncherForActivityResult
        if (granted) {
            proceedSystemDeleteRef.value(track)
        } else {
            pendingDeleteTrack = null
            noticeDialogTitle = "Permiso requerido"
            noticeDialogMessage = "Se necesita permiso de escritura en el almacenamiento para eliminar archivos en esta versión de Android."
        }
    }

    val manageMediaSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val track = pendingManageMediaTrack
        pendingManageMediaTrack = null
        if (track != null) {
            proceedSystemDeleteRef.value(track)
        }
    }

    val proceedSystemDelete: (AudioTrack) -> Unit = { track ->
        pendingDeleteTrack = track
        scope.launch {
            when (val outcome = MediaDeleteHelper.attemptPermanentAudioDelete(context, track)) {
                is DeleteMediaOutcome.Deleted -> finishConfirmedDelete(track)
                is DeleteMediaOutcome.NeedsIntentSenderApproval -> {
                    deleteIntentSenderLauncher.launch(
                        IntentSenderRequest.Builder(outcome.intentSender).build()
                    )
                }
                is DeleteMediaOutcome.NeedsLegacyWritePermission -> {
                    legacyWriteDeleteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                is DeleteMediaOutcome.Failed -> {
                    pendingDeleteTrack = null
                    noticeDialogTitle = "No se pudo eliminar"
                    noticeDialogMessage = outcome.message
                }
            }
        }
    }
    proceedSystemDeleteRef.value = proceedSystemDelete

    val startPermanentDeleteFlow: (AudioTrack) -> Unit = { track ->
        if (MediaDeleteHelper.canOfferManageMediaSetting() &&
            !MediaDeleteHelper.canManageMediaSilently(context) &&
            !settings.manageMediaPromptShown
        ) {
            pendingManageMediaTrack = track
            showManageMediaExplainDialog = true
        } else {
            proceedSystemDelete(track)
        }
    }

    val runDriveActionWithToken: (String, PendingDriveAction, RemoteBackupSummary?) -> Unit = { token, action, summary ->
        when (action) {
            PendingDriveAction.AUTHORIZE_ONLY -> Unit
            PendingDriveAction.BACKUP -> app.backupManager.launchBackupAsync(token)
            PendingDriveAction.LOAD_LIST -> {
                scope.launch { app.backupManager.loadAvailableBackups(token) }
            }
            PendingDriveAction.RESTORE -> {
                if (summary != null) {
                    app.backupManager.launchRestoreAsync(token, summary)
                }
            }
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingDriveAction ?: PendingDriveAction.AUTHORIZE_ONLY
        val summary = pendingRestoreSummary
        pendingDriveAction = null
        pendingRestoreSummary = null

        if (result.resultCode == Activity.RESULT_OK) {
            when (val outcome = app.backupManager.authManager.extractTokenFromResolutionIntent(result.data)) {
                is DriveAuthOutcome.Authorized -> {
                    scope.launch {
                        app.backupManager.onDriveAuthorizationGranted()
                        runDriveActionWithToken(outcome.accessToken, action, summary)
                    }
                }
                is DriveAuthOutcome.Error -> {
                    noticeDialogTitle = "Autorización de Google Drive"
                    noticeDialogMessage = outcome.message
                }
                else -> Unit
            }
        } else {
            noticeDialogTitle = "Permiso no concedido"
            noticeDialogMessage = "No se otorgó permiso para acceder a Google Drive."
        }
    }

    val triggerDriveAction: (PendingDriveAction, RemoteBackupSummary?) -> Unit = { action, summary ->
        if (!backupState.account.isLinked) {
            noticeDialogTitle = "Cuenta no vinculada"
            noticeDialogMessage = "Inicia sesión primero con tu cuenta de Google en «Copia de seguridad y cuenta»."
        } else {
            scope.launch {
                when (val outcome = app.backupManager.authManager.authorizeDriveScope()) {
                    is DriveAuthOutcome.Authorized -> {
                        app.backupManager.onDriveAuthorizationGranted()
                        runDriveActionWithToken(outcome.accessToken, action, summary)
                    }
                    is DriveAuthOutcome.ResolutionRequired -> {
                        pendingDriveAction = action
                        pendingRestoreSummary = summary
                        driveResolutionLauncher.launch(
                            IntentSenderRequest.Builder(outcome.intentSender).build()
                        )
                    }
                    is DriveAuthOutcome.Error -> {
                        noticeDialogTitle = "Error de Google Drive"
                        noticeDialogMessage = outcome.message
                    }
                }
            }
        }
    }

    val legacyRestoreWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val summary = pendingRestoreSummary
        if (granted && summary != null) {
            triggerDriveAction(PendingDriveAction.RESTORE, summary)
        } else {
            pendingRestoreSummary = null
            noticeDialogTitle = "Permiso de almacenamiento"
            noticeDialogMessage = "Se requiere permiso de escritura en el almacenamiento para guardar las canciones restauradas."
        }
    }

    val startRestoreFlow: (RemoteBackupSummary) -> Unit = { summary ->
        if (!permissionState.audioGranted) {
            onRequestPermission()
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingRestoreSummary = summary
            legacyRestoreWriteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            triggerDriveAction(PendingDriveAction.RESTORE, summary)
        }
    }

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
            pendingAlbumKey = null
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
    val latestSelectedPlaylistId by rememberUpdatedState(selectedPlaylistId)
    val latestSensitivity by rememberUpdatedState(effects.gestureSensitivity)
    val latestGestureHaptics by rememberUpdatedState(effects.effectiveGestureHaptics)

    LaunchedEffect(currentRoute, playbackState.isPlaying, playbackState.currentMediaId, videos) {
        if (currentRoute != BottomNavTab.MUSIC.route) {
            pendingAlbumKey = null
        }
        val activeVideo = videos.find { it.id == playbackState.currentMediaId }
        onPipEligibilityChanged(
            currentRoute == "video_player" && playbackState.isPlaying,
            activeVideo?.width ?: 16,
            activeVideo?.height ?: 9
        )
    }

    LaunchedEffect(currentRoute, pendingNotificationTab) {
        val target = pendingNotificationTab ?: return@LaunchedEffect
        if (currentRoute == "splash") return@LaunchedEffect
        when (target) {
            MediaLibraryNotifier.TAB_MUSIC -> selectMainTab(BottomNavTab.MUSIC)
            MediaLibraryNotifier.TAB_VIDEOS -> selectMainTab(BottomNavTab.VIDEOS)
        }
        onConsumeNotificationTab()
    }

    val openYouTubeSearch: (String?) -> Unit = { query ->
        val clean = query?.trim().orEmpty()
        val route = if (clean.isEmpty()) "youtube" else "youtube?query=${Uri.encode(clean)}"
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    val isFullscreenVideoRoute = currentRoute == "video_player" || currentRoute?.startsWith("youtube_player") == true

    LumaBackdrop(
        customBackgroundPath = settings.customBackgroundPath,
        customBackgroundType = settings.customBackgroundType,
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
                    .then(if (!isFullscreenVideoRoute) Modifier.statusBarsPadding() else Modifier)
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
                                val isLeftEdge = down.position.x <= edgeZonePx
                                val isEdgeSwipe = isLeftEdge ||
                                    down.position.x >= size.width - edgeZonePx
                                val canEdgeBack = isLeftEdge && (
                                    (latestRoute == BottomNavTab.PLAYLISTS.route && latestSelectedPlaylistId != null) ||
                                        latestRoute in EDGE_SWIPE_BACK_ROUTES ||
                                        latestRoute.startsWith("youtube?query=") ||
                                        latestRoute == "youtube"
                                    )
                                if (!latestCanSwipeTabs && !canEdgeBack) return@awaitEachGesture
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
                                        if (canEdgeBack && accumX > 0f) {
                                            if (latestGestureHaptics) haptics.tick()
                                            if (latestRoute == BottomNavTab.PLAYLISTS.route && latestSelectedPlaylistId != null) {
                                                selectedPlaylistId = null
                                            } else {
                                                navController.popBackStack()
                                            }
                                            tracked.consume()
                                            break
                                        }
                                        if (latestCanSwipeTabs) {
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
                                onNavigateYouTube = { openYouTubeSearch(null) },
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
                                },
                                onOpenAlbum = { albumKey ->
                                    pendingAlbumKey = albumKey
                                    navController.navigate(BottomNavTab.MUSIC.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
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
                            initialSelectedAlbumKey = pendingAlbumKey,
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
                            },
                            youtubeFallbackMode = settings.youtubeFallbackSearchMode,
                            onSearchYouTubeFallback = { query -> openYouTubeSearch(query) }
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
                            },
                            youtubeFallbackMode = settings.youtubeFallbackSearchMode,
                            onSearchYouTubeFallback = { query -> openYouTubeSearch(query) }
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
                            },
                            youtubeFallbackMode = settings.youtubeFallbackSearchMode,
                            onSearchYouTubeFallback = { query -> openYouTubeSearch(query) }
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
                            },
                            youtubeFallbackMode = settings.youtubeFallbackSearchMode,
                            onSearchYouTubeFallback = { query -> openYouTubeSearch(query) }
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
                                    when (val res = app.artworkCacheManager.savePersistentBackgroundMedia(uri)) {
                                        is BackgroundMediaSaveResult.Success -> {
                                            app.preferences.setCustomBackground(res.filePath, res.type)
                                        }
                                        is BackgroundMediaSaveResult.Error -> {
                                            noticeDialogTitle = "Fondo no compatible"
                                            noticeDialogMessage = res.reason
                                        }
                                    }
                                }
                            },
                            onRemoveCustomBackground = {
                                scope.launch {
                                    app.artworkCacheManager.clearCustomBackgrounds()
                                    app.preferences.setCustomBackground(null, CustomBackgroundType.NONE)
                                }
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
                            notificationsPermissionGranted = notificationsPermissionGranted,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onSetNotifications = { v ->
                                scope.launch { app.preferences.setNotificationsEnabled(v) }
                                if (v && !notificationsPermissionGranted) {
                                    onRequestNotificationPermission()
                                }
                            },
                            onSetVisualizerMode = { m -> scope.launch { app.preferences.setVisualizerMode(m) } },
                            onSetSleepTimer = { mins -> app.playbackController.startSleepTimer(mins) },
                            onOpenEqualizer = { navController.navigate("equalizer") },
                            backupState = backupState,
                            canManageMediaDirectly = MediaDeleteHelper.canManageMediaSilently(context),
                            onOpenManageMediaSettings = {
                                MediaDeleteHelper.createManageMediaSettingsIntent(context)?.let { intent ->
                                    manageMediaSettingsLauncher.launch(intent)
                                }
                            },
                            onGoogleSignIn = {
                                val activity = context.findActivity()
                                if (activity == null) {
                                    noticeDialogTitle = "No disponible"
                                    noticeDialogMessage = "No se encontró una actividad válida para abrir el selector de Google."
                                } else {
                                    scope.launch {
                                        when (val signIn = app.backupManager.authManager.signInWithGoogle(activity)) {
                                            is GoogleSignInOutcome.Success -> {
                                                app.backupManager.onGoogleAccountSignedIn(signIn.profile)
                                            }
                                            is GoogleSignInOutcome.ConfigurationMissing -> {
                                                noticeDialogTitle = "Configuración OAuth pendiente"
                                                noticeDialogMessage = signIn.message
                                            }
                                            is GoogleSignInOutcome.Error -> {
                                                noticeDialogTitle = "Inicio de sesión"
                                                noticeDialogMessage = signIn.message
                                            }
                                            is GoogleSignInOutcome.Cancelled -> Unit
                                        }
                                    }
                                }
                            },
                            onAuthorizeDrive = {
                                triggerDriveAction(PendingDriveAction.AUTHORIZE_ONLY, null)
                            },
                            onUnlinkGoogleAccount = {
                                scope.launch { app.backupManager.unlinkGoogleAccount() }
                            },
                            onStartBackupNow = {
                                triggerDriveAction(PendingDriveAction.BACKUP, null)
                            },
                            onPauseBackup = {
                                app.backupManager.pauseBackup()
                            },
                            onCancelBackupOrRestore = {
                                app.backupManager.cancelActiveOperation()
                            },
                            onLoadBackupsList = {
                                triggerDriveAction(PendingDriveAction.LOAD_LIST, null)
                            },
                            onRestoreBackup = { summary ->
                                startRestoreFlow(summary)
                            },
                            onSetAutoBackupEnabled = { enabled ->
                                scope.launch {
                                    app.backupManager.updateAutoBackupConfig(
                                        enabled = enabled,
                                        wifiOnly = backupState.autoBackupWifiOnly,
                                        frequency = backupState.autoBackupFrequency
                                    )
                                    if (enabled && !backupState.driveAuthorized) {
                                        triggerDriveAction(PendingDriveAction.AUTHORIZE_ONLY, null)
                                    }
                                }
                            },
                            onSetAutoBackupWifiOnly = { wifiOnly ->
                                scope.launch {
                                    app.backupManager.updateAutoBackupConfig(
                                        enabled = backupState.autoBackupEnabled,
                                        wifiOnly = wifiOnly,
                                        frequency = backupState.autoBackupFrequency
                                    )
                                }
                            },
                            onSetAutoBackupFrequency = { freq ->
                                scope.launch {
                                    app.backupManager.updateAutoBackupConfig(
                                        enabled = backupState.autoBackupEnabled,
                                        wifiOnly = backupState.autoBackupWifiOnly,
                                        frequency = freq
                                    )
                                }
                            },
                            onSetYouTubeFallbackMode = { mode ->
                                scope.launch { app.preferences.setYouTubeFallbackSearchMode(mode) }
                            },
                            onSetContinueVideoAudioInBackground = { enabled ->
                                scope.launch { app.preferences.setContinueVideoAudioInBackground(enabled) }
                            }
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
                        val currentAudioTrack = remember(playbackState.currentMediaId, playbackState.currentKind, tracks) {
                            if (playbackState.currentKind == MediaKind.AUDIO) {
                                tracks.find { it.id == playbackState.currentMediaId }
                            } else null
                        }
                        LaunchedEffect(playbackState.currentMediaId, playbackState.queue.size) {
                            if (playbackState.currentMediaId == null && playbackState.queue.isEmpty()) {
                                navController.popBackStack()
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
                            onSetSleepTimer = { mins -> app.playbackController.startSleepTimer(mins) },
                            canDeleteCurrentTrack = currentAudioTrack != null,
                            onDeleteCurrentTrack = {
                                currentAudioTrack?.let { startPermanentDeleteFlow(it) }
                            }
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
                            onVolumeChange = { app.playbackController.setVolume(it) },
                            resizeOption = settings.videoResizeOption,
                            onCycleResizeOption = {
                                val entries = VideoResizeOption.entries
                                val next = entries[(entries.indexOf(settings.videoResizeOption) + 1) % entries.size]
                                scope.launch { app.preferences.setVideoResizeOption(next) }
                            },
                            isInPipMode = isInPipMode,
                            onEnterPip = onEnterPip,
                            continueAudioInBackground = settings.continueVideoAudioInBackground,
                            onPauseAndBack = {
                                app.playbackController.pauseVideoOnExit()
                                navController.popBackStack()
                            }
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

                    composable(
                        route = "youtube?query={query}",
                        arguments = listOf(
                            navArgument("query") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val initialQuery = backStackEntry.arguments?.getString("query")
                        YouTubeScreen(
                            repository = app.youTubeRepository,
                            initialQuery = initialQuery,
                            onBack = { navController.popBackStack() },
                            onOpenVideo = { videoId ->
                                navController.navigate("youtube_player/${Uri.encode(videoId)}")
                            }
                        )
                    }

                    composable(
                        route = "youtube_player/{videoId}",
                        arguments = listOf(
                            navArgument("videoId") {
                                type = NavType.StringType
                            }
                        )
                    ) { backStackEntry ->
                        val videoId = backStackEntry.arguments?.getString("videoId").orEmpty()
                        val selectedVideo = remember(videoId) {
                            app.youTubeRepository.findCachedVideoById(videoId)
                        }
                        LaunchedEffect(videoId) {
                            app.playbackController.pauseForExternalPlayback()
                        }
                        YouTubePlayerScreen(
                            videoId = videoId,
                            videoItem = selectedVideo,
                            onBack = { navController.popBackStack() }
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
                                dynamicPalette = dynamicPalette,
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
                                onNext = { app.playbackController.seekNext() },
                                onPrevious = { app.playbackController.seekPrevious() }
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

    if (showManageMediaExplainDialog) {
        val queuedTrack = pendingManageMediaTrack
        AlertDialog(
            onDismissRequest = {
                showManageMediaExplainDialog = false
                pendingManageMediaTrack = null
            },
            title = { Text("Gestión multimedia directa (opcional)") },
            text = {
                Text(
                    "En Android 12 o superior puedes conceder a Aureo Player permiso de gestión multimedia para eliminar canciones confirmadas sin una ventana extra del sistema cada vez.\n\n" +
                        "Si prefieres no activarlo, puedes continuar usando la confirmación estándar de Android."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showManageMediaExplainDialog = false
                    scope.launch { app.preferences.setManageMediaPromptShown(true) }
                    val intent = MediaDeleteHelper.createManageMediaSettingsIntent(context)
                    if (intent != null) {
                        manageMediaSettingsLauncher.launch(intent)
                    } else if (queuedTrack != null) {
                        pendingManageMediaTrack = null
                        proceedSystemDelete(queuedTrack)
                    }
                }) {
                    Text("Configurar permiso")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showManageMediaExplainDialog = false
                    scope.launch { app.preferences.setManageMediaPromptShown(true) }
                    pendingManageMediaTrack = null
                    if (queuedTrack != null) {
                        proceedSystemDelete(queuedTrack)
                    }
                }) {
                    Text("Continuar sin permiso")
                }
            }
        )
    }

    if (noticeDialogMessage != null) {
        AlertDialog(
            onDismissRequest = {
                noticeDialogTitle = null
                noticeDialogMessage = null
            },
            title = { Text(noticeDialogTitle ?: "Aviso") },
            text = { Text(noticeDialogMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = {
                    noticeDialogTitle = null
                    noticeDialogMessage = null
                }) {
                    Text("Aceptar")
                }
            }
        )
    }
}
