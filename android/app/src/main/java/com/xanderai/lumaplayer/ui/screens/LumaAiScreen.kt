package com.xanderai.lumaplayer.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.xanderai.lumaplayer.BuildConfig
import com.xanderai.lumaplayer.data.ai.LumaAiAttachmentKind
import com.xanderai.lumaplayer.data.ai.LumaAiConstants
import com.xanderai.lumaplayer.data.ai.LumaAiConversation
import com.xanderai.lumaplayer.data.ai.LumaAiDiagnosticRecord
import com.xanderai.lumaplayer.data.ai.LumaAiMessage
import com.xanderai.lumaplayer.data.ai.LumaAiModelCatalog
import com.xanderai.lumaplayer.data.ai.LumaAiModelRole
import com.xanderai.lumaplayer.data.ai.LumaAiModelSpec
import com.xanderai.lumaplayer.data.ai.LumaAiRepository
import com.xanderai.lumaplayer.data.ai.LumaAiRole
import com.xanderai.lumaplayer.data.ai.LumaAppCheckInstaller
import com.xanderai.lumaplayer.data.ai.LumaPlayableExternalAudio
import com.xanderai.lumaplayer.data.model.AudioTrack
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaAiLogoMark
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val STARTER_PROMPTS = listOf(
    "¿Qué canciones tengo en mi biblioteca?",
    "Crea una playlist con mis favoritas",
    "Quiero crear música",
    "¿Qué está sonando ahora?"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LumaAiScreen(
    repository: LumaAiRepository,
    onBack: () -> Unit,
    onOpenPlugins: () -> Unit,
    onRequestSystemTrackDelete: (AudioTrack) -> Unit,
    onPlayExternalAudio: (LumaPlayableExternalAudio) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val uiState by repository.uiState.collectAsState()
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }

    var showChatsSheet by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showModelSelectorSheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LumaAiConversation?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<LumaAiConversation?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            repository.attachMediaFromUri(pickedUri)
        }
    }

    val connectedPluginsCount = remember(uiState.plugins) {
        uiState.plugins.count { it.isConnected && it.isEnabled }
    }
    val hasActiveStreamingBubble = remember(uiState.messages) {
        uiState.messages.any { it.isStreaming }
    }
    val hasDiagnosticAlerts = remember(uiState.diagnosticLogs, uiState.lastConnectionTest) {
        uiState.diagnosticLogs.isNotEmpty() || uiState.lastConnectionTest?.succeeded == false
    }

    val isNearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            if (totalItems <= 1) true
            else {
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= totalItems - 2
            }
        }
    }

    LaunchedEffect(repository) {
        repository.initialize()
    }

    val lastMessageLength = uiState.messages.lastOrNull()?.text?.length ?: 0

    // Smart auto-scroll: acompañar streaming si el usuario está cerca del final o acaba de enviar un mensaje
    LaunchedEffect(uiState.messages.size, uiState.activeConversationId, lastMessageLength) {
        val showThinkingRow = uiState.isGenerating && !hasActiveStreamingBubble
        val total = uiState.messages.size + if (showThinkingRow) 1 else 0
        val lastIsUser = uiState.messages.lastOrNull()?.role == LumaAiRole.USER
        if (total > 0 && (isNearBottom || lastIsUser)) {
            if (hasActiveStreamingBubble) {
                listState.scrollToItem(total - 1)
            } else {
                listState.animateScrollToItem(total - 1)
            }
        }
    }

    val sendAction: () -> Unit = {
        if ((uiState.inputDraft.isNotBlank() || uiState.pendingAttachment != null) && !uiState.isGenerating) {
            haptics.tick()
            focusManager.clearFocus()
            keyboardController?.hide()
            repository.sendMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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

            LumaAiLogoMark(size = 34.dp, glowPhase = 0.6f)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.tick()
                        showChatsSheet = true
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = uiState.activeConversationTitle,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Cambiar chat",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${uiState.conversations.size} chat(s) · $connectedPluginsCount plugin(s) activo(s)",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    haptics.tick()
                    showChatsSheet = true
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = "Historial de chats",
                    tint = palette.textPrimary
                )
            }

            IconButton(
                onClick = {
                    haptics.tick()
                    repository.createNewConversation()
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = "Nuevo chat",
                    tint = palette.accentSecondary
                )
            }

            Box {
                IconButton(
                    onClick = {
                        haptics.tick()
                        onOpenPlugins()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = "Plugins",
                        tint = if (connectedPluginsCount > 0) palette.accentSecondary else palette.textPrimary
                    )
                }
                if (connectedPluginsCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 6.dp)
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = connectedPluginsCount.coerceAtMost(9).toString(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = {
                        haptics.tick()
                        repository.refreshAppCheckStatus()
                        showDiagnosticsSheet = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = "Diagnóstico de Luma AI",
                        tint = if (hasDiagnosticAlerts) palette.danger else palette.textSecondary
                    )
                }
                if (hasDiagnosticAlerts) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.danger)
                    )
                }
            }
        }

        // Active Model & Multimodel Architecture Selector Bar
        LiquidGlassCard(
            tier = LumaGlassTier.ROW,
            cornerRadius = 14.dp,
            enableBackdropBlur = false,
            onClick = {
                haptics.tick()
                showModelSelectorSheet = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = palette.accentSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.activeModelSpec.displayName,
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Tools + Streaming")
                            if (uiState.imageSpecialistEnabled) {
                                append(" · Imagen: Nano Banana 3")
                            }
                        },
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (uiState.activeModelSpec.billingRequired) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.accentPrimary.copy(alpha = 0.20f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Blaze",
                            color = palette.accentSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Modelos",
                        color = palette.accentSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Seleccionar modelo",
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Configuration notice when Firebase config isn't bundled yet
        AnimatedVisibility(
            visible = !uiState.isFirebaseConfigured,
            enter = fadeIn(tween(effects.duration(200))),
            exit = fadeOut(tween(effects.duration(160)))
        ) {
            LiquidGlassCard(
                tier = LumaGlassTier.ROW,
                cornerRadius = 16.dp,
                enableBackdropBlur = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = palette.accentSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Conecta Firebase AI Logic y App Check (google-services.json) para activar las respuestas en línea de Gemini.",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Chat Body + Scroll-to-bottom overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = uiState.messages,
                    key = { _, msg -> msg.id },
                    contentType = { _, msg -> msg.role }
                ) { index, message ->
                    val isLastError = message.isError && index == uiState.messages.lastIndex && !uiState.isGenerating
                    LumaAiMessageBubble(
                        message = message,
                        timeText = timeFormatter.format(Date(message.timestampMs)),
                        canRetry = isLastError && !uiState.lastFailedPrompt.isNullOrBlank(),
                        onRetry = {
                            haptics.tick()
                            repository.retryLastFailedMessage()
                        },
                        onOpenDiagnostics = {
                            haptics.tick()
                            repository.refreshAppCheckStatus()
                            showDiagnosticsSheet = true
                        }
                    )

                    if (index == 0 && uiState.messages.size == 1 && !uiState.isGenerating) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            STARTER_PROMPTS.forEach { suggestion ->
                                LiquidGlassCard(
                                    cornerRadius = 16.dp,
                                    tier = LumaGlassTier.ROW,
                                    enableBackdropBlur = false,
                                    onClick = {
                                        haptics.tick()
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        repository.sendMessage(suggestion)
                                    }
                                ) {
                                    Text(
                                        text = suggestion,
                                        color = palette.accentSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.isGenerating && !hasActiveStreamingBubble) {
                    item(key = "luma_ai_typing_indicator", contentType = "typing") {
                        LumaAiGeneratingBubble(
                            statusLabel = uiState.generationStatusLabel,
                            animateDots = effects.effectiveAnimations,
                            onStop = {
                                haptics.tick()
                                repository.stopGeneration()
                            }
                        )
                    }
                }
            }

            if (!isNearBottom && uiState.messages.isNotEmpty()) {
                LiquidGlassCard(
                    cornerRadius = 18.dp,
                    tier = LumaGlassTier.DOCK,
                    strong = true,
                    enableBackdropBlur = false,
                    onClick = {
                        haptics.tick()
                        scope.launch {
                            val last = (uiState.messages.size + if (uiState.isGenerating) 1 else 0) - 1
                            if (last >= 0) listState.animateScrollToItem(last)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = palette.accentSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Ir al final",
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Authorized playable audio links from plugins (e.g. ACE Music)
        AnimatedVisibility(visible = uiState.playableExternalAudios.isNotEmpty()) {
            val latestAudio = uiState.playableExternalAudios.lastOrNull()
            if (latestAudio != null) {
                LiquidGlassCard(
                    tier = LumaGlassTier.ROW,
                    cornerRadius = 16.dp,
                    enableBackdropBlur = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentPrimary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latestAudio.title,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${latestAudio.sourcePluginName} · Audio listo",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onPlayExternalAudio(latestAudio)
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir pista externa",
                                tint = palette.accentSecondary
                            )
                        }
                        if (latestAudio.downloadable) {
                            IconButton(
                                onClick = {
                                    runCatching { uriHandler.openUri(latestAudio.audioUrl) }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Abrir audio autorizado",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pending Multimodal Attachment Preview (Image / Audio / Video)
        AnimatedVisibility(visible = uiState.pendingAttachment != null) {
            val att = uiState.pendingAttachment
            if (att != null) {
                val context = LocalContext.current
                LiquidGlassCard(
                    tier = LumaGlassTier.ROW,
                    cornerRadius = 16.dp,
                    enableBackdropBlur = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (att.kind == LumaAiAttachmentKind.IMAGE) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(File(att.localPath))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = att.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.accentPrimary.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (att.kind) {
                                        LumaAiAttachmentKind.AUDIO -> Icons.Rounded.Audiotrack
                                        LumaAiAttachmentKind.VIDEO -> Icons.Rounded.Videocam
                                        LumaAiAttachmentKind.IMAGE -> Icons.Rounded.Image
                                    },
                                    contentDescription = null,
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = att.displayName,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${att.kind.label} · ${(att.sizeBytes / 1024L).coerceAtLeast(1L)} KB · Se analizará con ${uiState.activeModelSpec.displayName}",
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                repository.clearPendingAttachment()
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Quitar adjunto",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Input Composer (Attach Media + Send or Stop Generation)
        LiquidGlassCard(
            tier = LumaGlassTier.DOCK,
            cornerRadius = 24.dp,
            strong = true,
            useContentBackdrop = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    enabled = !uiState.isGenerating,
                    onClick = {
                        haptics.tick()
                        mediaPickerLauncher.launch(arrayOf("image/*", "audio/*", "video/*"))
                    },
                    modifier = Modifier
                        .padding(bottom = 2.dp)
                        .size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Adjuntar imagen, audio o vídeo",
                        tint = if (uiState.isGenerating) palette.textMuted else palette.accentSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                OutlinedTextField(
                    value = uiState.inputDraft,
                    onValueChange = { repository.updateInputDraft(it) },
                    placeholder = {
                        Text(
                            text = if (uiState.isGenerating) "Luma está respondiendo…" else "Escribe o adjunta a Luma AI…",
                            color = palette.textMuted,
                            fontSize = 14.sp
                        )
                    },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendAction() }),
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        disabledTextColor = palette.textMuted,
                        cursorColor = palette.accentSecondary
                    ),
                    modifier = Modifier.weight(1f)
                )

                if (uiState.isGenerating) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.danger.copy(alpha = 0.88f))
                            .clickable {
                                haptics.tick()
                                repository.stopGeneration()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Detener respuesta",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                } else {
                    val canSend = uiState.inputDraft.isNotBlank() || uiState.pendingAttachment != null
                    Box(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) {
                                    Brush.linearGradient(
                                        listOf(palette.accentPrimary, palette.accentSecondary)
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            palette.glassSurfaceStrong,
                                            palette.glassSurface
                                        )
                                    )
                                }
                            )
                            .clickable(enabled = canSend, onClick = sendAction),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Enviar mensaje",
                            tint = if (canSend) Color.White else palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // Chats Manager Bottom Sheet (Switch / New / Rename / Delete)
    if (showChatsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showChatsSheet = false },
            containerColor = palette.backgroundMid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Conversaciones de Luma AI",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            haptics.tick()
                            showChatsSheet = false
                            repository.createNewConversation()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentPrimary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Nuevo chat", fontSize = 12.sp)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = uiState.conversations,
                        key = { it.id }
                    ) { conv ->
                        val active = conv.id == uiState.activeConversationId
                        LiquidGlassCard(
                            tier = if (active) LumaGlassTier.CARD else LumaGlassTier.ROW,
                            cornerRadius = 16.dp,
                            strong = active,
                            enableBackdropBlur = false,
                            onClick = {
                                haptics.tick()
                                showChatsSheet = false
                                repository.selectConversation(conv.id)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (active) {
                                        Modifier.border(
                                            1.dp,
                                            palette.accentSecondary.copy(alpha = 0.65f),
                                            RoundedCornerShape(16.dp)
                                        )
                                    } else Modifier
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = conv.previewText,
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${dateFormatter.format(Date(conv.updatedAt))} · ${conv.messageCount} mensajes",
                                        color = palette.textMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        renameTarget = conv
                                        renameDraft = conv.title
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Renombrar chat",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deleteTarget = conv },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar chat",
                                        tint = palette.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiagnosticsSheet) {
        LumaAiDiagnosticsSheet(
            uiState = uiState,
            onDismiss = { showDiagnosticsSheet = false },
            onTestConnection = { repository.runConnectionTest() },
            onRefreshAppCheck = { repository.refreshAppCheckStatus() },
            onClearHistory = { repository.clearDiagnosticLogs() },
            onBuildReport = { repository.buildDiagnosticReport() }
        )
    }

    if (showModelSelectorSheet) {
        LumaAiModelSelectorSheet(
            activeModelId = uiState.activeModelId,
            imageSpecialistEnabled = uiState.imageSpecialistEnabled,
            onSelectPrimaryModel = { selectedId ->
                haptics.tick()
                repository.selectPrimaryModel(selectedId)
            },
            onToggleImageSpecialist = { enabled ->
                haptics.tick()
                repository.setImageSpecialistEnabled(enabled)
            },
            onDismiss = { showModelSelectorSheet = false }
        )
    }

    // Rename Chat Dialog
    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renombrar conversación") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Nombre del chat") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameDraft.isNotBlank(),
                    onClick = {
                        repository.renameConversation(target.id, renameDraft)
                        renameTarget = null
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Delete Chat Confirmation Dialog
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("¿Eliminar conversación?") },
            text = {
                Text("Se borrará «${target.title}» y todo su historial en Luma AI. Tus canciones y playlists no se verán afectadas.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.deleteConversation(target.id)
                        deleteTarget = null
                    }
                ) {
                    Text("Eliminar", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Explicit Permanent Track Deletion Confirmation Dialog (Artwork, Title, Artist + System Prompt next)
    uiState.pendingTrackDeletion?.let { pending ->
        AlertDialog(
            onDismissRequest = { repository.dismissPendingTrackDeletion() },
            title = { Text("Eliminar del dispositivo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ArtworkThumbnail(
                            artUri = pending.artUri,
                            title = pending.title,
                            modifier = Modifier.size(64.dp),
                            cornerRadius = 14.dp,
                            targetSizeDp = 64.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pending.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pending.artist,
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (pending.album.isNotBlank()) {
                                Text(
                                    text = pending.album,
                                    color = palette.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = "Esta acción eliminará definitivamente el archivo de audio de tu dispositivo y lo retirará de tu biblioteca, playlists y cola de reproducción.",
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val realTrack = repository.consumePendingTrackDeletion()
                        if (realTrack != null) {
                            onRequestSystemTrackDelete(realTrack)
                        }
                    }
                ) {
                    Text("Eliminar definitivamente", color = palette.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { repository.dismissPendingTrackDeletion() }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Explicit Confirmation Dialog before Credit-Consuming Plugin Execution (e.g. ACE Music)
    uiState.pendingPluginConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { repository.dismissPendingPluginAction() },
            title = { Text("Confirmar acción en ${pending.pluginName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Herramienta: ${pending.actionTitle}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Parámetros: ${pending.argumentsSummary}",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = pending.creditWarning,
                        color = palette.accentSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { repository.confirmPendingPluginAction() }) {
                    Text("Autorizar y ejecutar")
                }
            },
            dismissButton = {
                TextButton(onClick = { repository.dismissPendingPluginAction() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LumaAiMessageBubble(
    message: LumaAiMessage,
    timeText: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val isUser = message.role == LumaAiRole.USER

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                palette.accentPrimary.copy(alpha = if (palette.isDark) 0.42f else 0.85f),
                                palette.accentSecondary.copy(alpha = if (palette.isDark) 0.30f else 0.78f)
                            )
                        )
                    )
                    .border(
                        BorderStroke(1.dp, palette.glassHighlightBorder.copy(alpha = 0.55f)),
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val context = LocalContext.current
                Column(horizontalAlignment = Alignment.End) {
                    val attPath = message.attachmentPath
                    if (!attPath.isNullOrBlank()) {
                        val attFile = remember(attPath) { File(attPath) }
                        if (message.attachmentMimeType?.startsWith("image/") == true && attFile.exists()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(attFile)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Imagen adjunta",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.20f))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        message.attachmentMimeType?.startsWith("audio/") == true -> Icons.Rounded.Audiotrack
                                        message.attachmentMimeType?.startsWith("video/") == true -> Icons.Rounded.Videocam
                                        else -> Icons.Rounded.AttachFile
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Adjunto (${message.attachmentMimeType ?: "multimedia"})",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    Text(
                        text = message.text,
                        color = if (palette.isDark) palette.textPrimary else Color.White,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = timeText,
                        color = if (palette.isDark) palette.textSecondary.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )
                }
            }
        } else {
            val context = LocalContext.current
            LiquidGlassCard(
                cornerRadius = 20.dp,
                tier = LumaGlassTier.CARD,
                strong = !message.isError,
                enableBackdropBlur = false,
                modifier = Modifier
                    .widthIn(max = 328.dp)
                    .then(
                        if (message.isError) {
                            Modifier.border(
                                BorderStroke(1.dp, palette.danger.copy(alpha = 0.65f)),
                                RoundedCornerShape(20.dp)
                            )
                        } else Modifier
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.isError) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.danger,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            LumaAiLogoMark(size = 18.dp, glowPhase = 0.5f)
                        }
                        Text(
                            text = when {
                                message.isError -> "No se pudo completar"
                                message.isStreaming -> "${LumaAiConstants.ASSISTANT_NAME} · Escribiendo…"
                                else -> LumaAiConstants.ASSISTANT_NAME
                            },
                            color = if (message.isError) palette.danger else palette.accentSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!message.isError && !message.isStreaming && !message.modelId.isNullOrBlank()) {
                            val shortModel = remember(message.modelId) {
                                LumaAiModelCatalog.findById(message.modelId)?.displayName ?: message.modelId
                            }
                            Text(
                                text = "· $shortModel",
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = timeText,
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    }

                    if (message.toolSummaries.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            message.toolSummaries.forEach { summary ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.accentPrimary.copy(alpha = 0.16f))
                                        .border(
                                            BorderStroke(0.8.dp, palette.accentSecondary.copy(alpha = 0.35f)),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = summary,
                                        color = palette.accentSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    val genImgPath = message.generatedImagePath
                    if (!genImgPath.isNullOrBlank()) {
                        val genFile = remember(genImgPath) { File(genImgPath) }
                        if (genFile.exists()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(genFile)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Imagen generada con Nano Banana 3",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            BorderStroke(1.dp, palette.accentSecondary.copy(alpha = 0.45f)),
                                            RoundedCornerShape(14.dp)
                                        )
                                )
                                Text(
                                    text = "Generado con Gemini Nano Banana 3",
                                    color = palette.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (message.isStreaming) "${message.text} ▍" else message.text,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    if (message.isError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canRetry) {
                                TextButton(
                                    onClick = onRetry,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Reintentar",
                                        color = palette.accentSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            TextButton(
                                onClick = onOpenDiagnostics,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Ver diagnóstico",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LumaAiDiagnosticsSheet(
    uiState: com.xanderai.lumaplayer.data.ai.LumaAiUiState,
    onDismiss: () -> Unit,
    onTestConnection: () -> Unit,
    onRefreshAppCheck: () -> Unit,
    onClearHistory: () -> Unit,
    onBuildReport: () -> String
) {
    val palette = LocalLumaPalette.current
    val clipboard = LocalClipboardManager.current
    val dateTimeFormatter = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
    var copiedReport by remember { mutableStateOf(false) }

    LaunchedEffect(copiedReport) {
        if (copiedReport) {
            delay(2200)
            copiedReport = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.backgroundMid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Diagnóstico de Luma AI",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Registro técnico saneado (sin tokens ni contenido privado)",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
                if (uiState.diagnosticLogs.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Limpiar", color = palette.danger, fontSize = 12.sp)
                    }
                }
            }

            // Resumen de configuración y latencia actual
            LiquidGlassCard(
                tier = LumaGlassTier.CARD,
                cornerRadius = 16.dp,
                enableBackdropBlur = false,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Modelo: ${uiState.activeModelId} · Thinking: LOW · Variante: ${BuildConfig.BUILD_TYPE}",
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "App Check (${LumaAppCheckInstaller.providerName}): ${uiState.liveAppCheckStatus ?: "Verificando…"}",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onRefreshAppCheck,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Actualizar estado App Check",
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (uiState.lastResponseDurationMs != null || uiState.lastFirstTokenMs != null) {
                        Text(
                            text = "Última respuesta OK: ${uiState.lastResponseDurationMs ?: "-"} ms · Primer fragmento: ${uiState.lastFirstTokenMs ?: "-"} ms",
                            color = palette.accentSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Botones de acción: Probar conexión + Copiar informe
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTestConnection,
                    enabled = !uiState.isRunningConnectionTest && !uiState.isGenerating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (uiState.isRunningConnectionTest) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Probando…", fontSize = 12.sp)
                    } else {
                        Text("Probar conexión", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(onBuildReport()))
                        copiedReport = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.glassSurfaceStrong,
                        contentColor = palette.textPrimary
                    ),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = if (copiedReport) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (copiedReport) "Informe copiado" else "Copiar informe",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Contenido desplazable: Prueba de conexión + Último error + Historial (máx 20)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.lastConnectionTest?.let { testRec ->
                    item(key = "conn_test_card") {
                        DiagnosticRecordCard(
                            title = if (testRec.succeeded) {
                                "Prueba de conexión (sin herramientas): OK"
                            } else {
                                "Prueba de conexión (sin herramientas): ERROR"
                            },
                            record = testRec,
                            formattedTime = dateTimeFormatter.format(Date(testRec.timestampMs))
                        )
                    }
                }

                val latestError = uiState.diagnosticLogs.firstOrNull()
                if (latestError == null) {
                    item(key = "no_errors_card") {
                        LiquidGlassCard(
                            tier = LumaGlassTier.ROW,
                            cornerRadius = 14.dp,
                            enableBackdropBlur = false,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No hay errores registrados recientemente.",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                } else {
                    item(key = "latest_error_header") {
                        Text(
                            text = "Último error registrado",
                            color = palette.danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    item(key = "latest_error_${latestError.id}") {
                        DiagnosticRecordCard(
                            title = "${latestError.operation} · ${latestError.httpStatusCode?.let { "HTTP $it" } ?: (latestError.exceptionType?.substringAfterLast('.') ?: "Error")}",
                            record = latestError,
                            formattedTime = dateTimeFormatter.format(Date(latestError.timestampMs)),
                            highlightError = true
                        )
                    }

                    if (uiState.diagnosticLogs.size > 1) {
                        item(key = "history_header") {
                            Text(
                                text = "Historial reciente (${uiState.diagnosticLogs.size}/20)",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(
                            items = uiState.diagnosticLogs.drop(1),
                            key = { "hist_${it.id}" }
                        ) { rec ->
                            DiagnosticRecordCard(
                                title = "${rec.operation} · ${rec.httpStatusCode?.let { "HTTP $it" } ?: (rec.exceptionType?.substringAfterLast('.') ?: "Error")}",
                                record = rec,
                                formattedTime = dateTimeFormatter.format(Date(rec.timestampMs))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRecordCard(
    title: String,
    record: LumaAiDiagnosticRecord,
    formattedTime: String,
    highlightError: Boolean = false
) {
    val palette = LocalLumaPalette.current
    val accent = if (record.succeeded) palette.accentSecondary else palette.danger

    LiquidGlassCard(
        tier = LumaGlassTier.ROW,
        cornerRadius = 14.dp,
        enableBackdropBlur = false,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlightError && !record.succeeded) {
                    Modifier.border(
                        BorderStroke(1.dp, palette.danger.copy(alpha = 0.6f)),
                        RoundedCornerShape(14.dp)
                    )
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formattedTime,
                    color = palette.textMuted,
                    fontSize = 10.sp
                )
            }
            Text(
                text = "Modelo: ${record.modelId} · Thinking: ${record.thinkingLevel} · Compilación: ${record.buildType}",
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Text(
                text = "App Check: ${record.appCheckStatus}" +
                    (record.appCheckProvider.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                color = palette.textSecondary,
                fontSize = 11.sp
            )
            Text(
                text = "Duración: ${record.elapsedMs} ms" +
                    (record.firstTokenMs?.let { " · Primer fragmento: $it ms" } ?: "") +
                    (record.httpStatusCode?.let { " · HTTP $it" } ?: ""),
                color = palette.textMuted,
                fontSize = 11.sp
            )
            record.summaryNote?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    color = palette.textPrimary,
                    fontSize = 11.sp
                )
            }
            record.exceptionType?.takeIf { it.isNotBlank() }?.let { exType ->
                Text(
                    text = "Excepción: $exType",
                    color = palette.textPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            record.exceptionMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = "Detalle: $msg",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            record.rootCauseType?.takeIf { it.isNotBlank() }?.let { rcType ->
                Text(
                    text = "Causa raíz: $rcType" +
                        (record.rootCauseMessage?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""),
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun LumaAiGeneratingBubble(
    statusLabel: String,
    animateDots: Boolean,
    onStop: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val transition = rememberInfiniteTransition(label = "luma_ai_thinking")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dots_phase"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        LiquidGlassCard(
            cornerRadius = 18.dp,
            tier = LumaGlassTier.ROW,
            enableBackdropBlur = false
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LumaAiLogoMark(size = 18.dp, glowPhase = (phase / 3f))
                Text(
                    text = statusLabel,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 0..2) {
                        val activeAlpha = if (!animateDots) {
                            0.75f
                        } else {
                            val dist = abs(phase - i)
                            (1f - (dist.coerceAtMost(1.2f) / 1.2f) * 0.65f).coerceIn(0.3f, 1f)
                        }
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .graphicsLayer { alpha = activeAlpha }
                                .clip(CircleShape)
                                .background(palette.accentSecondary)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Detener",
                    color = palette.danger,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onStop)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LumaAiModelSelectorSheet(
    activeModelId: String,
    imageSpecialistEnabled: Boolean,
    onSelectPrimaryModel: (String) -> Unit,
    onToggleImageSpecialist: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val selectableModels = remember { LumaAiModelCatalog.selectablePrimaryModels }
    val nonPrimaryModels = remember { LumaAiModelCatalog.nonPrimaryModels }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.backgroundMid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Modelos y Arquitectura Luma AI",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Matriz verificada con Firebase AI Logic y Gemini API",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Cerrar", color = palette.accentSecondary, fontSize = 12.sp)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Arquitectura multimodelo: Comprensión vs Generación
                item(key = "multimodel_architecture_card") {
                    LiquidGlassCard(
                        tier = LumaGlassTier.CARD,
                        cornerRadius = 18.dp,
                        enableBackdropBlur = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Arquitectura Multimodelo",
                                        color = palette.accentSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "El modelo principal conversa, analiza imágenes/audio/vídeo adjuntos y ejecuta LumaNativeToolExecutor y plugins. La generación de imágenes se delega a un motor especializado.",
                                        color = palette.textSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.glassSurface.copy(alpha = 0.45f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Especialista de imagen (Nano Banana 3)",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Herramienta creative_generate_image · Requiere plan Blaze en Firebase",
                                        color = palette.textMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                Switch(
                                    checked = imageSpecialistEnabled,
                                    onCheckedChange = onToggleImageSpecialist,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = palette.accentPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                // Sección 1: Modelos principales seleccionables
                item(key = "header_selectable_primary") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Asistentes principales compatibles (${selectableModels.size})",
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Cumplen conversación, Function Calling con Luma, multi-turno y streaming.",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                items(
                    items = selectableModels,
                    key = { "primary_${it.id}" }
                ) { spec ->
                    ModelCompatibilityCard(
                        spec = spec,
                        isSelected = spec.id == activeModelId,
                        onSelect = { onSelectPrimaryModel(spec.id) }
                    )
                }

                // Sección 2: Modelos no seleccionables como principal
                item(key = "header_non_primary") {
                    Column(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Especializados o no compatibles como principal (${nonPrimaryModels.size})",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Visibles en la matriz de compatibilidad, bloqueados como asistente principal.",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }

                items(
                    items = nonPrimaryModels,
                    key = { "non_primary_${it.id}" }
                ) { spec ->
                    ModelCompatibilityCard(
                        spec = spec,
                        isSelected = false,
                        onSelect = null
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCompatibilityCard(
    spec: LumaAiModelSpec,
    isSelected: Boolean,
    onSelect: (() -> Unit)?
) {
    val palette = LocalLumaPalette.current
    val selectable = spec.isSelectableAsPrimary && onSelect != null

    LiquidGlassCard(
        tier = if (isSelected) LumaGlassTier.CARD else LumaGlassTier.ROW,
        cornerRadius = 16.dp,
        strong = isSelected,
        enableBackdropBlur = false,
        onClick = if (selectable) onSelect else null,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                when {
                    isSelected -> Modifier.border(
                        BorderStroke(1.2.dp, palette.accentSecondary.copy(alpha = 0.85f)),
                        RoundedCornerShape(16.dp)
                    )
                    !selectable -> Modifier.border(
                        BorderStroke(0.8.dp, palette.textMuted.copy(alpha = 0.25f)),
                        RoundedCornerShape(16.dp)
                    )
                    else -> Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when {
                        isSelected -> Icons.Rounded.CheckCircle
                        selectable -> Icons.Rounded.AutoAwesome
                        spec.role == LumaAiModelRole.IMAGE_SPECIALIST -> Icons.Rounded.Image
                        else -> Icons.Rounded.Lock
                    },
                    contentDescription = null,
                    tint = when {
                        isSelected -> palette.accentSecondary
                        selectable -> palette.textSecondary
                        else -> palette.textMuted
                    },
                    modifier = Modifier.size(18.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.displayName,
                        color = if (selectable) palette.textPrimary else palette.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${spec.id} · ${spec.tierLabel}",
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (spec.billingRequired) {
                                palette.danger.copy(alpha = 0.16f)
                            } else {
                                palette.accentPrimary.copy(alpha = 0.18f)
                            }
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (spec.billingRequired) "Blaze / Pago" else "Nivel gratuito",
                        color = if (spec.billingRequired) palette.danger else palette.accentSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = spec.summary,
                color = palette.textSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )

            // Matriz de capacidades verificadas
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CapabilityBadge("Conversación", spec.supportsConversation)
                CapabilityBadge("Function Calling", spec.supportsFunctionCalling)
                CapabilityBadge("Multi-turno", spec.supportsMultiTurnTools)
                CapabilityBadge("Streaming", spec.supportsStreaming)
                CapabilityBadge("Imagen IN", spec.supportsImageInput)
                CapabilityBadge("Audio IN", spec.supportsAudioInput)
                CapabilityBadge("Vídeo IN", spec.supportsVideoInput)
                CapabilityBadge("Genera imagen", spec.supportsImageGeneration)
            }

            Text(
                text = spec.billingNote,
                color = palette.textMuted,
                fontSize = 10.sp
            )

            spec.blockedPrimaryReason?.let { reason ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.danger.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = palette.danger,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Bloqueado como principal: $reason",
                        color = palette.textPrimary,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            if (spec.knownLimitations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    spec.knownLimitations.forEach { limit ->
                        Text(
                            text = "• $limit",
                            color = palette.textMuted,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityBadge(
    label: String,
    supported: Boolean
) {
    val palette = LocalLumaPalette.current
    val bg = if (supported) {
        palette.accentPrimary.copy(alpha = 0.18f)
    } else {
        palette.glassSurface.copy(alpha = 0.35f)
    }
    val borderColor = if (supported) {
        palette.accentSecondary.copy(alpha = 0.40f)
    } else {
        palette.textMuted.copy(alpha = 0.22f)
    }
    val textColor = if (supported) palette.accentSecondary else palette.textMuted

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(BorderStroke(0.7.dp, borderColor), RoundedCornerShape(7.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = "${if (supported) "✓" else "✕"} $label",
            color = textColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
