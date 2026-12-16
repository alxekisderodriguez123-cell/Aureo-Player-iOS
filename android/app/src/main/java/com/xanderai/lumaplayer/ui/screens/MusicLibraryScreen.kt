package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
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
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MediaPermissionExplanatoryView
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun MusicLibraryScreen(
    tracks: List<AudioTrack>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    favoriteIds: Set<Long>,
    playlists: List<Playlist>,
    currentPlayingId: Long?,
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

    val songsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsGridState = rememberLazyGridState()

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
            haptics.tick()
            highlightedTrackId = track.id
            onPlayTracks(latestFilteredTracks, idx)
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = filteredTracks,
                            key = { _, item -> item.id },
                            contentType = { _, _ -> "track_row" }
                        ) { idx, track ->
                            TrackRow(
                                index = idx,
                                track = track,
                                isPlaying = track.id == currentPlayingId,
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
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Horizontal Featured Albums Carousel
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            items(
                                items = featuredAlbums,
                                key = { "row_${it.albumId}_${it.name}" },
                                contentType = { "album_featured" }
                            ) { album ->
                                LiquidGlassCard(
                                    cornerRadius = 18.dp,
                                    onClick = { onPlayTracks(album.tracks, 0) },
                                    modifier = Modifier.width(136.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        ArtworkThumbnail(
                                            artUri = album.artUri,
                                            title = album.name,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(112.dp),
                                            cornerRadius = 12.dp,
                                            targetSizeDp = 116.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = album.name,
                                            color = palette.textPrimary,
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

                        // Adaptive Grid
                        LazyVerticalGrid(
                            state = albumsGridState,
                            columns = GridCells.Adaptive(minSize = 152.dp),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                items = filteredAlbums,
                                key = { "${it.albumId}_${it.name}" },
                                contentType = { "album_card" }
                            ) { album ->
                                LiquidGlassCard(
                                    onClick = {
                                        haptics.tick()
                                        onPlayTracks(album.tracks, 0)
                                    }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        ArtworkThumbnail(
                                            artUri = album.artUri,
                                            title = album.name,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(132.dp),
                                            cornerRadius = 14.dp,
                                            targetSizeDp = 140.dp
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = album.name,
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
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
            }

            else -> {
                val filteredArtists = remember(artists, searchQuery) {
                    if (searchQuery.isBlank()) artists
                    else artists.filter { it.name.contains(searchQuery, ignoreCase = true) }
                }
                if (filteredArtists.isEmpty()) {
                    EmptyMediaState(
                        title = "Sin artistas",
                        subtitle = "Escanea tu dispositivo para agrupar tus pistas por artista.",
                        onRefresh = onRefresh
                    )
                } else {
                    LazyVerticalGrid(
                        state = artistsGridState,
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = filteredArtists,
                            key = { it.name },
                            contentType = { "artist_card" }
                        ) { artist ->
                            LiquidGlassCard(
                                onClick = {
                                    haptics.tick()
                                    onPlayTracks(artist.tracks, 0)
                                }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArtworkThumbnail(
                                        artUri = artist.artUri,
                                        title = artist.name,
                                        modifier = Modifier.size(86.dp),
                                        cornerRadius = 43.dp,
                                        targetSizeDp = 86.dp
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = artist.name,
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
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
    isPlaying: Boolean,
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
    var menuExpanded by remember { mutableStateOf(false) }

    val highlightColor = when {
        isTempHighlighted -> palette.accentPrimary.copy(alpha = 0.24f)
        isPlaying -> palette.accentPrimary.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val durationLabel = remember(track.durationMs) { formatDuration(track.durationMs) }
    val subtitleLabel = remember(track.artist, track.album) { "${track.artist} · ${track.album}" }

    LiquidGlassCard(
        modifier = modifier,
        cornerRadius = 16.dp,
        strong = isPlaying || isTempHighlighted,
        tier = LumaGlassTier.ROW,
        enableBackdropBlur = false,
        onClick = { onTrackClick(index, track) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (highlightColor != Color.Transparent) Modifier.background(highlightColor) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkThumbnail(
                artUri = track.albumArtUri,
                title = track.title,
                modifier = Modifier.size(48.dp),
                cornerRadius = 12.dp,
                targetSizeDp = 48.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = if (isPlaying) palette.accentSecondary else palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = durationLabel,
                color = palette.textMuted,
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
