package com.xanderai.lumaplayer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun QueueScreen(
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearQueue: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var draggingIndex by remember { mutableIntStateOf(-1) }
    var highlightedIndex by remember { mutableIntStateOf(-1) }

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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                            tint = palette.accentSecondary
                        )
                    }
                }
                if (playbackState.queue.isNotEmpty()) {
                    IconButton(onClick = {
                        haptics.impact()
                        onClearQueue()
                    }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Vaciar cola", tint = palette.danger)
                    }
                }
            }
        }

        if (playbackState.queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("La cola está vacía. Reproduce una canción o playlist.", color = palette.textSecondary)
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = playbackState.queue,
                    key = { idx, item -> "${item.mediaId}_$idx" },
                    contentType = { _, _ -> "queue_row" }
                ) { idx, item ->
                    val isCurrent = idx == playbackState.currentQueueIndex
                    val isDragging = draggingIndex == idx
                    val isHighlighted = highlightedIndex == idx
                    var dragAccum by remember { mutableFloatStateOf(0f) }

                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragging && effects.effectiveAnimations) 1.03f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "queue_drag_scale"
                    )
                    val highlightOverlay by animateColorAsState(
                        targetValue = when {
                            isDragging -> palette.accentPrimary.copy(alpha = 0.22f)
                            isHighlighted -> palette.accentSecondary.copy(alpha = 0.24f)
                            isCurrent -> palette.accentPrimary.copy(alpha = 0.14f)
                            else -> Color.Transparent
                        },
                        animationSpec = tween(durationMillis = effects.duration(300)),
                        label = "queue_row_highlight"
                    )

                    LiquidGlassCard(
                        cornerRadius = 16.dp,
                        strong = isCurrent || isDragging,
                        tier = if (isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                        onClick = {
                            haptics.tick()
                            highlightedIndex = idx
                            onJumpToIndex(idx)
                        },
                        modifier = Modifier
                            .animateItem()
                            .graphicsLayer {
                                scaleX = dragScale
                                scaleY = dragScale
                            }
                            .pointerInput(idx, playbackState.queue.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragAccum = 0f
                                        draggingIndex = idx
                                        haptics.impact()
                                    },
                                    onDragEnd = { draggingIndex = -1 },
                                    onDragCancel = { draggingIndex = -1 },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccum += dragAmount.y
                                        val threshold = 72f
                                        if (dragAccum > threshold && idx < playbackState.queue.lastIndex) {
                                            haptics.tick()
                                            onMoveItem(idx, idx + 1)
                                            draggingIndex = idx + 1
                                            dragAccum = 0f
                                        } else if (dragAccum < -threshold && idx > 0) {
                                            haptics.tick()
                                            onMoveItem(idx, idx - 1)
                                            draggingIndex = idx - 1
                                            dragAccum = 0f
                                        }
                                    }
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(highlightOverlay)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .pointerInput(idx, playbackState.queue.size) {
                                        detectDragGestures(
                                            onDragStart = {
                                                dragAccum = 0f
                                                draggingIndex = idx
                                                haptics.tick()
                                            },
                                            onDragEnd = { draggingIndex = -1 },
                                            onDragCancel = { draggingIndex = -1 },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragAccum += dragAmount.y
                                                val threshold = 68f
                                                if (dragAccum > threshold && idx < playbackState.queue.lastIndex) {
                                                    haptics.tick()
                                                    onMoveItem(idx, idx + 1)
                                                    draggingIndex = idx + 1
                                                    dragAccum = 0f
                                                } else if (dragAccum < -threshold && idx > 0) {
                                                    haptics.tick()
                                                    onMoveItem(idx, idx - 1)
                                                    draggingIndex = idx - 1
                                                    dragAccum = 0f
                                                }
                                            }
                                        )
                                    }
                                    .padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Arrastrar para reordenar",
                                    tint = if (isDragging) palette.accentSecondary else palette.textMuted,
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
                                    color = if (isCurrent) palette.accentSecondary else palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isCurrent) {
                                        "Sonando · ${item.subtitle} · ${formatDuration(item.durationMs)}"
                                    } else {
                                        "${item.subtitle} · ${formatDuration(item.durationMs)}"
                                    },
                                    color = if (isCurrent) palette.accentSecondary.copy(alpha = 0.85f) else palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (idx > 0) {
                                IconButton(onClick = {
                                    haptics.tick()
                                    onMoveItem(idx, idx - 1)
                                }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < playbackState.queue.lastIndex) {
                                IconButton(onClick = {
                                    haptics.tick()
                                    onMoveItem(idx, idx + 1)
                                }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = {
                                haptics.tick()
                                onRemoveItem(idx)
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar de cola", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
