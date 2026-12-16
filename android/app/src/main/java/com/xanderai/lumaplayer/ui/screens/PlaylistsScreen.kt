package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.data.model.Playlist
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MiniEqualizerIndicator
import com.xanderai.lumaplayer.ui.components.lumaPinchToZoom
import com.xanderai.lumaplayer.ui.components.rememberLazyListDragReorderState
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberPinchZoomController
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.launch

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    allTracks: List<AudioTrack>,
    selectedPlaylistId: Long?,
    currentPlayingId: Long? = null,
    isPlayingNow: Boolean = false,
    activeAccentColor: Color? = null,
    playlistsZoomColumns: Int = 1,
    onChangePlaylistsZoom: (Int) -> Unit = {},
    onSelectPlaylist: (Long?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (Playlist, Int) -> Unit,
    onAddTrackToPlaylist: (Long, Long) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onReorderPlaylist: (Long, List<Long>) -> Unit,
    onExportPlaylist: (Playlist, Uri) -> Unit,
    onImportPlaylist: (String, String) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pinchController = rememberPinchZoomController()

    val playlistsGridState = rememberLazyGridState()
    val tracksScrollState = rememberLazyListState()
    val resolvedAccent = activeAccentColor ?: palette.accentSecondary
    val columns = playlistsZoomColumns.coerceIn(1, 2)

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var addTrackTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var exportTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val pl = exportTargetPlaylist
        exportTargetPlaylist = null
        if (uri != null && pl != null) {
            onExportPlaylist(pl, uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Playlist importada"
                onImportPlaylist(raw, fallback)
            }
        }
    }

    val selectedPlaylist = playlists.find { it.id == selectedPlaylistId }

    if (selectedPlaylist != null) {
        var localTracks by remember(selectedPlaylist.id, selectedPlaylist.tracks) {
            mutableStateOf(selectedPlaylist.tracks)
        }
        val dragState = rememberLazyListDragReorderState(
            listState = tracksScrollState,
            itemKeyPrefix = "pl_track_",
            dataCount = { localTracks.size },
            onMove = { from, to ->
                if (from in localTracks.indices && to in localTracks.indices && from != to) {
                    val mutable = localTracks.toMutableList()
                    val moved = mutable.removeAt(from)
                    mutable.add(to, moved)
                    localTracks = mutable
                    haptics.tick()
                }
            },
            onDragStopped = {
                if (localTracks.map { it.id } != selectedPlaylist.tracks.map { it.id }) {
                    onReorderPlaylist(selectedPlaylist.id, localTracks.map { it.id })
                }
            }
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = { onSelectPlaylist(null) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = palette.textPrimary)
                    }
                    Text(
                        text = selectedPlaylist.name,
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(onClick = {
                        exportTargetPlaylist = selectedPlaylist
                        exportLauncher.launch("${selectedPlaylist.name}.json")
                    }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Exportar playlist", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { addTrackTargetPlaylist = selectedPlaylist }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Añadir canciones", tint = palette.textPrimary)
                    }
                    if (localTracks.isNotEmpty()) {
                        IconButton(onClick = {
                            onPlayPlaylist(selectedPlaylist.copy(tracks = localTracks), 0)
                        }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir playlist", tint = resolvedAccent)
                        }
                    }
                }
            }

            if (localTracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Esta playlist está vacía. Toca + para añadir canciones.",
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = tracksScrollState,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = localTracks,
                        key = { _, t -> "pl_track_${t.id}" },
                        contentType = { _, _ -> "playlist_track_row" }
                    ) { idx, track ->
                        val itemKey = "pl_track_${track.id}"
                        val isDragging = dragState.isDragging(itemKey)
                        val isCurrent = track.id == currentPlayingId
                        val dragScale by animateFloatAsState(
                            targetValue = if (isDragging && effects.effectiveAnimations) 1.035f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "pl_drag_scale"
                        )
                        val rowTint by animateColorAsState(
                            targetValue = when {
                                isDragging -> resolvedAccent.copy(alpha = 0.22f)
                                isCurrent -> resolvedAccent.copy(alpha = 0.14f)
                                else -> Color.Transparent
                            },
                            animationSpec = tween(durationMillis = effects.duration(300)),
                            label = "pl_row_tint"
                        )

                        LiquidGlassCard(
                            cornerRadius = 16.dp,
                            strong = isCurrent || isDragging,
                            tier = if (isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = {
                                if (dragState.draggingKey == null) {
                                    haptics.tick()
                                    onPlayPlaylist(selectedPlaylist.copy(tracks = localTracks), idx)
                                }
                            },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                                .zIndex(if (isDragging) 18f else 0f)
                                .graphicsLayer {
                                    translationY = dragState.currentDisplacementFor(itemKey)
                                    scaleX = dragScale
                                    scaleY = dragScale
                                }
                                .then(
                                    if (isCurrent || isDragging) {
                                        Modifier.border(
                                            BorderStroke(
                                                if (isDragging) 1.6.dp else 1.2.dp,
                                                resolvedAccent.copy(alpha = if (isDragging) 0.9f else 0.7f)
                                            ),
                                            RoundedCornerShape(16.dp)
                                        )
                                    } else Modifier
                                )
                                .pointerInput(dragState, itemKey) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragState.startDrag(itemKey)
                                            haptics.impact()
                                        },
                                        onDragEnd = { dragState.endDrag() },
                                        onDragCancel = { dragState.endDrag() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragState.onDragBy(dragAmount.y)
                                        }
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (rowTint != Color.Transparent) Modifier.background(rowTint) else Modifier)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .pointerInput(dragState, itemKey) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    dragState.startDrag(itemKey)
                                                    haptics.tick()
                                                },
                                                onDragEnd = { dragState.endDrag() },
                                                onDragCancel = { dragState.endDrag() },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragState.onDragBy(dragAmount.y)
                                                }
                                            )
                                        }
                                        .padding(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = "Arrastrar para reordenar",
                                        tint = if (isDragging) resolvedAccent else palette.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                ArtworkThumbnail(
                                    artUri = track.albumArtUri,
                                    title = track.title,
                                    modifier = Modifier.size(44.dp),
                                    cornerRadius = 10.dp,
                                    targetSizeDp = 44.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = if (isCurrent) resolvedAccent else palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        color = if (isCurrent) resolvedAccent.copy(alpha = 0.8f) else palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                if (isCurrent) {
                                    MiniEqualizerIndicator(
                                        isPlaying = isPlayingNow,
                                        accentColor = resolvedAccent,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                                if (idx > 0) {
                                    IconButton(
                                        onClick = {
                                            val ids = localTracks.map { it.id }.toMutableList()
                                            val item = ids.removeAt(idx)
                                            ids.add(idx - 1, item)
                                            onReorderPlaylist(selectedPlaylist.id, ids)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                                    }
                                }
                                if (idx < localTracks.lastIndex) {
                                    IconButton(
                                        onClick = {
                                            val ids = localTracks.map { it.id }.toMutableList()
                                            val item = ids.removeAt(idx)
                                            ids.add(idx + 1, item)
                                            onReorderPlaylist(selectedPlaylist.id, ids)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveTrackFromPlaylist(selectedPlaylist.id, track.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Quitar", tint = palette.danger, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        val featuredPlaylists = remember(playlists) { playlists.take(8) }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Playlists",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = {
                        importLauncher.launch(arrayOf("application/json", "audio/x-mpegurl", "text/plain", "*/*"))
                    }) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Importar playlist", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Crear playlist", tint = palette.textPrimary)
                    }
                }
            }

            if (playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(cornerRadius = 24.dp) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = "Aún no tienes playlists",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Crea una lista nueva con el botón + o importa un archivo .json / .m3u.",
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = playlistsGridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .lumaPinchToZoom(
                            enabled = effects.pinchZoomEnabled,
                            controller = pinchController,
                            sensitivity = effects.gestureSensitivity,
                            onZoomIn = {
                                if (columns > 1) {
                                    val anchor = playlistsGridState.firstVisibleItemIndex
                                    haptics.tick()
                                    onChangePlaylistsZoom(1)
                                    scope.launch { playlistsGridState.scrollToItem(anchor) }
                                }
                            },
                            onZoomOut = {
                                if (columns < 2) {
                                    val anchor = playlistsGridState.firstVisibleItemIndex
                                    haptics.tick()
                                    onChangePlaylistsZoom(2)
                                    scope.launch { playlistsGridState.scrollToItem(anchor) }
                                }
                            }
                        )
                ) {
                    if (featuredPlaylists.size > 1) {
                        item(
                            key = "playlists_coverflow_strip",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "playlists_featured_strip"
                        ) {
                            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                Text(
                                    text = "Listas destacadas",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                CoverFlowCarousel(
                                    items = featuredPlaylists,
                                    key = { _, p -> "pl_cf_${p.id}" },
                                    baseCardWidth = 152.dp,
                                    onItemClick = { _, playlist ->
                                        if (!pinchController.isClickSuppressed()) {
                                            onSelectPlaylist(playlist.id)
                                        }
                                    },
                                    contentType = "featured_playlist"
                                ) { _, playlist, isCentered, cardWidth, onCardClick ->
                                    val hasPlaying = playlist.tracks.any { it.id == currentPlayingId }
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
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(cardWidth - 20.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(palette.accentPrimary.copy(alpha = 0.22f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (playlist.tracks.isNotEmpty()) {
                                                    ArtworkThumbnail(
                                                        artUri = playlist.tracks.first().albumArtUri,
                                                        title = playlist.name,
                                                        modifier = Modifier.fillMaxSize(),
                                                        cornerRadius = 14.dp,
                                                        targetSizeDp = 150.dp
                                                    )
                                                } else {
                                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = resolvedAccent, modifier = Modifier.size(34.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = playlist.name,
                                                color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${playlist.tracks.size} canciones",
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
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist_card" }
                    ) { playlist ->
                        var menuOpen by remember { mutableStateOf(false) }
                        val hasPlaying = playlist.tracks.any { it.id == currentPlayingId }
                        LiquidGlassCard(
                            cornerRadius = 18.dp,
                            strong = hasPlaying,
                            tier = LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = {
                                if (!pinchController.isClickSuppressed()) {
                                    haptics.tick()
                                    onSelectPlaylist(playlist.id)
                                }
                            },
                            modifier = if (hasPlaying) {
                                Modifier.border(
                                    BorderStroke(1.4.dp, resolvedAccent.copy(alpha = 0.75f)),
                                    RoundedCornerShape(18.dp)
                                )
                            } else Modifier
                        ) {
                            if (columns == 2) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.accentPrimary.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (playlist.tracks.isNotEmpty()) {
                                            ArtworkThumbnail(
                                                artUri = playlist.tracks.first().albumArtUri,
                                                title = playlist.name,
                                                modifier = Modifier.fillMaxSize(),
                                                cornerRadius = 14.dp,
                                                targetSizeDp = 140.dp
                                            )
                                        } else {
                                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = resolvedAccent)
                                        }
                                        if (hasPlaying) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Black.copy(alpha = 0.65f))
                                                    .padding(horizontal = 5.dp, vertical = 3.dp)
                                            ) {
                                                MiniEqualizerIndicator(isPlaying = isPlayingNow, accentColor = resolvedAccent)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.name,
                                                color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${playlist.tracks.size} canciones",
                                                color = palette.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(
                                            onClick = { onPlayPlaylist(playlist, 0) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = resolvedAccent, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.accentPrimary.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (playlist.tracks.isNotEmpty()) {
                                            ArtworkThumbnail(
                                                artUri = playlist.tracks.first().albumArtUri,
                                                title = playlist.name,
                                                modifier = Modifier.fillMaxSize(),
                                                cornerRadius = 14.dp,
                                                targetSizeDp = 52.dp
                                            )
                                        } else {
                                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = resolvedAccent)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.name,
                                            color = if (hasPlaying) resolvedAccent else palette.textPrimary,
                                            fontSize = 16.sp,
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
                                    if (hasPlaying) {
                                        MiniEqualizerIndicator(
                                            isPlaying = isPlayingNow,
                                            accentColor = resolvedAccent,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                    IconButton(onClick = { onPlayPlaylist(playlist, 0) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = resolvedAccent)
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = palette.textSecondary)
                                        }
                                        if (menuOpen) {
                                            DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                    text = { Text("Renombrar") },
                                                    onClick = {
                                                        menuOpen = false
                                                        renameTarget = playlist
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                                    text = { Text("Exportar (.json)") },
                                                    onClick = {
                                                        menuOpen = false
                                                        exportTargetPlaylist = playlist
                                                        exportLauncher.launch("${playlist.name}.json")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                                    text = { Text("Eliminar") },
                                                    onClick = {
                                                        menuOpen = false
                                                        onDeletePlaylist(playlist.id)
                                                    }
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
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Nueva playlist",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Renombrar playlist",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenamePlaylist(target.id, newName)
                renameTarget = null
            }
        )
    }

    addTrackTargetPlaylist?.let { target ->
        val available = remember(allTracks, target.tracks) {
            val existingIds = target.tracks.map { it.id }.toSet()
            allTracks.filter { it.id !in existingIds }
        }
        AlertDialog(
            onDismissRequest = { addTrackTargetPlaylist = null },
            title = { Text("Añadir a ${target.name}") },
            text = {
                if (available.isEmpty()) {
                    Text("Todas las canciones de tu biblioteca ya están en esta playlist.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(
                            items = available,
                            key = { it.id },
                            contentType = { "available_track_row" }
                        ) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAddTrackToPlaylist(target.id, track.id) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, fontSize = 12.sp, color = Color.Gray, maxLines = 1)
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Añadir")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addTrackTargetPlaylist = null }) { Text("Listo") }
            }
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Nombre de la playlist") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
