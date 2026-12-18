package com.xanderai.lumaplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Scale
import com.xanderai.lumaplayer.data.model.AlbumGroup
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.data.model.VideoItem
import com.xanderai.lumaplayer.data.model.applyCustomOrder
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.DragPositionBadge
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.LumaLogoMark
import com.xanderai.lumaplayer.ui.components.MediaPermissionExplanatoryView
import com.xanderai.lumaplayer.ui.components.MiniEqualizerIndicator
import com.xanderai.lumaplayer.ui.components.MissingMediaCategoryBanner
import com.xanderai.lumaplayer.ui.components.YouTubeLogoBadge
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLazyListDragReorderState
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberVerticalWheelCenteredIndex
import com.xanderai.lumaplayer.ui.components.verticalWheel3DEffect
import com.xanderai.lumaplayer.ui.components.verticalWheelZIndex
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun HomeScreen(
    playbackState: PlaybackUiState,
    tracks: List<AudioTrack>,
    recentTracks: List<AudioTrack>,
    albums: List<AlbumGroup>,
    videos: List<VideoItem>,
    playlists: List<Playlist>,
    favoriteCount: Int,
    customOrders: Map<String, List<String>> = emptyMap(),
    onSaveCustomOrder: (String, List<String>) -> Unit = { _, _ -> },
    permissionState: MediaPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onNavigateMusic: () -> Unit,
    onNavigateFavorites: () -> Unit = onNavigateMusic,
    onNavigateVideos: () -> Unit,
    onNavigatePlaylists: () -> Unit,
    onNavigateQueue: () -> Unit,
    onNavigateEqualizer: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateYouTube: () -> Unit = {},
    onNavigateLumaAi: () -> Unit = {},
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onOpenPlaylist: (Long) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val videoThumbW = remember(density) { with(density) { 184.dp.roundToPx() } }
    val videoThumbH = remember(density) { with(density) { 108.dp.roundToPx() } }

    val orderedTracks = remember(tracks, customOrders["songs"]) {
        applyCustomOrder(tracks, customOrders["songs"]) { it.id.toString() }
    }
    val featuredRecents = remember(recentTracks, orderedTracks) {
        if (recentTracks.isNotEmpty()) recentTracks.take(12) else orderedTracks.take(12)
    }
    val featuredAlbums = remember(albums, customOrders["albums"]) {
        applyCustomOrder(albums, customOrders["albums"]) { "${it.albumId}_${it.name}" }.take(10)
    }
    val recentVideos = remember(videos, customOrders["videos"]) {
        applyCustomOrder(videos, customOrders["videos"]) { it.id.toString() }.take(10)
    }
    val orderedPlaylists = remember(playlists, customOrders["playlists"]) {
        applyCustomOrder(playlists, customOrders["playlists"]) { it.id.toString() }
    }
    var homePlaylists by remember(orderedPlaylists) {
        mutableStateOf(orderedPlaylists.take(6))
    }

    val showPartialBanner = !permissionState.hasAllAccess && permissionState.promptCompleted
    val homeHeaderCount = 8 +
        (if (showPartialBanner) 1 else 0) +
        (if (featuredAlbums.isNotEmpty()) 1 else 0) +
        (if (recentVideos.isNotEmpty()) 1 else 0)

    val playlistDragState = rememberLazyListDragReorderState(
        listState = listState,
        itemKeyPrefix = "home_pl_",
        headerCount = { homeHeaderCount },
        dataCount = { homePlaylists.size },
        onMove = { from, to ->
            if (from in homePlaylists.indices && to in homePlaylists.indices && from != to) {
                val mutable = homePlaylists.toMutableList()
                val moved = mutable.removeAt(from)
                mutable.add(to, moved)
                homePlaylists = mutable
                haptics.tick()
            }
        },
        onDragStopped = {
            val movedIds = homePlaylists.map { it.id.toString() }
            val movedSet = movedIds.toHashSet()
            val tailIds = orderedPlaylists.map { it.id.toString() }.filter { it !in movedSet }
            onSaveCustomOrder("playlists", movedIds + tailIds)
        }
    )

    val useVerticalWheel = effects.effectiveVerticalWheel && playlistDragState.draggingKey == null
    val wheelCenteredIndex by rememberVerticalWheelCenteredIndex(listState, useVerticalWheel)

    if (!permissionState.hasAnyAccess && permissionState.promptCompleted) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LumaLogoMark(size = 28.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Luma Player",
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        haptics.tick()
                        onNavigateLumaAi()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Luma AI",
                            tint = palette.accentSecondary
                        )
                    }
                    IconButton(onClick = {
                        haptics.tick()
                        onNavigateYouTube()
                    }) {
                        YouTubeLogoBadge(width = 24.dp, height = 17.dp)
                    }
                    IconButton(onClick = {
                        haptics.tick()
                        onNavigateSettings()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configuración",
                            tint = palette.textPrimary
                        )
                    }
                }
            }
            MediaPermissionExplanatoryView(
                permissionState = permissionState,
                focusLabel = "tu música y tus vídeos",
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top Brand Bar
        item(key = "home_brand_bar", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LumaLogoMark(size = 28.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Luma Player",
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row {
                    IconButton(onClick = {
                        haptics.tick()
                        onOpenSearch()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Buscar",
                            tint = palette.textPrimary
                        )
                    }
                    IconButton(onClick = {
                        haptics.tick()
                        onNavigateSettings()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configuración",
                            tint = palette.textPrimary
                        )
                    }
                }
            }
        }

        // Quick Action Shortcuts
        item(key = "home_shortcuts", contentType = "shortcuts") {
            val shortcuts = remember(playbackState.queue.size, favoriteCount) {
                listOf(
                    Triple("Luma AI", Icons.Rounded.AutoAwesome, onNavigateLumaAi),
                    Triple("YouTube", Icons.Rounded.PlayCircle, onNavigateYouTube),
                    Triple("Cola (${playbackState.queue.size})", Icons.Rounded.QueueMusic, onNavigateQueue),
                    Triple("Ecualizador", Icons.Rounded.Equalizer, onNavigateEqualizer),
                    Triple("Favoritos ($favoriteCount)", Icons.Rounded.Favorite, onNavigateFavorites),
                    Triple("Explorar", Icons.Rounded.Explore, onOpenSearch)
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = shortcuts,
                    key = { it.first },
                    contentType = { "shortcut_pill" }
                ) { (label, icon, action) ->
                    LiquidGlassCard(
                        cornerRadius = 16.dp,
                        tier = LumaGlassTier.ROW,
                        onClick = {
                            haptics.tick()
                            action()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Partial permission banner if audio or video was skipped
        if (!permissionState.hasAllAccess && permissionState.promptCompleted) {
            item {
                MissingMediaCategoryBanner(
                    title = if (!permissionState.audioGranted) "Falta acceso a tu música" else "Falta acceso a tus vídeos",
                    subtitle = if (!permissionState.audioGranted) {
                        "Concede permiso de audio para detectar automáticamente tus canciones locales."
                    } else {
                        "Concede permiso de vídeo para detectar automáticamente tus vídeos locales."
                    },
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }

        // Hero Now Playing Card
        item(key = "home_hero_now_playing", contentType = "hero") {
            val heroTitle = playbackState.currentTitle.ifBlank {
                tracks.firstOrNull()?.title ?: "Explora tu biblioteca"
            }
            val heroSubtitle = playbackState.currentSubtitle.ifBlank {
                tracks.firstOrNull()?.artist ?: "${tracks.size} canciones · ${videos.size} vídeos"
            }
            val heroArt = playbackState.currentArtUri ?: tracks.firstOrNull()?.albumArtUri

            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 24.dp,
                strong = true,
                onClick = {
                    if (playbackState.currentMediaId != null) {
                        onOpenPlayer()
                    } else if (tracks.isNotEmpty()) {
                        onPlayTracks(tracks, 0)
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        artUri = heroArt,
                        title = heroTitle,
                        modifier = Modifier.size(84.dp),
                        cornerRadius = 18.dp,
                        targetSizeDp = 84.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (playbackState.currentMediaId != null) "Reproducción actual" else "Listo para escuchar",
                            color = palette.accentSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = heroTitle,
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = heroSubtitle,
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary.copy(alpha = 0.25f))
                            .clickable {
                                haptics.impact()
                                if (playbackState.currentMediaId != null) {
                                    onTogglePlayPause()
                                } else if (tracks.isNotEmpty()) {
                                    onPlayTracks(tracks, 0)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = playbackState.isPlaying,
                            transitionSpec = {
                                (scaleIn(tween(effects.duration(170)), initialScale = 0.7f) + fadeIn(tween(effects.duration(150))))
                                    .togetherWith(scaleOut(tween(effects.duration(120))) + fadeOut(tween(effects.duration(120))))
                            },
                            label = "home_hero_play"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir o pausar",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }

        // Luma AI Assistant Entry Card
        item(key = "home_luma_ai_card", contentType = "luma_ai_entry") {
            LiquidGlassCard(
                tier = LumaGlassTier.ROW,
                onClick = {
                    haptics.tick()
                    onNavigateLumaAi()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(palette.accentPrimary, palette.accentSecondary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Luma AI",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Luma AI",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Conversa con tu asistente o diseña ideas musicales",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Abrir Luma AI",
                        tint = palette.textMuted
                    )
                }
            }
        }

        // YouTube Online Search & Playback Card
        item(key = "home_youtube_card", contentType = "youtube_entry") {
            LiquidGlassCard(
                tier = LumaGlassTier.ROW,
                onClick = {
                    haptics.tick()
                    onNavigateYouTube()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeLogoBadge(width = 36.dp, height = 25.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YouTube",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Buscar y reproducir música y vídeos online",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Abrir YouTube",
                        tint = palette.textMuted
                    )
                }
            }
        }

        // Recientes Cover Flow 3D Carousel
        item(key = "home_recents_section", contentType = "recents") {
            Column {
                SectionHeader(
                    title = "Recientes",
                    actionLabel = "Ver todo",
                    onAction = onNavigateMusic
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (featuredRecents.isEmpty()) {
                    LiquidGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                    ) {
                        Text(
                            text = "Aún no se detectaron pistas locales. Agrega archivos de audio al dispositivo.",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    CoverFlowCarousel(
                        items = featuredRecents,
                        key = { _, t -> "recent_${t.id}" },
                        baseCardWidth = 154.dp,
                        onItemClick = { idx, _ -> onPlayTracks(featuredRecents, idx) },
                        contentType = "recent_track"
                    ) { _, track, isCentered, cardWidth, onCardClick ->
                        val isTrackPlaying = track.id == playbackState.currentMediaId
                        LiquidGlassCard(
                            cornerRadius = 20.dp,
                            strong = isCentered || isTrackPlaying,
                            tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = onCardClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isTrackPlaying) {
                                        Modifier.border(
                                            BorderStroke(1.5.dp, palette.accentSecondary.copy(alpha = 0.78f)),
                                            RoundedCornerShape(20.dp)
                                        )
                                    } else Modifier
                                )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box {
                                    ArtworkThumbnail(
                                        artUri = track.albumArtUri,
                                        title = track.title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(cardWidth - 20.dp),
                                        cornerRadius = 14.dp,
                                        targetSizeDp = 156.dp
                                    )
                                    if (isTrackPlaying) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.Black.copy(alpha = 0.65f))
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            MiniEqualizerIndicator(
                                                isPlaying = playbackState.isPlaying,
                                                accentColor = palette.accentSecondary
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = track.title,
                                    color = if (isTrackPlaying) palette.accentSecondary else palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Álbumes destacados Cover Flow 3D
        if (featuredAlbums.isNotEmpty()) {
            item(key = "home_albums_section", contentType = "albums") {
                Column {
                    SectionHeader(
                        title = "Álbumes destacados",
                        actionLabel = "Ver todo",
                        onAction = onNavigateMusic
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CoverFlowCarousel(
                        items = featuredAlbums,
                        key = { _, a -> "home_alb_${a.albumId}_${a.name}" },
                        baseCardWidth = 156.dp,
                        onItemClick = { _, album -> onPlayTracks(album.tracks, 0) },
                        contentType = "featured_album"
                    ) { _, album, isCentered, cardWidth, onCardClick ->
                        val containsPlaying = album.tracks.any { it.id == playbackState.currentMediaId }
                        LiquidGlassCard(
                            cornerRadius = 20.dp,
                            strong = isCentered || containsPlaying,
                            tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = onCardClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (containsPlaying) {
                                        Modifier.border(
                                            BorderStroke(1.5.dp, palette.accentSecondary.copy(alpha = 0.72f)),
                                            RoundedCornerShape(20.dp)
                                        )
                                    } else Modifier
                                )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                ArtworkThumbnail(
                                    artUri = album.artUri,
                                    title = album.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cardWidth - 20.dp),
                                    cornerRadius = 14.dp,
                                    targetSizeDp = 156.dp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = album.name,
                                    color = if (containsPlaying) palette.accentSecondary else palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${album.artist} · ${album.tracks.size}",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Vídeos locales Cover Flow 3D Carousel
        if (recentVideos.isNotEmpty()) {
            item(key = "home_videos_section", contentType = "videos") {
                Column {
                    SectionHeader(
                        title = "Vídeos recientes",
                        actionLabel = "Ver todo",
                        onAction = onNavigateVideos
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CoverFlowCarousel(
                        items = recentVideos,
                        key = { _, v -> "home_vid_${v.id}" },
                        baseCardWidth = 192.dp,
                        onItemClick = { _, video -> onPlayVideo(video) },
                        contentType = "recent_video"
                    ) { _, video, isCentered, _, onCardClick ->
                        val videoReq = remember(context, video.contentUri, videoThumbW, videoThumbH) {
                            ImageRequest.Builder(context)
                                .data(video.contentUri)
                                .videoFrameMillis(1500)
                                .size(videoThumbW, videoThumbH)
                                .scale(Scale.FILL)
                                .allowRgb565(true)
                                .crossfade(false)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        LiquidGlassCard(
                            cornerRadius = 20.dp,
                            strong = isCentered,
                            tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = onCardClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(106.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.backgroundMid),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = videoReq,
                                        contentDescription = video.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Text(
                                        text = formatDuration(video.durationMs),
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = video.title,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = video.folderName,
                                    color = palette.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tus Playlists Header
        item(key = "home_playlists_header", contentType = "section_header") {
            SectionHeader(
                title = "Tus playlists",
                actionLabel = "Ver todo",
                onAction = onNavigatePlaylists
            )
        }

        // Favoritos Dedicated Card
        item(key = "home_favorites_card", contentType = "favorites_card") {
            LiquidGlassCard(
                tier = LumaGlassTier.ROW,
                onClick = {
                    haptics.tick()
                    onNavigateFavorites()
                },
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF9C6BFF), Color(0xFFFF5E9E))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Favoritos",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Favoritos",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$favoriteCount canciones",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = palette.textMuted
                    )
                }
            }
        }

        // Reorderable Playlists Cards
        itemsIndexed(
            items = homePlaylists,
            key = { _, pl -> "home_pl_${pl.id}" },
            contentType = { _, _ -> "home_playlist_card" }
        ) { idx, playlist ->
            val itemKey = "home_pl_${playlist.id}"
            val itemListIndex = homeHeaderCount + idx
            val isDragging = playlistDragState.isDragging(itemKey)
            val isWheelCentered = useVerticalWheel && itemListIndex == wheelCenteredIndex
            val dragScale by animateFloatAsState(
                targetValue = if (isDragging && effects.effectiveAnimations) 1.03f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "home_pl_drag_scale"
            )

            LiquidGlassCard(
                tier = if (isDragging || isWheelCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                strong = isDragging || isWheelCentered,
                enableBackdropBlur = false,
                onClick = {
                    if (playlistDragState.draggingKey == null) {
                        haptics.tick()
                        onOpenPlaylist(playlist.id)
                    }
                },
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .then(if (isDragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                    .zIndex(verticalWheelZIndex(itemListIndex, wheelCenteredIndex, useVerticalWheel, isDragging))
                    .verticalWheel3DEffect(
                        listState = listState,
                        itemIndex = itemListIndex,
                        enabled = useVerticalWheel,
                        isDragging = isDragging,
                        itemSpacingDp = 18.dp
                    )
                    .graphicsLayer {
                        translationY += playlistDragState.currentDisplacementFor(itemKey)
                        scaleX *= dragScale
                        scaleY *= dragScale
                    }
                    .then(
                        if (isDragging) {
                            Modifier.border(
                                BorderStroke(1.5.dp, palette.accentSecondary.copy(alpha = 0.85f)),
                                RoundedCornerShape(20.dp)
                            )
                        } else Modifier
                    )
                    .pointerInput(playlistDragState, itemKey) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                playlistDragState.startDrag(itemKey, idx)
                                haptics.impact()
                            },
                            onDragEnd = { playlistDragState.endDrag() },
                            onDragCancel = { playlistDragState.endDrag() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                playlistDragState.onDragBy(dragAmount.y)
                            }
                        )
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        artUri = playlist.tracks.firstOrNull()?.albumArtUri,
                        title = playlist.name,
                        modifier = Modifier.size(48.dp),
                        cornerRadius = 14.dp,
                        targetSizeDp = 48.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${playlist.tracks.size} canciones",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (isDragging) {
                        DragPositionBadge(
                            positionOneBased = idx + 1,
                            accentColor = palette.accentSecondary,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = palette.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionLabel,
                color = palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
