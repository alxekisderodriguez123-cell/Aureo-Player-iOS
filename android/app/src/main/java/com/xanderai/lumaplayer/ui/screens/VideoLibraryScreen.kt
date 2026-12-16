package com.xanderai.lumaplayer.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Scale
import com.xanderai.lumaplayer.data.model.MediaPermissionState
import com.xanderai.lumaplayer.data.model.VideoItem
import com.xanderai.lumaplayer.ui.components.CoverFlowCarousel
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.MediaPermissionExplanatoryView
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.lumaPinchToZoom
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.components.rememberPinchZoomController
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.launch

@Composable
fun VideoLibraryScreen(
    videos: List<VideoItem>,
    isScanning: Boolean,
    permissionState: MediaPermissionState,
    videosZoomColumns: Int = 2,
    onChangeVideosZoom: (Int) -> Unit = {},
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val gridState = rememberLazyGridState()
    val pinchController = rememberPinchZoomController()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumbWidthPx = remember(density) { with(density) { 210.dp.roundToPx() } }
    val thumbHeightPx = remember(thumbWidthPx) { (thumbWidthPx * 10) / 16 }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val columns = videosZoomColumns.coerceIn(1, 3)

    val filtered = remember(videos, searchQuery) {
        videos.filter {
            searchQuery.isBlank() ||
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.folderName.contains(searchQuery, ignoreCase = true)
        }
    }
    val featuredVideos = remember(filtered) { filtered.take(8) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Vídeos",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${videos.size} vídeos locales · ${columns} col.",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
            }
            Row {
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

        if (filtered.isEmpty()) {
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
                            text = if (isScanning) "Buscando vídeos locales…" else "No hay vídeos disponibles",
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Cuando guardes archivos de vídeo en el dispositivo aparecerán aquí automáticamente.",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = onRefresh) {
                            Text("Actualizar escaneo", color = palette.accentSecondary)
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 148.dp),
                horizontalArrangement = Arrangement.spacedBy(if (columns == 3) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (columns == 3) 8.dp else 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .lumaPinchToZoom(
                        enabled = effects.pinchZoomEnabled,
                        controller = pinchController,
                        sensitivity = effects.gestureSensitivity,
                        onZoomIn = {
                            if (columns > 1) {
                                val anchor = gridState.firstVisibleItemIndex
                                haptics.tick()
                                onChangeVideosZoom(columns - 1)
                                scope.launch { gridState.scrollToItem(anchor) }
                            }
                        },
                        onZoomOut = {
                            if (columns < 3) {
                                val anchor = gridState.firstVisibleItemIndex
                                haptics.tick()
                                onChangeVideosZoom(columns + 1)
                                scope.launch { gridState.scrollToItem(anchor) }
                            }
                        }
                    )
            ) {
                if (!searchOpen && featuredVideos.size > 1) {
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

                items(
                    items = filtered,
                    key = { it.id },
                    contentType = { "video_card" }
                ) { video ->
                    VideoGridCard(
                        video = video,
                        thumbWidthPx = thumbWidthPx,
                        thumbHeightPx = thumbHeightPx,
                        strong = false,
                        tier = LumaGlassTier.ROW,
                        onPlayVideo = {
                            if (!pinchController.isClickSuppressed()) {
                                haptics.tick()
                                onPlayVideo(video)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoGridCard(
    video: VideoItem,
    thumbWidthPx: Int,
    thumbHeightPx: Int,
    strong: Boolean = false,
    tier: LumaGlassTier = LumaGlassTier.CARD,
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
                    .aspectRatio(16f / 10f)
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
            Text(
                text = video.title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = infoLabel,
                color = palette.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
