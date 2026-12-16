package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.AlbumGroup
import com.xanderai.lumaplayer.data.model.ArtistGroup
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.DurationFilter
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.data.model.SortOrder
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MediaPermissionExplanatoryView
import com.xanderai.lumaplayer.ui.components.MiniEqualizerIndicator
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.lumaPinchToZoom
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberPinchZoomController
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MusicLibraryScreen(
    tracks: List<AudioTrack>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    favoriteIds: Set<Long>,
    playlists: List<Playlist>,
    currentPlayingId: Long?,
    isPlayingNow: Boolean = false,
    activeAccentColor: Color? = null,
    songsZoomLevel: Int = 1,
    albumsZoomColumns: Int = 2,
    artistsZoomColumns: Int = 2,
    onChangeSongsZoom: (Int) -> Unit = {},
    onChangeAlbumsZoom: (Int) -> Unit = {},
    onChangeArtistsZoom: (Int) -> Unit = {},
    isScanning: Boolean,
    permissionState: MediaPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    initialSearchOpen: Boolean = false,
    onRefresh: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int) -> Unit,
    onEnqueueNext: (AudioTrack) -> Unit,
    onEnqueueEnd: (AudioTrack) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onAddToPlaylist: (Long, Long) -> Unit,
    onUpdateTrackMetadata: (AudioTrack, String, String, String) -> Unit,
    onSetCustomCover: (AudioTrack, Uri) -> Unit,
    onExcludeFolder: (String) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val scope = rememberCoroutineScope()
    val pinchController = rememberPinchZoomController()

    val songsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsGridState = rememberLazyGridState()

    val zoomSongs = songsZoomLevel.coerceIn(0, 2)
    val zoomAlbumsCols = albumsZoomColumns.coerceIn(1, 4)
    val zoomArtistsCols = artistsZoomColumns.coerceIn(1, 4)
    val resolvedAccent = activeAccentColor ?: palette.accentSecondary

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 Canciones, 1 Álbumes, 2 Artistas
    var searchOpen by rememberSaveable { mutableStateOf(initialSearchOpen) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    var sortOrder by rememberSaveable { mutableStateOf(SortOrder.DATE_ADDED) }
    var sortAscending by rememberSaveable { mutableStateOf(false) }
    var durationFilter by rememberSaveable { mutableStateOf(DurationFilter.ALL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var highlightedTrackId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(highlightedTrackId) {
        if (highlightedTrackId != null) {
            delay(650L)
            highlightedTrackId = null
        }
    }

    var playlistPickerTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var infoTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var editTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var coverTargetTrack by remember { mutableStateOf<AudioTrack?>(null) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = coverTargetTrack
        coverTargetTrack = null
        if (uri != null && target != null) {
            onSetCustomCover(target, uri)
        }
    }

    val filteredTracks = remember(tracks, searchQuery, onlyFavorites, sortOrder, sortAscending, durationFilter, favoriteIds) {
        val base = tracks.asSequence()
            .filter { !onlyFavorites || favoriteIds.contains(it.id) }
            .filter { it.durationMs in durationFilter.minMs..durationFilter.maxMs }
            .filter {
                searchQuery.isBlank() ||
                    it.title.contains(searchQuery, ignoreCase = true) ||
                    it.artist.contains(searchQuery, ignoreCase = true) ||
                    it.album.contains(searchQuery, ignoreCase = true)
            }
            .toList()

        val sorted = when (sortOrder) {
            SortOrder.TITLE -> base.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST -> base.sortedBy { it.artist.lowercase() }
            SortOrder.ALBUM -> base.sortedBy { it.album.lowercase() }
            SortOrder.DURATION -> base.sortedBy { it.durationMs }
            SortOrder.DATE_ADDED -> base.sortedBy { it.dateAddedSec }
        }
        if (sortAscending) sorted else sorted.reversed()
    }

    val latestFilteredTracks by rememberUpdatedState(filteredTracks)
    val handleTrackClick: (Int, AudioTrack) -> Unit = remember {
        { idx, track ->
            if (!pinchController.isClickSuppressed()) {
                haptics.tick()
                highlightedTrackId = track.id
                onPlayTracks(latestFilteredTracks, idx)
            }
        }
    }
    val handleToggleFavorite: (Long) -> Unit = remember(onToggleFavorite) {
        { id ->
            haptics.tick()
            onToggleFavorite(id)
        }
    }
    val handleRequestAddToPlaylist: (AudioTrack) -> Unit = remember {
        { track -> playlistPickerTrack = track }
    }
    val handleShowInfo: (AudioTrack) -> Unit = remember {
        { track -> infoTrack = track }
    }
    val handleEditMetadata: (AudioTrack) -> Unit = remember {
        { track -> editTrack = track }
    }
    val handleChangeCover: (AudioTrack) -> Unit = remember {
        { track ->
            coverTargetTrack = track
            coverPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }
    val handleExcludeFolder: (AudioTrack) -> Unit = remember(onExcludeFolder) {
        { track ->
            val parent = File(track.filePath).parent
            if (!parent.isNullOrBlank()) {
                onExcludeFolder(parent)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Biblioteca",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${tracks.size} canciones · ${albums.size} álbumes",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onlyFavorites = !onlyFavorites }) {
                    Icon(
                        imageVector = if (onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Filtrar favoritos",
                        tint = if (onlyFavorites) palette.accentSecondary else palette.textPrimary
                    )
                }
                Box {
                    IconButton(onClick = { filterMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = "Filtrar por duración",
                            tint = if (durationFilter != DurationFilter.ALL) palette.accentSecondary else palette.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = { filterMenuExpanded = false }
                    ) {
                        DurationFilter.entries.forEach { df ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (df == durationFilter) "✓ ${df.label}" else df.label
                                    )
                                },
                                onClick = {
                                    durationFilter = df
                                    filterMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Sort,
                            contentDescription = "Ordenar",
                            tint = palette.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    Text(if (order == sortOrder) "✓ ${order.label}" else order.label)
                                },
                                onClick = {
                                    sortOrder = order
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = { sortAscending = !sortAscending }) {
                    Icon(
                        imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = if (sortAscending) "Orden ascendente" else "Orden descendente",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Actualizar biblioteca",
                        tint = palette.textPrimary
                    )
                }
                IconButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                }) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Buscar",
                        tint = palette.textPrimary
                    )
                }
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por canción, artista o álbum...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accentPrimary,
                    unfocusedBorderColor = palette.glassSubtleBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 10.dp)
            )
        }

        // Segmented Tabs with sliding capsule indicator: Canciones / Álbumes / Artistas
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            cornerRadius = 18.dp,
            tier = LumaGlassTier.ROW
        ) {
            val tabLabels = listOf("Canciones", "Álbumes", "Artistas")
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            ) {
                val tabWidth = maxWidth / tabLabels.size
                val indicatorOffsetState = animateDpAsState(
                    targetValue = tabWidth * selectedTab,
                    animationSpec = if (effects.effectiveAnimations) {
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    } else tween(1),
                    label = "library_tab_indicator"
                )
                val tabPillShape = remember { RoundedCornerShape(14.dp) }
                val tabPillBrush = remember(palette.accentPrimary, palette.accentSecondary) {
                    Brush.horizontalGradient(
                        listOf(palette.accentPrimary, palette.accentSecondary.copy(alpha = 0.85f))
                    )
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorOffsetState.value.roundToPx(), 0) }
                        .width(tabWidth)
                        .height(38.dp)
                        .clip(tabPillShape)
                        .background(tabPillBrush)
                        .border(1.dp, palette.glassHighlightBorder.copy(alpha = 0.4f), tabPillShape)
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    tabLabels.forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    haptics.tick()
                                    selectedTab = idx
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!permissionState.audioGranted && permissionState.promptCompleted) {
            MediaPermissionExplanatoryView(
                permissionState = permissionState,
                focusLabel = "tus archivos de audio (MP3, FLAC, AAC, WAV, OGG)",
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        when (selectedTab) {
            0 -> {
                if (filteredTracks.isEmpty()) {
                    EmptyMediaState(
                        title = if (isScanning) "Escaneando biblioteca musical…" else "Sin canciones disponibles",
                        subtitle = if (isScanning) {
                            "Leyendo metadatos ID3 y carátulas incrustadas de tus archivos locales."
                        } else {
                            "No se encontraron pistas que coincidan con tus filtros actuales."
                        },
                        onRefresh = onRefresh
                    )
                } else {
                    LazyColumn(
                        state = songsListState,
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(if (zoomSongs == 0) 6.dp else if (zoomSongs == 2) 10.dp else 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .lumaPinchToZoom(
                                enabled = effects.pinchZoomEnabled,
                                controller = pinchController,
                                sensitivity = effects.gestureSensitivity,
                                onZoomIn = {
                                    if (zoomSongs < 2) {
                                        val anchor = songsListState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeSongsZoom(zoomSongs + 1)
                                        scope.launch { songsListState.scrollToItem(anchor) }
                                    }
                                },
                                onZoomOut = {
                                    if (zoomSongs > 0) {
                                        val anchor = songsListState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeSongsZoom(zoomSongs - 1)
                                        scope.launch { songsListState.scrollToItem(anchor) }
                                    }
                                }
                            )
                    ) {
                        itemsIndexed(
                            items = filteredTracks,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "track_row" }
                        ) { idx, track ->
                            TrackRow(
                                index = idx,
                                track = track,
                                zoomLevel = zoomSongs,
                                isCurrentTrack = track.id == currentPlayingId,
                                isActivelyPlaying = track.id == currentPlayingId && isPlayingNow,
                                activeAccent = resolvedAccent,
                                isTempHighlighted = track.id == highlightedTrackId,
                                isFavorite = favoriteIds.contains(track.id),
                                onTrackClick = handleTrackClick,
                                onToggleFavoriteTrack = handleToggleFavorite,
                                onEnqueueNext = onEnqueueNext,
                                onEnqueueEnd = onEnqueueEnd,
                                onRequestAddToPlaylist = handleRequestAddToPlaylist,
                                onShowInfo = handleShowInfo,
                                onEditMetadata = handleEditMetadata,
                                onChangeCover = handleChangeCover,
                                onExcludeFolder = handleExcludeFolder
                            )
                        }
                    }
                }
            }

            1 -> {
                val filteredAlbums = remember(albums, searchQuery) {
                    if (searchQuery.isBlank()) albums
                    else albums.filter {
                        it.name.contains(searchQuery, ignoreCase = true) ||
                            it.artist.contains(searchQuery, ignoreCase = true)
                    }
                }
                val featuredAlbums = remember(filteredAlbums) { filteredAlbums.take(10) }
                if (filteredAlbums.isEmpty()) {
                    EmptyMediaState(
                        title = "Sin álbumes",
                        subtitle = "Agrega música local o actualiza el escaneo de tu biblioteca.",
                        onRefresh = onRefresh
                    )
                } else {
                    LazyVerticalGrid(
                        state = albumsGridState,
                        columns = GridCells.Fixed(zoomAlbumsCols),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (zoomAlbumsCols >= 3) 8.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (zoomAlbumsCols >= 3) 8.dp else 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .lumaPinchToZoom(
                                enabled = effects.pinchZoomEnabled,
                                controller = pinchController,
                                sensitivity = effects.gestureSensitivity,
                                onZoomIn = {
                                    if (zoomAlbumsCols > 1) {
                                        val anchor = albumsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeAlbumsZoom(zoomAlbumsCols - 1)
                                        scope.launch { albumsGridState.scrollToItem(anchor) }
                                    }
                                },
                                onZoomOut = {
                                    if (zoomAlbumsCols < 4) {
                                        val anchor = albumsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeAlbumsZoom(zoomAlbumsCols + 1)
                                        scope.launch { albumsGridState.scrollToItem(anchor) }
                                    }
                                }
                            )
                    ) {
                        if (!searchOpen && featuredAlbums.size > 1) {
                            item(
                                key = "albums_coverflow_strip",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "albums_featured_strip"
                            ) {
                                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                    Text(
                                        text = "Álbumes destacados",
                                        color = palette.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                    CoverFlowCarousel(
                                        items = featuredAlbums,
                                        key = { _, a -> "alb_cf_${a.albumId}_${a.name}" },
                                        baseCardWidth = 148.dp,
                                        onItemClick = { _, album ->
                                            if (!pinchController.isClickSuppressed()) {
                                                onPlayTracks(album.tracks, 0)
                                            }
                                        },
                                        contentType = "album_featured"
                                    ) { _, album, isCentered, cardWidth, onCardClick ->
                                        val hasPlaying = album.tracks.any { it.id == currentPlayingId }
                                        LiquidGlassCard(
                                            cornerRadius = 18.dp,
                                            strong = isCentered || hasPlaying,
                                            tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                            enableBackdropBlur = false,
                                            onClick = onCardClick,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (hasPlaying) {
                                                        Modifier.border(
                                                            BorderStroke(1.5.dp, resolvedAccent.copy(alpha = 0.78f)),
                                                            RoundedCornerShape(18.dp)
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
                                                    cornerRadius = 12.dp,
                                                    targetSizeDp = 140.dp
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = album.name,
                                                    color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${album.tracks.size} pistas",
                                                    color = palette.textMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        items(
                            items = filteredAlbums,
                            key = { "${it.albumId}_${it.name}" },
                            contentType = { "album_card" }
                        ) { album ->
                            val hasPlaying = album.tracks.any { it.id == currentPlayingId }
                            val compact = zoomAlbumsCols >= 3
                            LiquidGlassCard(
                                cornerRadius = if (compact) 16.dp else 20.dp,
                                strong = hasPlaying,
                                tier = LumaGlassTier.ROW,
                                enableBackdropBlur = false,
                                onClick = {
                                    if (!pinchController.isClickSuppressed()) {
                                        haptics.tick()
                                        onPlayTracks(album.tracks, 0)
                                    }
                                },
                                modifier = if (hasPlaying) {
                                    Modifier.border(
                                        BorderStroke(1.4.dp, resolvedAccent.copy(alpha = 0.75f)),
                                        RoundedCornerShape(if (compact) 16.dp else 20.dp)
                                    )
                                } else Modifier
                            ) {
                                if (zoomAlbumsCols == 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ArtworkThumbnail(
                                            artUri = album.artUri,
                                            title = album.name,
                                            modifier = Modifier.size(72.dp),
                                            cornerRadius = 14.dp,
                                            targetSizeDp = 72.dp
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = album.name,
                                                color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${album.artist} · ${album.tracks.size} canciones",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (hasPlaying) {
                                            MiniEqualizerIndicator(
                                                isPlaying = isPlayingNow,
                                                accentColor = resolvedAccent
                                            )
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.padding(if (compact) 7.dp else 10.dp)) {
                                        Box {
                                            ArtworkThumbnail(
                                                artUri = album.artUri,
                                                title = album.name,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f),
                                                cornerRadius = if (compact) 10.dp else 14.dp,
                                                targetSizeDp = if (compact) 100.dp else 140.dp
                                            )
                                            if (hasPlaying) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(6.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                        .padding(horizontal = 5.dp, vertical = 3.dp)
                                                ) {
                                                    MiniEqualizerIndicator(
                                                        isPlaying = isPlayingNow,
                                                        accentColor = resolvedAccent
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(if (compact) 5.dp else 8.dp))
                                        Text(
                                            text = album.name,
                                            color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                            fontSize = if (compact) 12.sp else 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${album.artist} · ${album.tracks.size}",
                                            color = palette.textSecondary,
                                            fontSize = if (compact) 10.sp else 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val filteredArtists = remember(artists, searchQuery) {
                    if (searchQuery.isBlank()) artists
                    else artists.filter { it.name.contains(searchQuery, ignoreCase = true) }
                }
                val featuredArtists = remember(filteredArtists) { filteredArtists.take(10) }
                if (filteredArtists.isEmpty()) {
                    EmptyMediaState(
                        title = "Sin artistas",
                        subtitle = "Escanea tu dispositivo para agrupar tus pistas por artista.",
                        onRefresh = onRefresh
                    )
                } else {
                    LazyVerticalGrid(
                        state = artistsGridState,
                        columns = GridCells.Fixed(zoomArtistsCols),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (zoomArtistsCols >= 3) 8.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (zoomArtistsCols >= 3) 8.dp else 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .lumaPinchToZoom(
                                enabled = effects.pinchZoomEnabled,
                                controller = pinchController,
                                sensitivity = effects.gestureSensitivity,
                                onZoomIn = {
                                    if (zoomArtistsCols > 1) {
                                        val anchor = artistsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeArtistsZoom(zoomArtistsCols - 1)
                                        scope.launch { artistsGridState.scrollToItem(anchor) }
                                    }
                                },
                                onZoomOut = {
                                    if (zoomArtistsCols < 4) {
                                        val anchor = artistsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangeArtistsZoom(zoomArtistsCols + 1)
                                        scope.launch { artistsGridState.scrollToItem(anchor) }
                                    }
                                }
                            )
                    ) {
                        if (!searchOpen && featuredArtists.size > 1) {
                            item(
                                key = "artists_coverflow_strip",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "artists_featured_strip"
                            ) {
                                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                    Text(
                                        text = "Artistas destacados",
                                        color = palette.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                    CoverFlowCarousel(
                                        items = featuredArtists,
                                        key = { _, a -> "art_cf_${a.name}" },
                                        baseCardWidth = 142.dp,
                                        onItemClick = { _, artist ->
                                            if (!pinchController.isClickSuppressed()) {
                                                onPlayTracks(artist.tracks, 0)
                                            }
                                        },
                                        contentType = "artist_featured"
                                    ) { _, artist, isCentered, _, onCardClick ->
                                        val hasPlaying = artist.tracks.any { it.id == currentPlayingId }
                                        LiquidGlassCard(
                                            cornerRadius = 20.dp,
                                            strong = isCentered || hasPlaying,
                                            tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                            enableBackdropBlur = false,
                                            onClick = onCardClick,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (hasPlaying) {
                                                        Modifier.border(
                                                            BorderStroke(1.5.dp, resolvedAccent.copy(alpha = 0.78f)),
                                                            RoundedCornerShape(20.dp)
                                                        )
                                                    } else Modifier
                                                )
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                ArtworkThumbnail(
                                                    artUri = artist.artUri,
                                                    title = artist.name,
                                                    modifier = Modifier.size(86.dp),
                                                    cornerRadius = 43.dp,
                                                    targetSizeDp = 86.dp
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = artist.name,
                                                    color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${artist.tracks.size} canciones",
                                                    color = palette.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        items(
                            items = filteredArtists,
                            key = { it.name },
                            contentType = { "artist_card" }
                        ) { artist ->
                            val hasPlaying = artist.tracks.any { it.id == currentPlayingId }
                            val compact = zoomArtistsCols >= 3
                            LiquidGlassCard(
                                cornerRadius = if (compact) 16.dp else 20.dp,
                                strong = hasPlaying,
                                tier = LumaGlassTier.ROW,
                                enableBackdropBlur = false,
                                onClick = {
                                    if (!pinchController.isClickSuppressed()) {
                                        haptics.tick()
                                        onPlayTracks(artist.tracks, 0)
                                    }
                                },
                                modifier = if (hasPlaying) {
                                    Modifier.border(
                                        BorderStroke(1.4.dp, resolvedAccent.copy(alpha = 0.75f)),
                                        RoundedCornerShape(if (compact) 16.dp else 20.dp)
                                    )
                                } else Modifier
                            ) {
                                if (zoomArtistsCols == 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ArtworkThumbnail(
                                            artUri = artist.artUri,
                                            title = artist.name,
                                            modifier = Modifier.size(62.dp),
                                            cornerRadius = 31.dp,
                                            targetSizeDp = 62.dp
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = artist.name,
                                                color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${artist.tracks.size} canciones",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (hasPlaying) {
                                            MiniEqualizerIndicator(
                                                isPlaying = isPlayingNow,
                                                accentColor = resolvedAccent
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(if (compact) 8.dp else 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        val avatarDp = if (compact) 58.dp else 86.dp
                                        ArtworkThumbnail(
                                            artUri = artist.artUri,
                                            title = artist.name,
                                            modifier = Modifier.size(avatarDp),
                                            cornerRadius = avatarDp / 2,
                                            targetSizeDp = avatarDp
                                        )
                                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
                                        Text(
                                            text = artist.name,
                                            color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                            fontSize = if (compact) 12.sp else 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${artist.tracks.size} canciones",
                                            color = palette.textSecondary,
                                            fontSize = if (compact) 10.sp else 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    playlistPickerTrack?.let { targetTrack ->
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { playlistPickerTrack = null },
            onSelectPlaylist = { playlistId ->
                onAddToPlaylist(playlistId, targetTrack.id)
                playlistPickerTrack = null
            }
        )
    }

    infoTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { infoTrack = null },
            title = { Text("Información del archivo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Título: ${track.title}", fontSize = 13.sp)
                    Text("Artista: ${track.artist}", fontSize = 13.sp)
                    Text("Álbum: ${track.album}", fontSize = 13.sp)
                    Text("Duración: ${formatDuration(track.durationMs)}", fontSize = 13.sp)
                    Text("Formato: ${track.mimeType}", fontSize = 13.sp)
                    if (track.bitrateKbps > 0) {
                        Text("Tasa de bits: ${track.bitrateKbps} kbps", fontSize = 13.sp)
                    }
                    Text(
                        "Tamaño: ${String.format("%.2f MB", track.sizeBytes / (1024.0 * 1024.0))}",
                        fontSize = 13.sp
                    )
                    if (track.filePath.isNotBlank()) {
                        Text("Ruta: ${track.filePath}", fontSize = 11.sp, color = Color.Gray)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoTrack = null }) { Text("Cerrar") }
            }
        )
    }

    editTrack?.let { track ->
        var titleState by remember(track.id) { mutableStateOf(track.title) }
        var artistState by remember(track.id) { mutableStateOf(track.artist) }
        var albumState by remember(track.id) { mutableStateOf(track.album) }

        AlertDialog(
            onDismissRequest = { editTrack = null },
            title = { Text("Editar metadatos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleState,
                        onValueChange = { titleState = it },
                        label = { Text("Título") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = artistState,
                        onValueChange = { artistState = it },
                        label = { Text("Artista") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = albumState,
                        onValueChange = { albumState = it },
                        label = { Text("Álbum") },
                        singleLine = true
                    )
                    TextButton(
                        onClick = {
                            coverTargetTrack = track
                            editTrack = null
                            coverPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Elegir portada personalizada")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateTrackMetadata(track, titleState, artistState, albumState)
                        editTrack = null
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { editTrack = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun EmptyMediaState(
    title: String,
    subtitle: String,
    onRefresh: () -> Unit
) {
    val palette = LocalLumaPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(cornerRadius = 24.dp) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = palette.accentSecondary,
                    modifier = Modifier.size(38.dp)
                )
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = onRefresh) {
                    Text("Volver a escanear", color = palette.accentSecondary)
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    modifier: Modifier = Modifier,
    index: Int,
    track: AudioTrack,
    zoomLevel: Int,
    isCurrentTrack: Boolean,
    isActivelyPlaying: Boolean,
    activeAccent: Color,
    isTempHighlighted: Boolean,
    isFavorite: Boolean,
    onTrackClick: (Int, AudioTrack) -> Unit,
    onToggleFavoriteTrack: (Long) -> Unit,
    onEnqueueNext: (AudioTrack) -> Unit,
    onEnqueueEnd: (AudioTrack) -> Unit,
    onRequestAddToPlaylist: (AudioTrack) -> Unit,
    onShowInfo: (AudioTrack) -> Unit,
    onEditMetadata: (AudioTrack) -> Unit,
    onChangeCover: (AudioTrack) -> Unit,
    onExcludeFolder: (AudioTrack) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    var menuExpanded by remember { mutableStateOf(false) }

    val highlightColor by animateColorAsState(
        targetValue = when {
            isTempHighlighted -> activeAccent.copy(alpha = 0.24f)
            isCurrentTrack -> activeAccent.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = effects.duration(340)),
        label = "track_row_bg"
    )
    val activeBorderColor by animateColorAsState(
        targetValue = if (isCurrentTrack) activeAccent.copy(alpha = 0.72f) else Color.Transparent,
        animationSpec = tween(durationMillis = effects.duration(340)),
        label = "track_row_border"
    )
    val durationLabel = remember(track.durationMs) { formatDuration(track.durationMs) }
    val subtitleLabel = remember(track.artist, track.album) { "${track.artist} · ${track.album}" }

    val artSize = when (zoomLevel) {
        0 -> 38.dp
        2 -> 60.dp
        else -> 48.dp
    }
    val rowVPad = when (zoomLevel) {
        0 -> 6.dp
        2 -> 11.dp
        else -> 8.dp
    }

    LiquidGlassCard(
        modifier = modifier.then(
            if (isCurrentTrack) {
                Modifier.border(BorderStroke(1.3.dp, activeBorderColor), RoundedCornerShape(16.dp))
            } else Modifier
        ),
        cornerRadius = 16.dp,
        strong = isCurrentTrack || isTempHighlighted,
        tier = LumaGlassTier.ROW,
        enableBackdropBlur = false,
        onClick = { onTrackClick(index, track) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (highlightColor != Color.Transparent) Modifier.background(highlightColor) else Modifier)
                .padding(horizontal = 10.dp, vertical = rowVPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkThumbnail(
                artUri = track.albumArtUri,
                title = track.title,
                modifier = Modifier.size(artSize),
                cornerRadius = if (zoomLevel == 0) 9.dp else 12.dp,
                targetSizeDp = artSize
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = if (isCurrentTrack) activeAccent else palette.textPrimary,
                    fontSize = if (zoomLevel == 0) 13.sp else if (zoomLevel == 2) 15.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleLabel,
                    color = if (isCurrentTrack) activeAccent.copy(alpha = 0.8f) else palette.textSecondary,
                    fontSize = if (zoomLevel == 0) 11.sp else 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isCurrentTrack) {
                MiniEqualizerIndicator(
                    isPlaying = isActivelyPlaying,
                    accentColor = activeAccent,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            Text(
                text = durationLabel,
                color = if (isCurrentTrack) activeAccent else palette.textMuted,
                fontSize = 12.sp
            )
            IconButton(
                onClick = { onToggleFavoriteTrack(track.id) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    tint = if (isFavorite) Color(0xFFFF5E9E) else palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opciones",
                        tint = palette.textSecondary
                    )
                }
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos") },
                            onClick = {
                                menuExpanded = false
                                onToggleFavoriteTrack(track.id)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reproducir a continuación") },
                            onClick = {
                                menuExpanded = false
                                onEnqueueNext(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a la cola") },
                            onClick = {
                                menuExpanded = false
                                onEnqueueEnd(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Añadir a playlist") },
                            onClick = {
                                menuExpanded = false
                                onRequestAddToPlaylist(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Editar metadatos") },
                            onClick = {
                                menuExpanded = false
                                onEditMetadata(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cambiar portada") },
                            onClick = {
                                menuExpanded = false
                                onChangeCover(track)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Información del archivo") },
                            onClick = {
                                menuExpanded = false
                                onShowInfo(track)
                            }
                        )
                        if (track.filePath.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text("Excluir carpeta") },
                                onClick = {
                                    menuExpanded = false
                                    onExcludeFolder(track)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir a playlist") },
        text = {
            if (playlists.isEmpty()) {
                Text("No hay playlists todavía. Crea una en la pestaña Playlists.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPlaylist(playlist.id) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(playlist.name, fontWeight = FontWeight.Medium)
                            Text("${playlist.tracks.size}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
