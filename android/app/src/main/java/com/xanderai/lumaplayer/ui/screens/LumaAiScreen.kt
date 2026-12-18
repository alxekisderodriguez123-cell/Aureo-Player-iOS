package com.xanderai.lumaplayer.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.ai.LumaAiConstants
import com.xanderai.lumaplayer.data.ai.LumaAiMessage
import com.xanderai.lumaplayer.data.ai.LumaAiRepository
import com.xanderai.lumaplayer.data.ai.LumaAiRole
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val STARTER_PROMPTS = listOf(
    "Quiero hablar contigo",
    "Quiero crear música",
    "¿Qué puedo hacer en Luma Player?"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LumaAiScreen(
    repository: LumaAiRepository,
    onBack: () -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by repository.uiState.collectAsState()
    val listState = rememberLazyListState()
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(repository) {
        repository.initialize()
    }

    LaunchedEffect(uiState.messages.size, uiState.isGenerating) {
        val lastIndex = uiState.messages.size + if (uiState.isGenerating) 1 else 0
        if (lastIndex > 0) {
            listState.animateScrollToItem(lastIndex - 1)
        }
    }

    val sendAction: () -> Unit = {
        if (uiState.inputDraft.isNotBlank() && !uiState.isGenerating) {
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

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(palette.accentPrimary, palette.accentSecondary)
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = LumaAiConstants.ASSISTANT_NAME,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = LumaAiConstants.ASSISTANT_NAME,
                    color = palette.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Asistente inteligente de Luma Player",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    haptics.tick()
                    repository.resetConversation()
                },
                enabled = !uiState.isGenerating
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Nueva conversación",
                    tint = if (!uiState.isGenerating) palette.textPrimary else palette.textMuted
                )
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
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 8.dp)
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

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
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
                    }
                )

                // Quick starter suggestions below the initial greeting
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

            if (uiState.isGenerating) {
                item(key = "luma_ai_typing_indicator", contentType = "typing") {
                    LumaAiGeneratingBubble(animateDots = effects.effectiveAnimations)
                }
            }
        }

        // Bottom Input Composer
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
                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.inputDraft,
                    onValueChange = { repository.updateInputDraft(it) },
                    placeholder = {
                        Text(
                            text = "Escribe a Luma AI…",
                            color = palette.textMuted,
                            fontSize = 14.sp
                        )
                    },
                    enabled = !uiState.isGenerating,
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

                val canSend = uiState.inputDraft.isNotBlank() && !uiState.isGenerating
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

@Composable
private fun LumaAiMessageBubble(
    message: LumaAiMessage,
    timeText: String,
    canRetry: Boolean,
    onRetry: () -> Unit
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
                Column(horizontalAlignment = Alignment.End) {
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
            LiquidGlassCard(
                cornerRadius = 20.dp,
                tier = LumaGlassTier.CARD,
                strong = !message.isError,
                enableBackdropBlur = false,
                modifier = Modifier
                    .widthIn(max = 324.dp)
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
                        Icon(
                            imageVector = if (message.isError) Icons.Rounded.WarningAmber else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (message.isError) palette.danger else palette.accentSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (message.isError) "No se pudo completar" else LumaAiConstants.ASSISTANT_NAME,
                            color = if (message.isError) palette.danger else palette.accentSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = timeText,
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = message.text,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    if (canRetry) {
                        Spacer(modifier = Modifier.height(4.dp))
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
                }
            }
        }
    }
}

@Composable
private fun LumaAiGeneratingBubble(animateDots: Boolean) {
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
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = palette.accentSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Luma está pensando",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 0..2) {
                        val activeAlpha = if (!animateDots) {
                            0.75f
                        } else {
                            val dist = kotlin.math.abs(phase - i)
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
            }
        }
    }
}
