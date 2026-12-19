package com.xanderai.lumaplayer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.xanderai.lumaplayer.data.model.YouTubeErrorType
import com.xanderai.lumaplayer.data.model.YouTubeVideoItem
import com.xanderai.lumaplayer.data.youtube.YouTubeRepository
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.YouTubeLogoBadge
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette

@Composable
fun YouTubeScreen(
    repository: YouTubeRepository,
    initialQuery: String? = null,
    onBack: () -> Unit,
    onOpenVideo: (String) -> Unit
) {
    val palette = LocalLumaPalette.current
    val haptics = rememberLumaHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by repository.uiState.collectAsState()
    val apiConfigured = remember(repository) { repository.isApiConfigured() }

    LaunchedEffect(initialQuery) {
        val cleanInitial = initialQuery?.trim().orEmpty()
        if (cleanInitial.isNotEmpty()) {
            repository.submitSearch(cleanInitial)
        }
    }

    val submitAction: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        repository.submitSearch()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    haptics.tick()
                    onBack()
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Volver",
                    tint = palette.textPrimary
                )
            }
            YouTubeLogoBadge(width = 30.dp, height = 21.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "YouTube",
                    color = palette.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Música y vídeo online",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    repository.refreshCurrentSearch()
                },
                enabled = uiState.query.isNotBlank() && !uiState.isLoading
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Actualizar resultados",
                    tint = if (uiState.query.isNotBlank()) palette.textPrimary else palette.textMuted
                )
            }
        }

        // Unified Search Box
        OutlinedTextField(
            value = uiState.query,
            onValueChange = { repository.updateQueryText(it, autoSearchDebounced = true) },
            placeholder = {
                Text("Buscar canciones, artistas, remixes o vídeos...")
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.textMuted
                )
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { repository.updateQueryText("", autoSearchDebounced = false) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpiar consulta",
                                tint = palette.textSecondary
                            )
                        }
                    }
                    if (uiState.query.isNotBlank()) {
                        IconButton(onClick = submitAction) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Buscar ahora",
                                tint = palette.accentSecondary
                            )
                        }
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submitAction() }),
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

        // Recent Queries (in-memory only, separate from local Room DB)
        if (uiState.recentQueries.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                items(
                    items = uiState.recentQueries,
                    key = { "yt_recent_$it" }
                ) { recent ->
                    LiquidGlassCard(
                        cornerRadius = 14.dp,
                        tier = LumaGlassTier.ROW,
                        enableBackdropBlur = false,
                        onClick = {
                            haptics.tick()
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            repository.submitSearch(recent)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = recent,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Main Results / States Container
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                !apiConfigured -> {
                    YouTubeStatusCard(
                        iconColor = palette.accentSecondary,
                        title = "Clave de YouTube Data API no configurada",
                        message = "Para habilitar las búsquedas online, configura la clave LUMA_YOUTUBE_API_KEY en el entorno de compilación. Tu biblioteca local y reproductor siguen funcionando normalmente.",
                        actionLabel = null,
                        onAction = null
                    )
                }

                uiState.isLoading && uiState.items.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = palette.accentSecondary)
                            Text(
                                text = "Buscando en YouTube…",
                                color = palette.textSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                uiState.errorMessage != null && uiState.items.isEmpty() -> {
                    val isQuota = uiState.errorType == YouTubeErrorType.QUOTA_EXCEEDED
                    YouTubeStatusCard(
                        iconColor = palette.danger,
                        title = if (isQuota) "Cuota diaria alcanzada" else "No se pudo completar la búsqueda",
                        message = uiState.errorMessage.orEmpty(),
                        actionLabel = "Reintentar",
                        onAction = { repository.refreshCurrentSearch() }
                    )
                }

                !uiState.hasSearched -> {
                    YouTubeStatusCard(
                        iconColor = palette.accentSecondary,
                        title = "Explora música y vídeos en YouTube",
                        message = "Escribe una canción, artista, concierto en vivo, remix o vídeo para ver los resultados integrados sin salir de Aureo Player.",
                        actionLabel = null,
                        onAction = null,
                        showLogo = true
                    )
                }

                uiState.hasSearched && uiState.items.isEmpty() && !uiState.isLoading -> {
                    YouTubeStatusCard(
                        iconColor = palette.textMuted,
                        title = "Sin resultados para «${uiState.query.trim()}»",
                        message = "Prueba con otro título, artista o palabras clave.",
                        actionLabel = "Reintentar",
                        onAction = { repository.refreshCurrentSearch() }
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = 4.dp,
                            bottom = 36.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (uiState.isLoading) {
                            item(key = "yt_inline_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        color = palette.accentSecondary,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Actualizando resultados…",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        items(
                            items = uiState.items,
                            key = { "yt_item_${it.videoId}" },
                            contentType = { "yt_video_card" }
                        ) { item ->
                            YouTubeResultCard(
                                item = item,
                                onClick = {
                                    haptics.impact()
                                    repository.selectVideo(item)
                                    onOpenVideo(item.videoId)
                                }
                            )
                        }

                        if (!uiState.errorMessage.isNullOrBlank()) {
                            item(key = "yt_pagination_error") {
                                LiquidGlassCard(cornerRadius = 16.dp) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = uiState.errorMessage.orEmpty(),
                                            color = palette.danger,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { repository.loadNextPage() }) {
                                            Text("Reintentar", color = palette.accentSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.nextPageToken != null) {
                            item(key = "yt_load_more") {
                                LiquidGlassCard(
                                    cornerRadius = 18.dp,
                                    tier = LumaGlassTier.ROW,
                                    enableBackdropBlur = false,
                                    onClick = if (uiState.isLoadingMore) null else {
                                        {
                                            haptics.tick()
                                            repository.loadNextPage()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (uiState.isLoadingMore) {
                                            CircularProgressIndicator(
                                                color = palette.accentSecondary,
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Text(
                                                text = "Cargar más resultados",
                                                color = palette.accentSecondary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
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

@Composable
private fun YouTubeResultCard(
    item: YouTubeVideoItem,
    onClick: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val context = LocalContext.current
    val thumbModel = remember(context, item.thumbnailUrl, item.highThumbnailUrl) {
        val url = item.highThumbnailUrl.ifBlank { item.thumbnailUrl }
        ImageRequest.Builder(context)
            .data(url)
            .crossfade(true)
            .scale(Scale.FILL)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    LiquidGlassCard(
        cornerRadius = 20.dp,
        strong = false,
        tier = LumaGlassTier.CARD,
        enableBackdropBlur = false,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                BorderStroke(1.dp, palette.glassSubtleBorder.copy(alpha = 0.7f)),
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
            ) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Play badge centered subtly
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Reproducir vídeo",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Duration / Live badge
                val badgeText = when {
                    item.isLiveContent -> "EN VIVO"
                    item.durationLabel.isNotBlank() -> item.durationLabel
                    else -> ""
                }
                if (badgeText.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (item.isLiveContent) Color(0xFFD91E36).copy(alpha = 0.92f)
                                else Color.Black.copy(alpha = 0.78f)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 20.sp
                )
                Text(
                    text = item.channelTitle.ifBlank { "Canal de YouTube" },
                    color = palette.accentSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    if (item.viewCountLabel.isNotBlank()) add(item.viewCountLabel)
                    if (item.publishedLabel.isNotBlank()) add(item.publishedLabel)
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun YouTubeStatusCard(
    iconColor: Color,
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    showLogo: Boolean = false
) {
    val palette = LocalLumaPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(cornerRadius = 24.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showLogo) {
                    YouTubeLogoBadge(width = 52.dp, height = 36.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                if (!actionLabel.isNullOrBlank() && onAction != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentPrimary)
                            .clickable(onClick = onAction)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
