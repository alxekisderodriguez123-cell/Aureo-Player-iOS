package com.xanderai.lumaplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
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
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.xanderai.lumaplayer.data.model.applyCustomOrder
import com.xanderai.lumaplayer.data.repository.MediaShareHelper
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.DragPositionBadge
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MiniEqualizerIndicator
import com.xanderai.lumaplayer.ui.components.PinchZoomOverlayBadge
import com.xanderai.lumaplayer.ui.components.lumaPinchToZoom
import com.xanderai.lumaplayer.ui.components.pinchZoomSurfaceTransform
import com.xanderai.lumaplayer.ui.components.rememberLazyGridDragReorderState
import com.xanderai.lumaplayer.ui.components.rememberLazyListDragReorderState
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberPinchZoomController
import com.xanderai.lumaplayer.ui.components.rememberVerticalStackFocusIndex
import com.xanderai.lumaplayer.ui.components.rememberVerticalWheelCenteredIndex
import com.xanderai.lumaplayer.ui.components.verticalStack3DEffect
import com.xanderai.lumaplayer.ui.components.verticalStackOverlapSpacing
import com.xanderai.lumaplayer.ui.components.verticalStackZIndex
import com.xanderai.lumaplayer.ui.components.verticalWheel3DEffect
import com.xanderai.lumaplayer.ui.components.verticalWheelZIndex
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.delay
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
    customOrders: Map<String, List<String>> = emptyMap(),
    onSaveCustomOrder: (String, List<String>) -> Unit = { _, _ -> },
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
    val playlistsWheelState = rememberLazyListState()
    val tracksScrollState = rememberLazyListState()
    val resolvedAccent = activeAccentColor ?: palette.accentSecondary
    val columns = playlistsZoomColumns.coerceIn(1, 2)

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var addTrackTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var exportTargetPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var zoomFeedbackLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(zoomFeedbackLabel, pinchController.isPinching) {
        if (zoomFeedbackLabel != null && !pinchController.isPinching) {
            delay(850L)
            zoomFeedbackLabel = null
        }
    }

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

    val orderedPlaylists = remember(playlists, customOrders["playlists"]) {
        applyCustomOrder(playlists, customOrders["playlists"]) { it.id.toString() }
    }
    var draggablePlaylists by remember(orderedPlaylists) { mutableStateOf(orderedPlaylists) }
    val selectedPlaylist = orderedPlaylists.find { it.id == selectedPlaylistId }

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
                val useVerticalStack = effects.effectiveVerticalStack && dragState.draggingKey == null
                val useVerticalWheel = !effects.effectiveVerticalStack && effects.effectiveVerticalWheel && dragState.draggingKey == null
                val snapFling = rememberSnapFlingBehavior(lazyListState = tracksScrollState)
                val stackFocusedIndex by rememberVerticalStackFocusIndex(tracksScrollState, useVerticalStack)
                val wheelCenteredIndex by rememberVerticalWheelCenteredIndex(tracksScrollState, useVerticalWheel)

                val trackStackHeight = 162.dp
                val tracksSpacing by animateDpAsState(
                    targetValue = if (effects.effectiveVerticalStack) {
                        verticalStackOverlapSpacing(trackStackHeight, effects.verticalStackOverlap)
                    } else 8.dp,
                    animationSpec = tween(effects.verticalStackDuration(220)),
                    label = "pl_tracks_stack_spacing"
                )

                LazyColumn(
                    state = tracksScrollState,
                    flingBehavior = if (useVerticalWheel) snapFling else ScrollableDefaults.flingBehavior(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = if (effects.effectiveVerticalStack) 18.dp else 4.dp,
                        bottom = 158.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tracksSpacing)
                ) {
                    itemsIndexed(
                        items = localTracks,
                        key = { _, t -> "pl_track_${t.id}" },
                        contentType = { _, _ -> if (effects.effectiveVerticalStack) "playlist_track_stack_card" else "playlist_track_row" }
                    ) { idx, track ->
                        val itemKey = "pl_track_${track.id}"
                        val isDragging = dragState.isDragging(itemKey)
                        val isCurrent = track.id == currentPlayingId
                        val isStackFocused = useVerticalStack && idx == stackFocusedIndex
                        val isWheelCentered = useVerticalWheel && idx == wheelCenteredIndex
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
                            cornerRadius = if (effects.effectiveVerticalStack) 22.dp else 16.dp,
                            strong = isCurrent || isDragging || isWheelCentered || isStackFocused,
                            tier = if (isDragging || isWheelCentered || isStackFocused) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            enableBackdropBlur = false,
                            onClick = {
                                if (dragState.draggingKey == null) {
                                    haptics.tick()
                                    onPlayPlaylist(selectedPlaylist.copy(tracks = localTracks), idx)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (effects.effectiveVerticalStack) Modifier.height(trackStackHeight) else Modifier)
                                .then(if (isDragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                                .zIndex(
                                    if (effects.effectiveVerticalStack) {
                                        verticalStackZIndex(idx, stackFocusedIndex, useVerticalStack, isDragging)
                                    } else {
                                        verticalWheelZIndex(idx, wheelCenteredIndex, useVerticalWheel, isDragging)
                                    }
                                )
                                .then(
                                    if (effects.effectiveVerticalStack) {
                                        Modifier.verticalStack3DEffect(
                                            listState = tracksScrollState,
                                            itemIndex = idx,
                                            enabled = useVerticalStack,
                                            isDragging = isDragging,
                                            overlapFraction = effects.verticalStackOverlap
                                        )
                                    } else {
                                        Modifier.verticalWheel3DEffect(
                                            listState = tracksScrollState,
                                            itemIndex = idx,
                                            enabled = useVerticalWheel,
                                            isDragging = isDragging,
                                            itemSpacingDp = 8.dp
                                        )
                                    }
                                )
                                .graphicsLayer {
                                    translationY += dragState.currentDisplacementFor(itemKey)
                                    scaleX *= dragScale
                                    scaleY *= dragScale
                                }
                                .then(
                                    if (isCurrent || isDragging) {
                                        Modifier.border(
                                            BorderStroke(
                                                if (isDragging) 1.6.dp else 1.2.dp,
                                                resolvedAccent.copy(alpha = if (isDragging) 0.9f else 0.7f)
                                            ),
                                            RoundedCornerShape(if (effects.effectiveVerticalStack) 22.dp else 16.dp)
                                        )
                                    } else Modifier
                                )
                                .pointerInput(dragState, itemKey) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragState.startDrag(itemKey, idx)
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
                            if (effects.effectiveVerticalStack) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    ArtworkThumbnail(
                                        artUri = track.albumArtUri,
                                        title = track.title,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 22.dp,
                                        targetSizeDp = 220.dp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Black.copy(alpha = 0.25f),
                                                        Color.Black.copy(alpha = 0.14f),
                                                        Color.Black.copy(alpha = 0.82f)
                                                    )
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Black.copy(alpha = 0.42f))
                                                    .pointerInput(dragState, itemKey) {
                                                        detectDragGestures(
                                                            onDragStart = {
                                                                dragState.startDrag(itemKey, idx)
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
                                                    .padding(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DragHandle,
                                                    contentDescription = "Arrastrar para reordenar",
                                                    tint = if (isDragging) resolvedAccent else Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (isDragging) {
                                                DragPositionBadge(
                                                    positionOneBased = idx + 1,
                                                    accentColor = resolvedAccent
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (idx > 0) {
                                                IconButton(
                                                    onClick = {
                                                        val ids = localTracks.map { it.id }.toMutableList()
                                                        val item = ids.removeAt(idx)
                                                        ids.add(idx - 1, item)
                                                        onReorderPlaylist(selectedPlaylist.id, ids)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", tint = Color.White, modifier = Modifier.size(16.dp))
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
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", tint = Color.White, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.tick()
                                                    MediaShareHelper.shareAudioTrack(context, track)
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Rounded.Share, contentDescription = "Compartir canción", tint = Color.White, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(
                                                onClick = { onRemoveTrackFromPlaylist(selectedPlaylist.id, track.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Quitar", tint = palette.danger, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = if (isCurrent) resolvedAccent else Color.White,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = track.artist,
                                                color = Color.White.copy(alpha = 0.84f),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isCurrent) {
                                            MiniEqualizerIndicator(
                                                isPlaying = isPlayingNow,
                                                accentColor = resolvedAccent
                                            )
                                        }
                                    }
                                }
                            } else {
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
                                                        dragState.startDrag(itemKey, idx)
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
                                    if (isDragging) {
                                        DragPositionBadge(
                                            positionOneBased = idx + 1,
                                            accentColor = resolvedAccent,
                                            modifier = Modifier.padding(end = 4.dp)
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
                                        onClick = {
                                            haptics.tick()
                                            MediaShareHelper.shareAudioTrack(context, track)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Compartir canción", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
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
        }
    } else {
        val featuredPlaylists = remember(draggablePlaylists) { draggablePlaylists.take(8) }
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

            Box(modifier = Modifier.weight(1f)) {
                if (draggablePlaylists.isEmpty()) {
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
                } else if (effects.effectiveVerticalStack || effects.effectiveVerticalWheel) {
                    val plWheelDragState = rememberLazyListDragReorderState(
                        listState = playlistsWheelState,
                        itemKeyPrefix = "pl_wheel_",
                        dataCount = { draggablePlaylists.size },
                        onMove = { from, to ->
                            if (from in draggablePlaylists.indices && to in draggablePlaylists.indices && from != to) {
                                val mutable = draggablePlaylists.toMutableList()
                                val moved = mutable.removeAt(from)
                                mutable.add(to, moved)
                                draggablePlaylists = mutable
                                haptics.tick()
                            }
                        },
                        onDragStopped = {
                            onSaveCustomOrder("playlists", draggablePlaylists.map { it.id.toString() })
                        }
                    )
                    val useVerticalStack = effects.effectiveVerticalStack
                    val stackActive = useVerticalStack && plWheelDragState.draggingKey == null
                    val wheelActive = !useVerticalStack && effects.effectiveVerticalWheel && plWheelDragState.draggingKey == null
                    val stackFocused by rememberVerticalStackFocusIndex(playlistsWheelState, stackActive)
                    val wheelCentered by rememberVerticalWheelCenteredIndex(playlistsWheelState, wheelActive)
                    val snapFling = rememberSnapFlingBehavior(lazyListState = playlistsWheelState)

                    val targetStackHeight = if (columns == 1) 188.dp else 156.dp
                    val stackCardHeight by animateDpAsState(
                        targetValue = targetStackHeight,
                        animationSpec = tween(effects.verticalStackDuration(240)),
                        label = "pl_stack_height"
                    )
                    val playlistsSpacing by animateDpAsState(
                        targetValue = if (useVerticalStack) {
                            verticalStackOverlapSpacing(targetStackHeight, effects.verticalStackOverlap)
                        } else 10.dp,
                        animationSpec = tween(effects.verticalStackDuration(220)),
                        label = "pl_stack_spacing"
                    )

                    LazyColumn(
                        state = playlistsWheelState,
                        flingBehavior = if (wheelActive) snapFling else ScrollableDefaults.flingBehavior(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = if (useVerticalStack) 18.dp else 6.dp,
                            bottom = 158.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(playlistsSpacing),
                        modifier = Modifier
                            .fillMaxSize()
                            .pinchZoomSurfaceTransform(pinchController, effects.pinchZoomEnabled)
                            .lumaPinchToZoom(
                                enabled = effects.pinchZoomEnabled,
                                controller = pinchController,
                                sensitivity = effects.gestureSensitivity,
                                onZoomIn = {
                                    if (columns > 1) {
                                        onChangePlaylistsZoom(1)
                                        haptics.tick()
                                        zoomFeedbackLabel = "Vista amplia"
                                    }
                                },
                                onZoomOut = {
                                    if (columns < 2) {
                                        onChangePlaylistsZoom(2)
                                        haptics.tick()
                                        zoomFeedbackLabel = "Vista compacta"
                                    }
                                }
                            )
                    ) {
                        itemsIndexed(
                            items = draggablePlaylists,
                            key = { _, p -> "pl_wheel_${p.id}" },
                            contentType = { _, _ -> if (useVerticalStack) "playlist_stack_card" else "playlist_wheel_card" }
                        ) { idx, playlist ->
                            val itemKey = "pl_wheel_${playlist.id}"
                            var menuOpen by remember { mutableStateOf(false) }
                            val isDragging = plWheelDragState.isDragging(itemKey)
                            val isStackFocused = stackActive && idx == stackFocused
                            val isWheelCentered = wheelActive && idx == wheelCentered
                            val hasPlaying = playlist.tracks.any { it.id == currentPlayingId }
                            val dragScale by animateFloatAsState(
                                targetValue = if (isDragging && effects.effectiveAnimations) 1.035f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "pl_wheel_drag"
                            )
                            val thumbSize by animateDpAsState(
                                targetValue = if (columns == 1) 58.dp else 48.dp,
                                animationSpec = tween(effects.duration(220)),
                                label = "pl_wheel_thumb"
                            )

                            LiquidGlassCard(
                                cornerRadius = if (useVerticalStack) 24.dp else 18.dp,
                                strong = hasPlaying || isWheelCentered || isStackFocused || isDragging,
                                tier = if (isWheelCentered || isStackFocused || isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                enableBackdropBlur = false,
                                onClick = {
                                    if (!pinchController.isClickSuppressed() && plWheelDragState.draggingKey == null) {
                                        haptics.tick()
                                        onSelectPlaylist(playlist.id)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (useVerticalStack) Modifier.height(stackCardHeight) else Modifier)
                                    .then(
                                        if (isDragging) Modifier
                                        else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    )
                                    .zIndex(
                                        if (useVerticalStack) {
                                            verticalStackZIndex(idx, stackFocused, stackActive, isDragging)
                                        } else {
                                            verticalWheelZIndex(idx, wheelCentered, wheelActive, isDragging)
                                        }
                                    )
                                    .then(
                                        if (useVerticalStack) {
                                            Modifier.verticalStack3DEffect(
                                                listState = playlistsWheelState,
                                                itemIndex = idx,
                                                enabled = stackActive,
                                                isDragging = isDragging,
                                                overlapFraction = effects.verticalStackOverlap
                                            )
                                        } else {
                                            Modifier.verticalWheel3DEffect(
                                                listState = playlistsWheelState,
                                                itemIndex = idx,
                                                enabled = wheelActive,
                                                isDragging = isDragging,
                                                itemSpacingDp = 10.dp
                                            )
                                        }
                                    )
                                    .graphicsLayer {
                                        translationY += plWheelDragState.currentDisplacementFor(itemKey)
                                        scaleX *= dragScale
                                        scaleY *= dragScale
                                    }
                                    .then(
                                        if (hasPlaying || isDragging) {
                                            Modifier.border(
                                                BorderStroke(
                                                    if (isDragging) 1.6.dp else 1.4.dp,
                                                    resolvedAccent.copy(alpha = if (isDragging) 0.9f else 0.75f)
                                                ),
                                                RoundedCornerShape(if (useVerticalStack) 24.dp else 18.dp)
                                            )
                                        } else Modifier
                                    )
                                    .pointerInput(plWheelDragState, itemKey) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                plWheelDragState.startDrag(itemKey, idx)
                                                haptics.impact()
                                            },
                                            onDragEnd = { plWheelDragState.endDrag() },
                                            onDragCancel = { plWheelDragState.endDrag() },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                plWheelDragState.onDragBy(dragAmount.y)
                                            }
                                        )
                                    }
                            ) {
                                if (useVerticalStack) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (playlist.tracks.isNotEmpty()) {
                                            ArtworkThumbnail(
                                                artUri = playlist.tracks.first().albumArtUri,
                                                title = playlist.name,
                                                modifier = Modifier.fillMaxSize(),
                                                cornerRadius = 24.dp,
                                                targetSizeDp = 240.dp
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(palette.accentPrimary.copy(alpha = 0.25f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.QueueMusic,
                                                    contentDescription = null,
                                                    tint = resolvedAccent,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Black.copy(alpha = 0.22f),
                                                            Color.Black.copy(alpha = 0.14f),
                                                            Color.Black.copy(alpha = 0.80f)
                                                        )
                                                    )
                                                )
                                        )
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isDragging) {
                                                DragPositionBadge(
                                                    positionOneBased = idx + 1,
                                                    accentColor = resolvedAccent
                                                )
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color.Black.copy(alpha = 0.45f))
                                                        .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "${playlist.tracks.size} canciones",
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onPlayPlaylist(playlist, 0) },
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.Black.copy(alpha = 0.42f))
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = resolvedAccent, modifier = Modifier.size(18.dp))
                                                }
                                                Box {
                                                    IconButton(
                                                        onClick = { menuOpen = true },
                                                        modifier = Modifier
                                                            .size(32.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color.Black.copy(alpha = 0.42f))
                                                    ) {
                                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = Color.White, modifier = Modifier.size(17.dp))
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
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = playlist.name,
                                                color = if (hasPlaying) resolvedAccent else Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (hasPlaying) {
                                                MiniEqualizerIndicator(
                                                    isPlaying = isPlayingNow,
                                                    accentColor = resolvedAccent
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    PlaylistListRowContent(
                                        playlist = playlist,
                                        thumbSize = thumbSize,
                                        hasPlaying = hasPlaying,
                                        isPlayingNow = isPlayingNow,
                                        resolvedAccent = resolvedAccent,
                                        dragPosition = if (isDragging) idx + 1 else null,
                                        menuOpen = menuOpen,
                                        onToggleMenu = { menuOpen = it },
                                        onPlay = { onPlayPlaylist(playlist, 0) },
                                        onRename = { renameTarget = playlist },
                                        onExport = {
                                            exportTargetPlaylist = playlist
                                            exportLauncher.launch("${playlist.name}.json")
                                        },
                                        onDelete = { onDeletePlaylist(playlist.id) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val showFeaturedStrip = featuredPlaylists.size > 1 && effects.effectiveCoverFlow
                    val headerCount = if (showFeaturedStrip) 1 else 0
                    val gridDragState = rememberLazyGridDragReorderState(
                        gridState = playlistsGridState,
                        itemKeyPrefix = "pl_grid_",
                        headerCount = { headerCount },
                        dataCount = { draggablePlaylists.size },
                        onMove = { from, to ->
                            if (from in draggablePlaylists.indices && to in draggablePlaylists.indices && from != to) {
                                val mutable = draggablePlaylists.toMutableList()
                                val moved = mutable.removeAt(from)
                                mutable.add(to, moved)
                                draggablePlaylists = mutable
                                haptics.tick()
                            }
                        },
                        onDragStopped = {
                            onSaveCustomOrder("playlists", draggablePlaylists.map { it.id.toString() })
                        }
                    )

                    LazyVerticalGrid(
                        state = playlistsGridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .pinchZoomSurfaceTransform(pinchController, effects.pinchZoomEnabled)
                            .lumaPinchToZoom(
                                enabled = effects.pinchZoomEnabled,
                                controller = pinchController,
                                sensitivity = effects.gestureSensitivity,
                                onZoomIn = {
                                    if (columns > 1) {
                                        val anchor = playlistsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangePlaylistsZoom(1)
                                        zoomFeedbackLabel = "1 columna"
                                        scope.launch { playlistsGridState.scrollToItem(anchor) }
                                    }
                                },
                                onZoomOut = {
                                    if (columns < 2) {
                                        val anchor = playlistsGridState.firstVisibleItemIndex
                                        haptics.tick()
                                        onChangePlaylistsZoom(2)
                                        zoomFeedbackLabel = "2 columnas"
                                        scope.launch { playlistsGridState.scrollToItem(anchor) }
                                    }
                                }
                            )
                    ) {
                        if (showFeaturedStrip) {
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

                        gridItemsIndexed(
                            items = draggablePlaylists,
                            key = { _, it -> "pl_grid_${it.id}" },
                            contentType = { _, _ -> "playlist_card" }
                        ) { idx, playlist ->
                            val itemKey = "pl_grid_${playlist.id}"
                            var menuOpen by remember { mutableStateOf(false) }
                            val isDragging = gridDragState.isDragging(itemKey)
                            val hasPlaying = playlist.tracks.any { it.id == currentPlayingId }
                            val dragScale by animateFloatAsState(
                                targetValue = if (isDragging && effects.effectiveAnimations) 1.045f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "pl_grid_drag"
                            )

                            LiquidGlassCard(
                                cornerRadius = 18.dp,
                                strong = hasPlaying || isDragging,
                                tier = if (isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                enableBackdropBlur = false,
                                onClick = {
                                    if (!pinchController.isClickSuppressed() && gridDragState.draggingKey == null) {
                                        haptics.tick()
                                        onSelectPlaylist(playlist.id)
                                    }
                                },
                                modifier = Modifier
                                    .then(
                                        if (isDragging) Modifier
                                        else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    )
                                    .zIndex(if (isDragging) 18f else 0f)
                                    .graphicsLayer {
                                        translationX = gridDragState.currentDisplacementXFor(itemKey)
                                        translationY = gridDragState.currentDisplacementYFor(itemKey)
                                        scaleX = dragScale
                                        scaleY = dragScale
                                    }
                                    .then(
                                        if (hasPlaying || isDragging) {
                                            Modifier.border(
                                                BorderStroke(
                                                    if (isDragging) 1.6.dp else 1.4.dp,
                                                    resolvedAccent.copy(alpha = if (isDragging) 0.9f else 0.75f)
                                                ),
                                                RoundedCornerShape(18.dp)
                                            )
                                        } else Modifier
                                    )
                                    .pointerInput(gridDragState, itemKey) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                gridDragState.startDrag(itemKey, idx)
                                                haptics.impact()
                                            },
                                            onDragEnd = { gridDragState.endDrag() },
                                            onDragCancel = { gridDragState.endDrag() },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                gridDragState.onDragBy(dragAmount.x, dragAmount.y)
                                            }
                                        )
                                    }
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
                                            if (isDragging) {
                                                DragPositionBadge(
                                                    positionOneBased = idx + 1,
                                                    accentColor = resolvedAccent,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(6.dp)
                                                )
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
                                    PlaylistListRowContent(
                                        playlist = playlist,
                                        thumbSize = 52.dp,
                                        hasPlaying = hasPlaying,
                                        isPlayingNow = isPlayingNow,
                                        resolvedAccent = resolvedAccent,
                                        dragPosition = if (isDragging) idx + 1 else null,
                                        menuOpen = menuOpen,
                                        onToggleMenu = { menuOpen = it },
                                        onPlay = { onPlayPlaylist(playlist, 0) },
                                        onRename = { renameTarget = playlist },
                                        onExport = {
                                            exportTargetPlaylist = playlist
                                            exportLauncher.launch("${playlist.name}.json")
                                        },
                                        onDelete = { onDeletePlaylist(playlist.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                PinchZoomOverlayBadge(
                    label = zoomFeedbackLabel,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                )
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
private fun PlaylistListRowContent(
    playlist: Playlist,
    thumbSize: androidx.compose.ui.unit.Dp,
    hasPlaying: Boolean,
    isPlayingNow: Boolean,
    resolvedAccent: Color,
    dragPosition: Int?,
    menuOpen: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalLumaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(thumbSize)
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
                    targetSizeDp = thumbSize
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
        if (dragPosition != null) {
            DragPositionBadge(
                positionOneBased = dragPosition,
                accentColor = resolvedAccent,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        if (hasPlaying) {
            MiniEqualizerIndicator(
                isPlaying = isPlayingNow,
                accentColor = resolvedAccent,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = resolvedAccent)
        }
        Box {
            IconButton(onClick = { onToggleMenu(true) }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones", tint = palette.textSecondary)
            }
            if (menuOpen) {
                DropdownMenu(expanded = true, onDismissRequest = { onToggleMenu(false) }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        text = { Text("Renombrar") },
                        onClick = {
                            onToggleMenu(false)
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Download, null) },
                        text = { Text("Exportar (.json)") },
                        onClick = {
                            onToggleMenu(false)
                            onExport()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        text = { Text("Eliminar") },
                        onClick = {
                            onToggleMenu(false)
                            onDelete()
                        }
                    )
                }
            }
        }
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
