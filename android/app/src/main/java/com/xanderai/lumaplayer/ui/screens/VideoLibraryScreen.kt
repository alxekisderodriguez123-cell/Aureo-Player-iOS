package com.xanderai.lumaplayer.ui.screens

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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Scale
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.VideoItem
import com.xanderai.lumaplayer.data.model.YouTubeFallbackSearchMode
import com.xanderai.lumaplayer.data.model.applyCustomOrder
import com.xanderai.lumaplayer.data.repository.MediaShareHelper
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.DragPositionBadge
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MediaPermissionExplanatoryView
import com.xanderai.lumaplayer.ui.components.PinchZoomOverlayBadge
import com.xanderai.lumaplayer.ui.components.YouTubeFallbackConfirmDialog
import com.xanderai.lumaplayer.ui.components.YouTubeLogoBadge
import com.xanderai.lumaplayer.ui.components.formatDuration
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

private enum class VideoGroupTab(val label: String) {
    ALL("Todos"),
    FOLDER("Carpetas"),
    SOURCE("Por origen")
}

@Composable
fun VideoLibraryScreen(
    videos: List<VideoItem>,
    isScanning: Boolean,
    permissionState: MediaPermissionState,
    videosZoomColumns: Int = 2,
    onChangeVideosZoom: (Int) -> Unit = {},
    customOrders: Map<String, List<String>> = emptyMap(),
    onSaveCustomOrder: (String, List<String>) -> Unit = { _, _ -> },
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    youtubeFallbackMode: YouTubeFallbackSearchMode = YouTubeFallbackSearchMode.CONFIRM_BEFORE_SEARCH,
    onSearchYouTubeFallback: (String) -> Unit = {}
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val gridState = rememberLazyGridState()
    val wheelState = rememberLazyListState()
    val pinchController = rememberPinchZoomController()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumbWidthPx = remember(density) { with(density) { 210.dp.roundToPx() } }
    val thumbHeightPx = remember(thumbWidthPx) { (thumbWidthPx * 10) / 16 }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedGroupTab by rememberSaveable { mutableStateOf(VideoGroupTab.ALL) }
    var selectedBucketFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var zoomFeedbackLabel by remember { mutableStateOf<String?>(null) }
    var pendingYouTubeFallbackQuery by remember { mutableStateOf<String?>(null) }
    val columns = videosZoomColumns.coerceIn(1, 3)

    LaunchedEffect(zoomFeedbackLabel, pinchController.isPinching) {
        if (zoomFeedbackLabel != null && !pinchController.isPinching) {
            delay(850L)
            zoomFeedbackLabel = null
        }
    }

    val availableFolders = remember(videos) {
        videos.groupBy { it.folderName }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
    }
    val availableSources = remember(videos) {
        videos.groupBy { it.detectedSource }
            .map { it.key to it.value.size }
            .sortedByDescending { it.second }
    }

    val savedVideosOrder = customOrders["videos"]
    val filtered = remember(videos, searchQuery, selectedGroupTab, selectedBucketFilter, savedVideosOrder) {
        val base = videos.filter { video ->
            val matchesSearch = searchQuery.isBlank() ||
                video.title.contains(searchQuery, ignoreCase = true) ||
                video.folderName.contains(searchQuery, ignoreCase = true) ||
                video.detectedSource.contains(searchQuery, ignoreCase = true)
            val matchesBucket = when (selectedGroupTab) {
                VideoGroupTab.ALL -> true
                VideoGroupTab.FOLDER -> selectedBucketFilter == null || video.folderName == selectedBucketFilter
                VideoGroupTab.SOURCE -> selectedBucketFilter == null || video.detectedSource == selectedBucketFilter
            }
            matchesSearch && matchesBucket
        }
        when (selectedGroupTab) {
            VideoGroupTab.ALL -> applyCustomOrder(base, savedVideosOrder) { it.id.toString() }
            VideoGroupTab.FOLDER -> base.sortedWith(compareBy<VideoItem> { it.folderName.lowercase() }.thenByDescending { it.dateAddedSec })
            VideoGroupTab.SOURCE -> base.sortedWith(compareBy<VideoItem> { it.detectedSource.lowercase() }.thenByDescending { it.dateAddedSec })
        }
    }
    var draggableVideos by remember(filtered) { mutableStateOf(filtered) }
    val featuredVideos = remember(draggableVideos) { draggableVideos.take(8) }

    val triggerYouTubeFallbackIfNeeded: () -> Unit = {
        val clean = searchQuery.trim()
        if (clean.isNotEmpty() && !isScanning && draggableVideos.isEmpty()) {
            when (youtubeFallbackMode) {
                YouTubeFallbackSearchMode.AUTOMATIC -> onSearchYouTubeFallback(clean)
                YouTubeFallbackSearchMode.CONFIRM_BEFORE_SEARCH -> pendingYouTubeFallbackQuery = clean
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Vídeos",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${videos.size} vídeos locales · $columns col.",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    haptics.tick()
                    onRefresh()
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar vídeos", tint = palette.textPrimary)
                }
                IconButton(onClick = {
                    haptics.tick()
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                }) {
                    Icon(
                        if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Buscar vídeos",
                        tint = palette.textPrimary
                    )
                }
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar vídeos locales...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", tint = palette.textSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { triggerYouTubeFallbackIfNeeded() }),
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

        if (!permissionState.videoGranted && permissionState.promptCompleted) {
            MediaPermissionExplanatoryView(
                permissionState = permissionState,
                focusLabel = "tus vídeos locales (MP4, MKV, WebM, MOV)",
                onRequestPermission = onRequestPermission,
                onOpenAppSettings = onOpenAppSettings,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        if (videos.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoGroupTab.entries.forEach { tab ->
                        val active = selectedGroupTab == tab
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) palette.accentPrimary.copy(alpha = 0.24f)
                                    else palette.glassSurface
                                )
                                .border(
                                    width = if (active) 1.2.dp else 0.9.dp,
                                    color = if (active) palette.accentSecondary.copy(alpha = 0.72f) else palette.glassSubtleBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    haptics.tick()
                                    selectedGroupTab = tab
                                    selectedBucketFilter = null
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (tab) {
                                VideoGroupTab.FOLDER -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = if (active) palette.accentSecondary else palette.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                VideoGroupTab.SOURCE -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Source,
                                        contentDescription = null,
                                        tint = if (active) palette.accentSecondary else palette.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                VideoGroupTab.ALL -> Unit
                            }
                            Text(
                                text = tab.label,
                                color = if (active) palette.textPrimary else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val subBuckets = when (selectedGroupTab) {
                    VideoGroupTab.ALL -> emptyList()
                    VideoGroupTab.FOLDER -> availableFolders
                    VideoGroupTab.SOURCE -> availableSources
                }
                if (subBuckets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val allSelected = selectedBucketFilter == null
                        Text(
                            text = "Todos (${videos.size})",
                            color = if (allSelected) Color.White else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (allSelected) palette.accentPrimary.copy(alpha = 0.78f)
                                    else palette.glassSurface
                                )
                                .border(
                                    width = 0.9.dp,
                                    color = if (allSelected) palette.accentSecondary else palette.glassSubtleBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    haptics.tick()
                                    selectedBucketFilter = null
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                        subBuckets.forEach { (bucketName, count) ->
                            val selected = selectedBucketFilter == bucketName
                            Text(
                                text = "$bucketName ($count)",
                                color = if (selected) Color.White else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) palette.accentPrimary.copy(alpha = 0.78f)
                                        else palette.glassSurface
                                    )
                                    .border(
                                        width = 0.9.dp,
                                        color = if (selected) palette.accentSecondary else palette.glassSubtleBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        haptics.tick()
                                        selectedBucketFilter = if (selected) null else bucketName
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (draggableVideos.isEmpty()) {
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
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = when {
                                    isScanning -> "Buscando vídeos locales…"
                                    searchQuery.isNotBlank() -> "No se encontraron vídeos locales"
                                    else -> "No hay vídeos disponibles"
                                },
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (searchQuery.isNotBlank() && !isScanning) {
                                    "No hay coincidencias en el almacenamiento interno para «${searchQuery.trim()}»."
                                } else {
                                    "Cuando guardes archivos de vídeo en el dispositivo aparecerán aquí automáticamente."
                                },
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            if (searchQuery.isNotBlank() && !isScanning) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.accentPrimary.copy(alpha = 0.22f))
                                        .border(
                                            BorderStroke(1.dp, palette.accentSecondary.copy(alpha = 0.55f)),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable(onClick = triggerYouTubeFallbackIfNeeded)
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    YouTubeLogoBadge(width = 24.dp, height = 17.dp)
                                    Text(
                                        text = "Buscar «${searchQuery.trim()}» en YouTube",
                                        color = palette.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(onClick = onRefresh) {
                                Text("Actualizar escaneo", color = palette.accentSecondary)
                            }
                        }
                    }
                }
            } else if (effects.effectiveVerticalStack || effects.effectiveVerticalWheel) {
                val wheelDragState = rememberLazyListDragReorderState(
                    listState = wheelState,
                    itemKeyPrefix = "vid_wheel_",
                    dataCount = { draggableVideos.size },
                    onMove = { from, to ->
                        if (from in draggableVideos.indices && to in draggableVideos.indices && from != to) {
                            val mutable = draggableVideos.toMutableList()
                            val moved = mutable.removeAt(from)
                            mutable.add(to, moved)
                            draggableVideos = mutable
                            haptics.tick()
                        }
                    },
                    onDragStopped = {
                        val movedIds = draggableVideos.map { it.id.toString() }
                        val movedSet = movedIds.toHashSet()
                        val tailIds = videos.map { it.id.toString() }.filter { it !in movedSet }
                        onSaveCustomOrder("videos", movedIds + tailIds)
                    }
                )
                val useVerticalStack = effects.effectiveVerticalStack
                val stackActive = useVerticalStack && wheelDragState.draggingKey == null
                val wheelActive = !useVerticalStack && effects.effectiveVerticalWheel && wheelDragState.draggingKey == null
                val stackFocused by rememberVerticalStackFocusIndex(wheelState, stackActive)
                val wheelCentered by rememberVerticalWheelCenteredIndex(wheelState, wheelActive)
                val snapFling = rememberSnapFlingBehavior(lazyListState = wheelState)

                val targetThumbHeight = if (useVerticalStack) {
                    when (columns) {
                        1 -> 196.dp
                        3 -> 124.dp
                        else -> 160.dp
                    }
                } else {
                    when (columns) {
                        1 -> 180.dp
                        3 -> 96.dp
                        else -> 132.dp
                    }
                }
                val listSpacing by animateDpAsState(
                    targetValue = if (useVerticalStack) {
                        verticalStackOverlapSpacing(targetThumbHeight + 56.dp, effects.verticalStackOverlap)
                    } else 12.dp,
                    animationSpec = tween(effects.verticalStackDuration(220)),
                    label = "vid_stack_spacing"
                )

                LazyColumn(
                    state = wheelState,
                    flingBehavior = if (wheelActive) snapFling else ScrollableDefaults.flingBehavior(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = if (useVerticalStack) 18.dp else 6.dp,
                        bottom = 158.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(listSpacing),
                    modifier = Modifier
                        .fillMaxSize()
                        .pinchZoomSurfaceTransform(pinchController, effects.pinchZoomEnabled)
                        .lumaPinchToZoom(
                            enabled = effects.pinchZoomEnabled,
                            controller = pinchController,
                            sensitivity = effects.gestureSensitivity,
                            onZoomIn = {
                                if (columns > 1) {
                                    val next = columns - 1
                                    haptics.tick()
                                    onChangeVideosZoom(next)
                                    zoomFeedbackLabel = "Tarjetas más grandes"
                                }
                            },
                            onZoomOut = {
                                if (columns < 3) {
                                    val next = columns + 1
                                    haptics.tick()
                                    onChangeVideosZoom(next)
                                    zoomFeedbackLabel = "Tarjetas compactas"
                                }
                            }
                        )
                ) {
                    itemsIndexed(
                        items = draggableVideos,
                        key = { _, v -> "vid_wheel_${v.id}" },
                        contentType = { _, _ -> if (useVerticalStack) "video_stack_card" else "video_wheel_card" }
                    ) { idx, video ->
                        val itemKey = "vid_wheel_${video.id}"
                        val isDragging = wheelDragState.isDragging(itemKey)
                        val isStackFocused = stackActive && idx == stackFocused
                        val isWheelCentered = wheelActive && idx == wheelCentered
                        val dragScale by animateFloatAsState(
                            targetValue = if (isDragging && effects.effectiveAnimations) 1.035f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "vid_wheel_drag"
                        )
                        val rowHeight by animateDpAsState(
                            targetValue = targetThumbHeight,
                            animationSpec = tween(
                                if (useVerticalStack) effects.verticalStackDuration(240)
                                else effects.duration(220)
                            ),
                            label = "vid_wheel_thumb_h"
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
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
                                            listState = wheelState,
                                            itemIndex = idx,
                                            enabled = stackActive,
                                            isDragging = isDragging,
                                            overlapFraction = effects.verticalStackOverlap
                                        )
                                    } else {
                                        Modifier.verticalWheel3DEffect(
                                            listState = wheelState,
                                            itemIndex = idx,
                                            enabled = wheelActive,
                                            isDragging = isDragging,
                                            itemSpacingDp = 12.dp
                                        )
                                    }
                                )
                                .graphicsLayer {
                                    translationY += wheelDragState.currentDisplacementFor(itemKey)
                                    scaleX *= dragScale
                                    scaleY *= dragScale
                                }
                                .then(
                                    if (isDragging) {
                                        Modifier.border(
                                            BorderStroke(1.6.dp, palette.accentSecondary.copy(alpha = 0.9f)),
                                            RoundedCornerShape(20.dp)
                                        )
                                    } else Modifier
                                )
                                .pointerInput(wheelDragState, itemKey) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            wheelDragState.startDrag(itemKey, idx)
                                            haptics.impact()
                                        },
                                        onDragEnd = { wheelDragState.endDrag() },
                                        onDragCancel = { wheelDragState.endDrag() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            wheelDragState.onDragBy(dragAmount.y)
                                        }
                                    )
                                }
                        ) {
                            VideoGridCard(
                                video = video,
                                thumbWidthPx = thumbWidthPx,
                                thumbHeightPx = thumbHeightPx,
                                strong = isWheelCentered || isStackFocused || isDragging,
                                tier = if (isWheelCentered || isStackFocused || isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                customThumbHeight = rowHeight,
                                dragBadgePosition = if (isDragging) idx + 1 else null,
                                onPlayVideo = {
                                    if (!pinchController.isClickSuppressed() && wheelDragState.draggingKey == null) {
                                        haptics.tick()
                                        onPlayVideo(video)
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                val showFeaturedStrip = !searchOpen &&
                    selectedGroupTab == VideoGroupTab.ALL &&
                    featuredVideos.size > 1 &&
                    effects.effectiveCoverFlow
                val headerCount = if (showFeaturedStrip) 1 else 0
                val gridDragState = rememberLazyGridDragReorderState(
                    gridState = gridState,
                    itemKeyPrefix = "vid_grid_",
                    headerCount = { headerCount },
                    dataCount = { draggableVideos.size },
                    onMove = { from, to ->
                        if (from in draggableVideos.indices && to in draggableVideos.indices && from != to) {
                            val mutable = draggableVideos.toMutableList()
                            val moved = mutable.removeAt(from)
                            mutable.add(to, moved)
                            draggableVideos = mutable
                            haptics.tick()
                        }
                    },
                    onDragStopped = {
                        val movedIds = draggableVideos.map { it.id.toString() }
                        val movedSet = movedIds.toHashSet()
                        val tailIds = videos.map { it.id.toString() }.filter { it !in movedSet }
                        onSaveCustomOrder("videos", movedIds + tailIds)
                    }
                )

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (columns == 3) 8.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (columns == 3) 8.dp else 12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pinchZoomSurfaceTransform(pinchController, effects.pinchZoomEnabled)
                        .lumaPinchToZoom(
                            enabled = effects.pinchZoomEnabled,
                            controller = pinchController,
                            sensitivity = effects.gestureSensitivity,
                            onZoomIn = {
                                if (columns > 1) {
                                    val next = columns - 1
                                    val anchor = gridState.firstVisibleItemIndex
                                    haptics.tick()
                                    onChangeVideosZoom(next)
                                    zoomFeedbackLabel = "$next ${if (next == 1) "columna" else "columnas"}"
                                    scope.launch { gridState.scrollToItem(anchor) }
                                }
                            },
                            onZoomOut = {
                                if (columns < 3) {
                                    val next = columns + 1
                                    val anchor = gridState.firstVisibleItemIndex
                                    haptics.tick()
                                    onChangeVideosZoom(next)
                                    zoomFeedbackLabel = "$next columnas"
                                    scope.launch { gridState.scrollToItem(anchor) }
                                }
                            }
                        )
                ) {
                    if (showFeaturedStrip) {
                        item(
                            key = "videos_coverflow_featured",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "video_featured_strip"
                        ) {
                            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                Text(
                                    text = "Destacados",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                                CoverFlowCarousel(
                                    items = featuredVideos,
                                    key = { _, v -> "vid_cf_${v.id}" },
                                    baseCardWidth = 204.dp,
                                    onItemClick = { _, video ->
                                        if (!pinchController.isClickSuppressed()) {
                                            onPlayVideo(video)
                                        }
                                    },
                                    contentType = "featured_video"
                                ) { _, video, isCentered, _, onCardClick ->
                                    VideoGridCard(
                                        video = video,
                                        thumbWidthPx = thumbWidthPx,
                                        thumbHeightPx = thumbHeightPx,
                                        strong = isCentered,
                                        tier = if (isCentered) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                        onPlayVideo = onCardClick
                                    )
                                }
                            }
                        }
                    }

                    gridItemsIndexed(
                        items = draggableVideos,
                        key = { _, it -> "vid_grid_${it.id}" },
                        contentType = { _, _ -> "video_card" }
                    ) { idx, video ->
                        val itemKey = "vid_grid_${video.id}"
                        val isDragging = gridDragState.isDragging(itemKey)
                        val dragScale by animateFloatAsState(
                            targetValue = if (isDragging && effects.effectiveAnimations) 1.045f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "vid_grid_drag"
                        )

                        Box(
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
                                    if (isDragging) {
                                        Modifier.border(
                                            BorderStroke(1.6.dp, palette.accentSecondary.copy(alpha = 0.9f)),
                                            RoundedCornerShape(20.dp)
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
                            VideoGridCard(
                                video = video,
                                thumbWidthPx = thumbWidthPx,
                                thumbHeightPx = thumbHeightPx,
                                strong = isDragging,
                                tier = if (isDragging) LumaGlassTier.CARD else LumaGlassTier.ROW,
                                dragBadgePosition = if (isDragging) idx + 1 else null,
                                onPlayVideo = {
                                    if (!pinchController.isClickSuppressed() && gridDragState.draggingKey == null) {
                                        haptics.tick()
                                        onPlayVideo(video)
                                    }
                                }
                            )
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

    pendingYouTubeFallbackQuery?.let { fallbackQuery ->
        YouTubeFallbackConfirmDialog(
            query = fallbackQuery,
            isVideoSearch = true,
            onConfirmSearchYouTube = {
                pendingYouTubeFallbackQuery = null
                onSearchYouTubeFallback(fallbackQuery)
            },
            onDismiss = {
                pendingYouTubeFallbackQuery = null
            }
        )
    }
}

@Composable
private fun VideoGridCard(
    video: VideoItem,
    thumbWidthPx: Int,
    thumbHeightPx: Int,
    strong: Boolean = false,
    tier: LumaGlassTier = LumaGlassTier.CARD,
    customThumbHeight: androidx.compose.ui.unit.Dp? = null,
    dragBadgePosition: Int? = null,
    onPlayVideo: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val thumbRequest = remember(context, video.contentUri, thumbWidthPx, thumbHeightPx) {
        ImageRequest.Builder(context)
            .data(video.contentUri)
            .videoFrameMillis(1500)
            .size(thumbWidthPx, thumbHeightPx)
            .scale(Scale.FILL)
            .allowRgb565(true)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }
    val durationLabel = remember(video.durationMs) { formatDuration(video.durationMs) }
    val infoLabel = remember(video.width, video.height, video.sizeBytes) {
        val resLabel = if (video.width > 0 && video.height > 0) "${video.width}×${video.height}" else "Vídeo"
        val mb = video.sizeBytes / (1024.0 * 1024.0)
        "$resLabel · ${String.format("%.1f MB", mb)}"
    }

    LiquidGlassCard(
        cornerRadius = 20.dp,
        strong = strong,
        tier = tier,
        enableBackdropBlur = false,
        onClick = onPlayVideo
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (customThumbHeight != null) Modifier.height(customThumbHeight)
                        else Modifier.aspectRatio(16f / 10f)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.backgroundMid),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = video.title,
                    tint = palette.textMuted
                )
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (dragBadgePosition != null) {
                    DragPositionBadge(
                        positionOneBased = dragBadgePosition,
                        accentColor = palette.accentSecondary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )
                } else {
                    Text(
                        text = video.detectedSource,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = durationLabel,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$infoLabel · ${video.folderName}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.glassSurface)
                        .clickable {
                            MediaShareHelper.shareVideo(context, video)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Compartir vídeo",
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
