package com.xanderai.lumaplayer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.DragPositionBadge
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MiniEqualizerIndicator
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLazyListDragReorderState
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberVerticalWheelCenteredIndex
import com.xanderai.lumaplayer.ui.components.verticalWheel3DEffect
import com.xanderai.lumaplayer.ui.components.verticalWheelZIndex
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun QueueScreen(
    playbackState: PlaybackUiState,
    activeAccentColor: Color? = null,
    onBack: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onSaveQueueAsPlaylist: (String) -> Unit = {}
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val resolvedAccent = activeAccentColor ?: palette.accentSecondary

    var highlightedIndex by remember { mutableIntStateOf(-1) }
    var showSaveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(highlightedIndex) {
        if (highlightedIndex >= 0) {
            delay(550L)
            highlightedIndex = -1
        }
    }

    // Keep current playing song visible upon entering Queue
    LaunchedEffect(playbackState.currentQueueIndex) {
        val idx = playbackState.currentQueueIndex
        if (idx in playbackState.queue.indices) {
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == idx }
            if (!visible) {
                listState.animateScrollToItem(idx)
            }
        }
    }

    val keyedQueue = remember(playbackState.queue) {
        val seen = HashMap<Long, Int>()
        playbackState.queue.map { item ->
            val occ = seen[item.mediaId] ?: 0
            seen[item.mediaId] = occ + 1
            "q_${item.mediaId}_$occ" to item
        }
    }

    val dragState = rememberLazyListDragReorderState(
        listState = listState,
        itemKeyPrefix = "q_",
        dataCount = { keyedQueue.size },
        onMove = { from, to ->
            if (from in keyedQueue.indices && to in keyedQueue.indices && from != to) {
                haptics.tick()
                onMoveItem(from, to)
            }
        }
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(onBack) {
                    var totalDragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDragY = 0f },
                        onDragCancel = { totalDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            totalDragY += dragAmount
                            if (totalDragY > 110f) {
                                totalDragY = 0f
                                haptics.tick()
                                onBack()
                            }
                        }
                    )
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = {
                    haptics.tick()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = palette.textPrimary)
                }
                Text(
                    text = "Cola (${playbackState.queue.size})",
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playbackState.currentQueueIndex in playbackState.queue.indices) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            highlightedIndex = playbackState.currentQueueIndex
                            scope.launch {
                                listState.animateScrollToItem(playbackState.currentQueueIndex)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = "Ir a la pista actual",
                            tint = resolvedAccent
                        )
                    }
                }
                if (playbackState.queue.isNotEmpty()) {
                    IconButton(onClick = {
                        haptics.tick()
                        showSaveDialog = true
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Guardar cola como playlist",
                            tint = palette.textPrimary
                        )
                    }
                    IconButton(onClick = {
                        haptics.impact()
                        onClearQueue()
                    }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Vaciar cola", tint = palette.danger)
                    }
                }
            }
        }

        // Now Playing Summary Banner vs Upcoming distinction
        val nowItem = playbackState.queue.getOrNull(playbackState.currentQueueIndex)
        if (nowItem != null) {
            val remaining = (playbackState.queue.size - playbackState.currentQueueIndex - 1).coerceAtLeast(0)
            LiquidGlassCard(
                cornerRadius = 18.dp,
                strong = true,
                tier = LumaGlassTier.ROW,
                enableBackdropBlur = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 10.dp)
                    .border(BorderStroke(1.2.dp, resolvedAccent.copy(alpha = 0.65f)), RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(resolvedAccent.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        artUri = nowItem.artUri,
                        title = nowItem.title,
                        modifier = Modifier.size(40.dp),
                        cornerRadius = 10.dp,
                        targetSizeDp = 40.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reproduciendo ahora · $remaining a continuación",
                            color = resolvedAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${nowItem.title} — ${nowItem.subtitle}",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MiniEqualizerIndicator(
                        isPlaying = playbackState.isPlaying,
                        accentColor = resolvedAccent
                    )
                }
            }
        }

        if (keyedQueue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("La cola está vacía. Reproduce una canción o playlist.", color = palette.textSecondary)
            }
        } else {
            val useVerticalWheel = effects.effectiveVerticalWheel && dragState.draggingKey == null
            val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
            val wheelCenteredIndex by rememberVerticalWheelCenteredIndex(listState, useVerticalWheel)

            LazyColumn(
                state = listState,
                flingBehavior = if (useVerticalWheel) snapFling else ScrollableDefaults.flingBehavior(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = keyedQueue,
                    key = { _, pair -> pair.first },
                    contentType = { _, _ -> "queue_row" }
                ) { idx, (itemKey, item) ->
                    val isCurrent = idx == playbackState.currentQueueIndex
                    val isUpcoming = idx > playbackState.currentQueueIndex
                    val isDragging = dragState.isDragging(itemKey)
                    val isHighlighted = highlightedIndex == idx
                    val isWheelCentered = useVerticalWheel && idx == wheelCenteredIndex

                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragging && effects.effectiveAnimations) 1.035f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "queue_drag_scale"
                    )
                    val highlightOverlay by animateColorAsState(
                        targetValue = when {
                            isDragging -> resolvedAccent.copy(alpha = 0.24f)
                            isHighlighted -> resolvedAccent.copy(alpha = 0.24f)
                            isCurrent -> resolvedAccent.copy(alpha = 0.14f)
                            else -> Color.Transparent
                        },
                        animationSpec = tween(durationMillis = effects.duration(300)),
                        label = "queue_row_highlight"
                    )

                    LiquidGlassCard(
                        cornerRadius = 16.dp,
                        strong = isCurrent || isDragging || isWheelCentered,
                        tier = if (isDragging || isWheelCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                        enableBackdropBlur = false,
                        onClick = {
                            if (dragState.draggingKey == null) {
                                haptics.tick()
                                highlightedIndex = idx
                                onJumpToIndex(idx)
                            }
                        },
                        modifier = Modifier
                            .then(if (isDragging) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                            .zIndex(verticalWheelZIndex(idx, wheelCenteredIndex, useVerticalWheel, isDragging))
                            .verticalWheel3DEffect(
                                listState = listState,
                                itemIndex = idx,
                                enabled = useVerticalWheel,
                                isDragging = isDragging,
                                itemSpacingDp = 8.dp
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
                                            resolvedAccent.copy(alpha = if (isDragging) 0.9f else 0.72f)
                                        ),
                                        RoundedCornerShape(16.dp)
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (highlightOverlay != Color.Transparent) Modifier.background(highlightOverlay) else Modifier)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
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
                                    .padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Arrastrar para reordenar",
                                    tint = if (isDragging) resolvedAccent else palette.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            ArtworkThumbnail(
                                artUri = item.artUri,
                                title = item.title,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 10.dp,
                                targetSizeDp = 44.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = if (isCurrent) resolvedAccent else palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        isCurrent -> "Sonando · ${item.subtitle} · ${formatDuration(item.durationMs)}"
                                        isUpcoming -> "Siguiente · ${item.subtitle} · ${formatDuration(item.durationMs)}"
                                        else -> "${item.subtitle} · ${formatDuration(item.durationMs)}"
                                    },
                                    color = if (isCurrent) resolvedAccent.copy(alpha = 0.85f) else palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                                    isPlaying = playbackState.isPlaying,
                                    accentColor = resolvedAccent,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }
                            if (idx > 0) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onMoveItem(idx, idx - 1)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                            if (idx < keyedQueue.lastIndex) {
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onMoveItem(idx, idx + 1)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onRemoveItem(idx)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar de cola", tint = palette.textMuted, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var playlistName by remember { mutableStateOf("Mi cola") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Guardar cola como playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Se guardarán las pistas de audio presentes en la cola actual.",
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        singleLine = true,
                        label = { Text("Nombre de la playlist") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (playlistName.isNotBlank()) {
                            haptics.impact()
                            onSaveQueueAsPlaylist(playlistName.trim())
                            showSaveDialog = false
                        }
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
