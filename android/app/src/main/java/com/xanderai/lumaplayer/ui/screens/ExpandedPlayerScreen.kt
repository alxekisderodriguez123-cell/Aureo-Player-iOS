package com.xanderai.lumaplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xanderai.lumaplayer.data.model.LyricLine
import com.xanderai.lumaplayer.data.model.PlaybackProgress
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.data.model.RepeatMode
import com.xanderai.lumaplayer.data.model.VisualizerMode
import com.xanderai.lumaplayer.playback.AudioVisualizerFrame
import com.xanderai.lumaplayer.ui.components.ArtworkThumbnail
import com.xanderai.lumaplayer.ui.components.AudioVisualizerCanvas
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ExpandedPlayerScreen(
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    visualizerFrameFlow: StateFlow<AudioVisualizerFrame>,
    visualizerMode: VisualizerMode,
    isFavorite: Boolean,
    lyrics: List<LyricLine>,
    ambientColors: Pair<Color, Color>?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onChangeVisualizerMode: (VisualizerMode) -> Unit,
    onSetSleepTimer: (Int) -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()

    var showLyrics by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var coverExpanded by remember { mutableStateOf(false) }
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    var swipeDirection by remember { mutableIntStateOf(1) } // 1 = next (R->L), -1 = prev (L->R)

    // Favorite spring pop state
    var favPulse by remember { mutableStateOf(false) }
    LaunchedEffect(favPulse) {
        if (favPulse) {
            delay(220L)
            favPulse = false
        }
    }

    val animatedSwipeOffset by animateFloatAsState(
        targetValue = swipeOffset,
        animationSpec = if (swipeOffset == 0f) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else tween(1),
        label = "swipe_drag_follow"
    )

    val artScale by animateFloatAsState(
        targetValue = when {
            !effects.effectiveArtworkMotion -> 1f
            playbackState.isPlaying -> 1.025f
            else -> 0.955f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "artwork_scale"
    )

    val favScale by animateFloatAsState(
        targetValue = if (favPulse && effects.effectiveAnimations) 1.32f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "fav_heart_scale"
    )

    val shuffleScale by animateFloatAsState(
        targetValue = if (playbackState.shuffleEnabled && effects.effectiveAnimations) 1.14f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "shuffle_scale"
    )

    val repeatRotation by animateFloatAsState(
        targetValue = when (playbackState.repeatMode) {
            RepeatMode.OFF -> 0f
            RepeatMode.ALL -> 180f
            RepeatMode.ONE -> 360f
        },
        animationSpec = tween(durationMillis = effects.duration(340), easing = FastOutSlowInEasing),
        label = "repeat_rotation"
    )

    val targetGlow = if (effects.effectiveDynamicBg && ambientColors != null) {
        ambientColors.first
    } else palette.accentGlow
    val animatedGlowColor by animateColorAsState(
        targetValue = targetGlow,
        animationSpec = tween(durationMillis = effects.duration(1100)),
        label = "player_ambient_glow"
    )

    val infinitePulse = rememberInfiniteTransition(label = "play_aura_transition")
    val playPulse by infinitePulse.animateFloat(
        initialValue = 1f,
        targetValue = if (playbackState.isPlaying && effects.effectiveAnimations && effects.effectiveLighting) 1.12f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = AnimationRepeatMode.Reverse
        ),
        label = "play_aura_pulse"
    )

    val playButtonInteraction = remember { MutableInteractionSource() }
    val playButtonPressed by playButtonInteraction.collectIsPressedAsState()
    val playPressScale by animateFloatAsState(
        targetValue = if (playButtonPressed && effects.effectiveAnimations) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "play_btn_press"
    )

    val gestureThreshold = effects.gestureSensitivity.thresholdPx

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                haptics.tick()
                onCollapse()
            }) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Minimizar reproductor",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    fadeIn(tween(effects.duration(180))) togetherWith fadeOut(tween(effects.duration(140)))
                },
                label = "player_header_title"
            ) { lyricsOpen ->
                Text(
                    text = if (lyricsOpen) "Letra de la canción" else "Reproduciendo ahora",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = {
                haptics.tick()
                showLyrics = !showLyrics
            }) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = "Mostrar letra",
                    tint = if (showLyrics) palette.accentSecondary else palette.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (showLyrics) {
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                cornerRadius = 26.dp,
                strong = true,
                tier = LumaGlassTier.MODAL
            ) {
                if (lyrics.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No se encontró letra local (.lrc) ni etiqueta incrustada para esta pista.",
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    ExpandedLyricsList(
                        lyrics = lyrics,
                        progressFlow = progressFlow,
                        onSeekTo = { timeMs ->
                            haptics.tick()
                            onSeekTo(timeMs)
                        }
                    )
                }
            }
        } else {
            // Protagonist Artwork with ambient halo, directional horizontal swipe-to-skip & expand on tap
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(playbackState.currentMediaId, gestureThreshold) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeOffset = 0f },
                            onDragEnd = {
                                if (swipeOffset < -gestureThreshold) {
                                    swipeDirection = 1
                                    haptics.impact()
                                    onNext()
                                } else if (swipeOffset > gestureThreshold) {
                                    swipeDirection = -1
                                    haptics.impact()
                                    onPrevious()
                                }
                                swipeOffset = 0f
                            },
                            onDragCancel = { swipeOffset = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                swipeOffset = (swipeOffset + dragAmount).coerceIn(-360f, 360f)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (effects.effectiveLighting) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedGlowColor.copy(alpha = if (playbackState.isPlaying) 0.42f else 0.24f),
                                    Color.Transparent
                                ),
                                radius = size.minDimension * 0.56f
                            ),
                            radius = size.minDimension * 0.56f
                        )
                    }
                }

                AnimatedContent(
                    targetState = Triple(
                        playbackState.currentMediaId,
                        playbackState.currentArtUri,
                        playbackState.currentTitle
                    ),
                    transitionSpec = {
                        val dur = effects.duration(340)
                        if (!effects.effectiveAnimations) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (slideInHorizontally(tween(dur, easing = FastOutSlowInEasing)) { width ->
                                if (swipeDirection >= 0) width / 2 else -width / 2
                            } + fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.92f))
                                .togetherWith(
                                    slideOutHorizontally(tween(dur, easing = FastOutSlowInEasing)) { width ->
                                        if (swipeDirection >= 0) -width / 2 else width / 2
                                    } + fadeOut(tween(dur - 40)) + scaleOut(tween(dur), targetScale = 0.90f)
                                )
                        }
                    },
                    label = "artwork_directional_transition"
                ) { (_, artUri, title) ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                translationX = animatedSwipeOffset
                                rotationZ = animatedSwipeOffset * 0.016f
                                scaleX = artScale
                                scaleY = artScale
                                alpha = (1f - kotlin.math.abs(animatedSwipeOffset) / 680f).coerceIn(0.65f, 1f)
                            }
                            .shadow(
                                elevation = if (effects.effectiveLighting) 30.dp else 10.dp,
                                shape = RoundedCornerShape(30.dp),
                                ambientColor = animatedGlowColor,
                                spotColor = animatedGlowColor
                            )
                            .clip(RoundedCornerShape(30.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.tick()
                                coverExpanded = true
                            }
                    ) {
                        ArtworkThumbnail(
                            artUri = artUri,
                            title = title,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 30.dp,
                            targetSizeDp = 320.dp,
                            enableCrossfade = true
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Ampliar portada",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Real-time Audio Visualizer + Mode Toggle on tap (respects battery-saver toggle)
            if (effects.effectiveVisualizer) {
                LiquidGlassCard(
                    cornerRadius = 18.dp,
                    tier = LumaGlassTier.CARD,
                    onClick = {
                        haptics.tick()
                        val modes = VisualizerMode.entries
                        val next = modes[(modes.indexOf(visualizerMode) + 1) % modes.size]
                        onChangeVisualizerMode(next)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        ExpandedAudioVisualizer(
                            visualizerFrameFlow = visualizerFrameFlow,
                            mode = visualizerMode,
                            isPlaying = playbackState.isPlaying,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            text = visualizerMode.label,
                            color = palette.textMuted,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 2.dp)
                        )
                    }
                }
            } else {
                LiquidGlassCard(
                    cornerRadius = 16.dp,
                    tier = LumaGlassTier.ROW,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "  Visualizador desactivado (modo ahorro)",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Animated Title & Artist
        AnimatedContent(
            targetState = Pair(playbackState.currentTitle, playbackState.currentSubtitle),
            transitionSpec = {
                val dur = effects.duration(260)
                if (!effects.effectiveAnimations) {
                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                } else {
                    (slideInVertically(tween(dur)) { it / 4 } + fadeIn(tween(dur)))
                        .togetherWith(slideOutVertically(tween(dur)) { -it / 4 } + fadeOut(tween(dur / 2)))
                }
            },
            label = "track_title_transition"
        ) { (title, subtitle) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.ifBlank { "Sin pista seleccionada" },
                    color = palette.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle.ifBlank { "Luma Player" },
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        ExpandedSeekBarSection(
            progressFlow = progressFlow,
            fallbackDurationMs = playbackState.durationMs,
            onSeekTo = onSeekTo
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Main Playback Controls with fluid transitions & haptics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptics.tick()
                    onToggleShuffle()
                },
                modifier = Modifier.graphicsLayer {
                    scaleX = shuffleScale
                    scaleY = shuffleScale
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Reproducción aleatoria",
                    tint = if (playbackState.shuffleEnabled) palette.accentSecondary else palette.textMuted
                )
            }

            IconButton(
                onClick = {
                    swipeDirection = -1
                    haptics.tick()
                    onPrevious()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Canción anterior",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            Box(contentAlignment = Alignment.Center) {
                if (effects.effectiveLighting) {
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .graphicsLayer {
                                scaleX = playPulse
                                scaleY = playPulse
                            }
                            .clip(CircleShape)
                            .background(animatedGlowColor.copy(alpha = if (playbackState.isPlaying) 0.30f else 0.12f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .graphicsLayer {
                            scaleX = playPressScale
                            scaleY = playPressScale
                        }
                        .shadow(18.dp, CircleShape, ambientColor = animatedGlowColor, spotColor = animatedGlowColor)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary))
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .clickable(
                            interactionSource = playButtonInteraction,
                            indication = null
                        ) {
                            haptics.impact()
                            onTogglePlayPause()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = playbackState.isPlaying,
                        transitionSpec = {
                            (scaleIn(tween(effects.duration(170)), initialScale = 0.72f) + fadeIn(tween(effects.duration(140))))
                                .togetherWith(scaleOut(tween(effects.duration(120))) + fadeOut(tween(effects.duration(120))))
                        },
                        label = "player_play_pause_icon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir o pausar",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = {
                    swipeDirection = 1
                    haptics.tick()
                    onNext()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Siguiente canción",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = {
                    haptics.tick()
                    onCycleRepeat()
                },
                modifier = Modifier.graphicsLayer {
                    rotationZ = repeatRotation
                }
            ) {
                Icon(
                    imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else Icons.Rounded.Repeat,
                    contentDescription = "Repetir",
                    tint = if (playbackState.repeatMode != RepeatMode.OFF) palette.accentSecondary else palette.textMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
            Slider(
                value = playbackState.volume,
                onValueChange = onVolumeChange,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = palette.accentPrimary,
                    inactiveTrackColor = palette.glassSubtleBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(20.dp))
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick Actions Row (Timer, Animated Favorite, Quick Queue Access, Equalizer)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            GlassActionButton(
                icon = Icons.Rounded.Timer,
                label = if (playbackState.sleepTimer.active) {
                    "${(playbackState.sleepTimer.remainingSeconds / 60) + 1}m"
                } else null,
                active = playbackState.sleepTimer.active,
                onClick = {
                    haptics.tick()
                    showTimerDialog = true
                }
            )
            GlassActionButton(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                active = isFavorite,
                iconScale = favScale,
                onClick = {
                    favPulse = true
                    haptics.impact()
                    onToggleFavorite()
                }
            )
            GlassActionButton(
                icon = Icons.Rounded.QueueMusic,
                label = playbackState.queue.takeIf { it.isNotEmpty() }?.size?.toString(),
                active = false,
                onClick = {
                    haptics.tick()
                    onOpenQueue()
                }
            )
            GlassActionButton(
                icon = Icons.Rounded.Equalizer,
                active = false,
                onClick = {
                    haptics.tick()
                    onOpenEqualizer()
                }
            )
        }
    }

    // Expanded Full-View Artwork Modal
    if (coverExpanded) {
        Dialog(
            onDismissRequest = { coverExpanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable { coverExpanded = false }
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ArtworkThumbnail(
                        artUri = playbackState.currentArtUri,
                        title = playbackState.currentTitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .shadow(28.dp, RoundedCornerShape(32.dp), ambientColor = animatedGlowColor),
                        cornerRadius = 32.dp,
                        targetSizeDp = 360.dp,
                        enableCrossfade = true
                    )
                    Text(
                        text = playbackState.currentTitle,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = playbackState.currentSubtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    LiquidGlassCard(
                        cornerRadius = 20.dp,
                        tier = LumaGlassTier.MODAL,
                        onClick = { coverExpanded = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Cerrar vista", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            active = playbackState.sleepTimer.active,
            remainingSeconds = playbackState.sleepTimer.remainingSeconds,
            onSelectMinutes = { mins ->
                haptics.impact()
                onSetSleepTimer(mins)
                showTimerDialog = false
            },
            onDismiss = { showTimerDialog = false }
        )
    }
}

@Composable
private fun GlassActionButton(
    icon: ImageVector,
    active: Boolean,
    label: String? = null,
    iconScale: Float = 1f,
    onClick: () -> Unit
) {
    val palette = LocalLumaPalette.current
    LiquidGlassCard(
        cornerRadius = 24.dp,
        strong = active,
        tier = LumaGlassTier.CARD,
        onClick = onClick,
        modifier = Modifier.size(50.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) palette.accentSecondary else palette.textPrimary,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            )
            if (label != null) {
                Text(
                    text = label,
                    color = palette.accentSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
fun SleepTimerDialog(
    active: Boolean,
    remainingSeconds: Long,
    onSelectMinutes: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Temporizador de apagado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (active) {
                    Text("Tiempo restante: ${formatDuration(remainingSeconds * 1000L)}")
                }
                listOf(10, 15, 30, 45, 60).forEach { mins ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMinutes(mins) }
                            .padding(10.dp)
                    ) {
                        Text("$mins minutos", fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            if (active) {
                TextButton(onClick = { onSelectMinutes(0) }) {
                    Text("Desactivar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun ExpandedAudioVisualizer(
    visualizerFrameFlow: StateFlow<AudioVisualizerFrame>,
    mode: VisualizerMode,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val frame by visualizerFrameFlow.collectAsState()
    AudioVisualizerCanvas(
        frame = frame,
        mode = mode,
        isPlaying = isPlaying,
        modifier = modifier
    )
}

@Composable
private fun ExpandedSeekBarSection(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val palette = LocalLumaPalette.current
    val progress by progressFlow.collectAsState()
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val totalMs = (progress.durationMs.takeIf { it > 0L } ?: fallbackDurationMs).coerceAtLeast(1L)
    val liveSliderPos = if (isSeeking) seekFraction else {
        (progress.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    Slider(
        value = liveSliderPos,
        onValueChange = { frac ->
            isSeeking = true
            seekFraction = frac
        },
        onValueChangeFinished = {
            onSeekTo((seekFraction * totalMs).toLong())
            isSeeking = false
        },
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = palette.accentSecondary,
            inactiveTrackColor = palette.glassSubtleBorder
        ),
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val displayMs = if (isSeeking) (seekFraction * totalMs).toLong() else progress.positionMs
        Text(formatDuration(displayMs), color = palette.textMuted, fontSize = 12.sp)
        Text(formatDuration(totalMs.takeIf { fallbackDurationMs > 0L || progress.durationMs > 0L } ?: 0L), color = palette.textMuted, fontSize = 12.sp)
    }
}

@Composable
private fun ExpandedLyricsList(
    lyrics: List<LyricLine>,
    progressFlow: StateFlow<PlaybackProgress>,
    onSeekTo: (Long) -> Unit
) {
    val palette = LocalLumaPalette.current
    val progress by progressFlow.collectAsState()
    val activeIdx = lyrics.indexOfLast { it.timeMs <= progress.positionMs }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(
            items = lyrics,
            key = { idx, line -> "${idx}_${line.timeMs}" },
            contentType = { _, _ -> "lyric_line" }
        ) { idx, line ->
            val isCurrent = idx == activeIdx
            Text(
                text = line.text,
                color = if (isCurrent) palette.accentSecondary else palette.textMuted,
                fontSize = if (isCurrent) 20.sp else 16.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeekTo(line.timeMs) }
            )
        }
    }
}
