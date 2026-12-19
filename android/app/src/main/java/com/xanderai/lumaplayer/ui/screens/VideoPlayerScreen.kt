package com.xanderai.lumaplayer.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.xanderai.lumaplayer.data.model.PlaybackProgress
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.data.model.VideoResizeOption
import com.xanderai.lumaplayer.ui.components.LiquidGlassCard
import com.xanderai.lumaplayer.ui.components.LumaGlassTier
import com.xanderai.lumaplayer.ui.components.formatDuration
import com.xanderai.lumaplayer.ui.components.rememberLumaHaptics
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private enum class VideoHudType { NONE, BRIGHTNESS, VOLUME, SEEK }

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    player: Player?,
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onBack: () -> Unit,
    onMinimizeToAudio: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    resizeOption: VideoResizeOption = VideoResizeOption.FIT,
    onCycleResizeOption: () -> Unit = {},
    isInPipMode: Boolean = false,
    onEnterPip: () -> Unit = {},
    continueAudioInBackground: Boolean = false,
    onPauseAndBack: () -> Unit = onBack
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val context = LocalContext.current
    val activity = context as? Activity

    var controlsVisible by remember { mutableStateOf(true) }
    var isLandscape by remember { mutableStateOf(false) }
    var showVolumeSlider by remember { mutableStateOf(false) }

    // Double-tap seek visual overlay state
    var doubleTapSide by remember { mutableIntStateOf(0) } // -1 = -10s, +1 = +10s
    var doubleTapCounter by remember { mutableIntStateOf(0) }

    // Interactive HUD state for brightness, volume, horizontal seek
    var activeHud by remember { mutableStateOf(VideoHudType.NONE) }
    var hudClearToken by remember { mutableIntStateOf(0) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0.05f..1f } ?: 0.55f
        )
    }
    var volumeLevel by remember(playbackState.volume) { mutableFloatStateOf(playbackState.volume) }
    var previewSeekMs by remember { mutableLongStateOf(0L) }
    var previewDurationMs by remember { mutableLongStateOf(0L) }

    val progress by progressFlow.collectAsState()
    val latestProgress by rememberUpdatedState(progress)
    val latestDurationMs by rememberUpdatedState(
        (progress.durationMs.takeIf { it > 0L } ?: playbackState.durationMs).coerceAtLeast(1L)
    )
    val latestVolume by rememberUpdatedState(volumeLevel)
    val latestBrightness by rememberUpdatedState(brightnessLevel)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    val latestOnSeekBy by rememberUpdatedState(onSeekBy)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)

    DisposableEffect(Unit) {
        val originalBrightness = activity?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = originalBrightness
                win.attributes = lp
            }
        }
    }

    val handleNavigateBack = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (continueAudioInBackground && playbackState.isPlaying) {
            onMinimizeToAudio()
        } else {
            onPauseAndBack()
        }
    }

    BackHandler(enabled = !isInPipMode) {
        handleNavigateBack()
    }

    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            controlsVisible = false
            activeHud = VideoHudType.NONE
            doubleTapSide = 0
        }
    }

    // Auto-hide controls while video is playing
    LaunchedEffect(controlsVisible, playbackState.isPlaying, activeHud, isInPipMode) {
        if (!isInPipMode && controlsVisible && playbackState.isPlaying && activeHud == VideoHudType.NONE) {
            delay(3600L)
            controlsVisible = false
        }
    }

    LaunchedEffect(doubleTapCounter) {
        if (doubleTapCounter > 0) {
            delay(650L)
            doubleTapSide = 0
        }
    }

    LaunchedEffect(hudClearToken) {
        if (hudClearToken > 0) {
            delay(900L)
            activeHud = VideoHudType.NONE
        }
    }

    val targetResizeMode = when (resizeOption) {
        VideoResizeOption.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoResizeOption.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoResizeOption.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = targetResizeMode
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player != player) {
                        view.player = player
                    }
                    if (view.resizeMode != targetResizeMode) {
                        view.resizeMode = targetResizeMode
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Video Gesture Surface (underneath top bar & bottom controls so Sliders/Buttons never conflict)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isInPipMode) {
                        Modifier.pointerInput(effects.videoEffectsEnabled, effects.gestureSensitivity) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (!effects.videoEffectsEnabled) {
                                latestOnTogglePlayPause()
                                return@detectTapGestures
                            }
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                offset.x < w * 0.42f -> {
                                    if (effects.effectiveGestureHaptics) haptics.impact() else haptics.tick()
                                    latestOnSeekBy(-10_000L)
                                    doubleTapSide = -1
                                    doubleTapCounter++
                                }
                                offset.x > w * 0.58f -> {
                                    if (effects.effectiveGestureHaptics) haptics.impact() else haptics.tick()
                                    latestOnSeekBy(10_000L)
                                    doubleTapSide = 1
                                    doubleTapCounter++
                                }
                                else -> {
                                    haptics.tick()
                                    latestOnTogglePlayPause()
                                }
                            }
                        }
                    )
                }
                    } else Modifier
                )
                .then(
                    if (!isInPipMode && effects.videoEffectsEnabled) {
                        Modifier.pointerInput(effects.gestureSensitivity) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val touchSlop = viewConfiguration.touchSlop
                                val startX = down.position.x
                                val isLeftHalf = startX < size.width / 2f
                                val sens = 95f / effects.gestureSensitivity.thresholdPx

                                var accumX = 0f
                                var accumY = 0f
                                var lockedAxis = 0 // 0=undecided, 1=horizontal scrub, 2=vertical brightness/vol
                                var prevPos = down.position
                                val basePosMs = latestProgress.positionMs
                                val totalMs = latestDurationMs
                                val baseBrightness = latestBrightness
                                val baseVolume = latestVolume

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (lockedAxis == 1) {
                                            latestOnSeekTo(previewSeekMs)
                                        }
                                        if (lockedAxis != 0) {
                                            hudClearToken++
                                        }
                                        break
                                    }

                                    val delta = change.position - prevPos
                                    prevPos = change.position
                                    accumX += delta.x
                                    accumY += delta.y

                                    if (lockedAxis == 0) {
                                        if (abs(accumX) > touchSlop && abs(accumX) > abs(accumY) * 1.2f) {
                                            lockedAxis = 1
                                            previewDurationMs = totalMs
                                            previewSeekMs = basePosMs
                                            activeHud = VideoHudType.SEEK
                                        } else if (abs(accumY) > touchSlop && abs(accumY) > abs(accumX) * 1.2f) {
                                            lockedAxis = 2
                                            activeHud = if (isLeftHalf) VideoHudType.BRIGHTNESS else VideoHudType.VOLUME
                                        }
                                    }

                                    if (lockedAxis == 1) {
                                        change.consume()
                                        val maxJumpMs = (totalMs * 0.45f).coerceAtLeast(30_000f).coerceAtMost(180_000f)
                                        val frac = (accumX / size.width.toFloat().coerceAtLeast(1f)) * sens
                                        previewSeekMs = (basePosMs + (frac * maxJumpMs).toLong()).coerceIn(0L, totalMs)
                                    } else if (lockedAxis == 2) {
                                        change.consume()
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val deltaRatio = (-accumY / (h * 0.65f)) * sens
                                        if (isLeftHalf) {
                                            val nextBright = (baseBrightness + deltaRatio).coerceIn(0.05f, 1f)
                                            brightnessLevel = nextBright
                                            activity?.window?.let { win ->
                                                val lp = win.attributes
                                                lp.screenBrightness = nextBright
                                                win.attributes = lp
                                            }
                                        } else {
                                            val nextVol = (baseVolume + deltaRatio).coerceIn(0f, 1f)
                                            volumeLevel = nextVol
                                            latestOnVolumeChange(nextVol)
                                        }
                                    }
                                }
                            }
                        }
                    } else Modifier
                )
        )

        // Double-Tap -10s / +10s Visual Feedback
        AnimatedVisibility(
            visible = !isInPipMode && doubleTapSide != 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (doubleTapSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 36.dp)
        ) {
            LiquidGlassCard(cornerRadius = 24.dp, strong = true, tier = LumaGlassTier.MODAL) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (doubleTapSide < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (doubleTapSide < 0) "-10 s" else "+10 s",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Brightness / Volume / Scrubbing HUD Pill
        AnimatedVisibility(
            visible = !isInPipMode && activeHud != VideoHudType.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 74.dp)
        ) {
            LiquidGlassCard(cornerRadius = 20.dp, strong = true, tier = LumaGlassTier.MODAL) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeHud) {
                        VideoHudType.BRIGHTNESS -> {
                            Icon(Icons.Rounded.BrightnessHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Brillo ${(brightnessLevel * 100).toInt()}%",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        VideoHudType.VOLUME -> {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Volumen ${(volumeLevel * 100).toInt()}%",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        VideoHudType.SEEK -> {
                            Text(
                                text = "${formatDuration(previewSeekMs)} / ${formatDuration(previewDurationMs)}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        VideoHudType.NONE -> Unit
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !isInPipMode && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.65f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
            ) {
                // Top Overlay Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = handleNavigateBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
                        }
                        Text(
                            text = playbackState.currentTitle.ifBlank { "Vídeo" },
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiquidGlassCard(
                            cornerRadius = 14.dp,
                            onClick = {
                                haptics.tick()
                                onCycleResizeOption()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = "Modo de ajuste",
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(resizeOption.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        // Minimize to Background Audio Button
                        LiquidGlassCard(
                            cornerRadius = 14.dp,
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                onMinimizeToAudio()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Minimizar a audio",
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Solo audio", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        LiquidGlassCard(
                            cornerRadius = 14.dp,
                            onClick = {
                                haptics.tick()
                                onEnterPip()
                            }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "Imagen en imagen",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    if (showVolumeSlider) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Volumen", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = playbackState.volume,
                                onValueChange = onVolumeChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = palette.accentSecondary
                                )
                            )
                        }
                    }

                    VideoProgressSection(
                        progressFlow = progressFlow,
                        fallbackDurationMs = playbackState.durationMs,
                        accentSecondary = palette.accentSecondary,
                        onSeekTo = onSeekTo
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showVolumeSlider = !showVolumeSlider }) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = "Volumen", tint = Color.White)
                        }
                        IconButton(onClick = { onSeekBy(-10_000L) }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(palette.accentPrimary)
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir o pausar",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        IconButton(onClick = { onSeekBy(10_000L) }) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        IconButton(onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                        }) {
                            Icon(
                                imageVector = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = "Orientación",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoProgressSection(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long,
    accentSecondary: Color,
    onSeekTo: (Long) -> Unit
) {
    val progress by progressFlow.collectAsState()
    val displayDuration = progress.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val dur = displayDuration.coerceAtLeast(1L)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${formatDuration(progress.positionMs)} / ${formatDuration(displayDuration)}",
            color = Color.White,
            fontSize = 12.sp
        )
    }

    Slider(
        value = (progress.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
        onValueChange = { frac -> onSeekTo((frac * dur).toLong()) },
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = accentSecondary,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
