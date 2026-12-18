package com.xanderai.lumaplayer.ui.components

import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.xanderai.lumaplayer.data.model.PlaybackProgress
import com.xanderai.lumaplayer.data.model.PlaybackUiState
import com.xanderai.lumaplayer.data.model.VisualizerMode
import com.xanderai.lumaplayer.playback.AudioVisualizerFrame
import com.xanderai.lumaplayer.ui.theme.LocalLumaBackdropLayer
import com.xanderai.lumaplayer.ui.theme.LocalLumaContentLayer
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class LumaGlassTier(
    val baseBlurDp: Float,
    val frostAlphaBoost: Float,
    val shadowDp: Float
) {
    ROW(baseBlurDp = 0f, frostAlphaBoost = 0f, shadowDp = 0f),
    CARD(baseBlurDp = 18f, frostAlphaBoost = 0.04f, shadowDp = 10f),
    DOCK(baseBlurDp = 28f, frostAlphaBoost = 0.08f, shadowDp = 16f),
    MODAL(baseBlurDp = 34f, frostAlphaBoost = 0.12f, shadowDp = 22f)
}

class LumaHapticsController(
    private val view: View,
    private val composeHaptic: HapticFeedback,
    private val enabled: Boolean
) {
    fun tick() {
        if (!enabled) return
        if (!view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
            composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun impact() {
        if (!enabled) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        if (!view.performHapticFeedback(constant)) {
            composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun heavy() {
        if (!enabled) return
        composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberLumaHaptics(): LumaHapticsController {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val effects = LocalLumaEffects.current
    val enabled = effects.hapticsEnabled && !effects.batterySaverMode
    return remember(view, haptic, enabled) {
        LumaHapticsController(view, haptic, enabled)
    }
}

@Composable
fun LumaBackdrop(
    customBackgroundPath: String? = null,
    backgroundBlur: Float = 0.35f,
    backgroundDim: Float = 0.42f,
    backgroundBrightness: Float = 1.0f,
    ambientColors: Pair<Color, Color>? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val context = LocalContext.current
    val backdropLayer = rememberGraphicsLayer()

    val transition = rememberInfiniteTransition(label = "luma_waves")
    val driftState = transition.animateFloat(
        initialValue = 0f,
        targetValue = if (effects.effectiveDynamicBg && effects.effectiveAnimations) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    val targetOrbA = if (effects.effectiveDynamicBg && ambientColors != null) {
        ambientColors.first.copy(alpha = if (palette.isDark) 0.44f else 0.30f)
    } else {
        palette.orbOne
    }
    val targetOrbB = if (effects.effectiveDynamicBg && ambientColors != null) {
        ambientColors.second.copy(alpha = if (palette.isDark) 0.38f else 0.26f)
    } else {
        palette.orbTwo
    }

    val animatedOrbAState = animateColorAsState(
        targetValue = targetOrbA,
        animationSpec = tween(durationMillis = effects.duration(1150)),
        label = "orb_a_color"
    )
    val animatedOrbBState = animateColorAsState(
        targetValue = targetOrbB,
        animationSpec = tween(durationMillis = effects.duration(1250)),
        label = "orb_b_color"
    )

    val bgFile = remember(customBackgroundPath) {
        customBackgroundPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }
    val bgGradientBrush = remember(palette.backgroundTop, palette.backgroundMid, palette.backgroundBottom) {
        Brush.verticalGradient(
            colors = listOf(
                palette.backgroundTop,
                palette.backgroundMid,
                palette.backgroundBottom
            )
        )
    }
    val brightnessFilter = remember(backgroundBrightness) {
        ColorFilter.colorMatrix(
            ColorMatrix().apply {
                setToScale(backgroundBrightness, backgroundBrightness, backgroundBrightness, 1f)
            }
        )
    }
    val bgImageRequest = remember(context, bgFile, effects.effectiveAnimations) {
        bgFile?.let {
            ImageRequest.Builder(context)
                .data(it)
                .crossfade(effects.effectiveAnimations)
                .allowRgb565(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 0: Recorded live backdrop (photo + animated color orbs) used for real card blur refraction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    backdropLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(backdropLayer)
                }
                .background(bgGradientBrush)
        ) {
            if (bgImageRequest != null) {
                AsyncImage(
                    model = bgImageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = brightnessFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (backgroundBlur > 0.02f && !effects.batterySaverMode) {
                                Modifier.blur((backgroundBlur * 30f).dp)
                            } else Modifier
                        )
                )
                val dimColor = remember(palette.isDark, backgroundDim) {
                    if (palette.isDark) {
                        Color.Black.copy(alpha = backgroundDim.coerceIn(0.08f, 0.88f))
                    } else {
                        Color.White.copy(alpha = (backgroundDim * 0.72f).coerceIn(0.05f, 0.75f))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(dimColor)
                )
            }

            if (effects.effectiveDynamicBg) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val drift = driftState.value
                    val orbA = animatedOrbAState.value
                    val orbB = animatedOrbBState.value
                    val w = size.width
                    val h = size.height
                    val centerA = Offset(w * (0.20f + drift * 0.24f), h * 0.16f)
                    val radiusA = w * 0.78f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbA, Color.Transparent),
                            center = centerA,
                            radius = radiusA
                        ),
                        center = centerA,
                        radius = radiusA
                    )
                    val centerB = Offset(w * (0.84f - drift * 0.2f), h * 0.74f)
                    val radiusB = w * 0.82f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbB, Color.Transparent),
                            center = centerB,
                            radius = radiusB
                        ),
                        center = centerB,
                        radius = radiusB
                    )
                }
            }
        }

        CompositionLocalProvider(LocalLumaBackdropLayer provides backdropLayer) {
            content()
        }
    }
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    strong: Boolean = false,
    tier: LumaGlassTier = LumaGlassTier.CARD,
    useContentBackdrop: Boolean = (tier == LumaGlassTier.DOCK || tier == LumaGlassTier.MODAL),
    enableBackdropBlur: Boolean = (tier == LumaGlassTier.DOCK || tier == LumaGlassTier.MODAL || strong),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val backdropLayer = if (!enableBackdropBlur) {
        null
    } else if (useContentBackdrop) {
        LocalLumaContentLayer.current ?: LocalLumaBackdropLayer.current
    } else {
        LocalLumaBackdropLayer.current
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val blurDp = (tier.baseBlurDp * effects.effectiveBlurLevel).coerceAtLeast(0f)
    val canRealBlur = enableBackdropBlur && backdropLayer != null && blurDp >= 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val bgBrush = remember(palette, strong, tier) {
        val topAlphaBoost = if (strong) 0.10f else tier.frostAlphaBoost
        val legacyBoost = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 0.14f else 0f
        val topGlass = if (strong) {
            palette.glassSurfaceStrong.copy(
                alpha = (palette.glassSurfaceStrong.alpha + legacyBoost).coerceAtMost(0.95f)
            )
        } else {
            palette.glassSurface.copy(
                alpha = (palette.glassSurface.alpha + topAlphaBoost + legacyBoost).coerceAtMost(0.94f)
            )
        }
        val bottomGlass = palette.glassSurface.copy(
            alpha = (palette.glassSurface.alpha + legacyBoost * 0.6f).coerceAtMost(0.92f)
        )
        Brush.verticalGradient(colors = listOf(topGlass, bottomGlass))
    }

    val specularBrush = remember(palette, effects.effectiveLighting) {
        if (effects.effectiveLighting) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (palette.isDark) 0.22f else 0.56f),
                    Color.White.copy(alpha = if (palette.isDark) 0.04f else 0.14f),
                    Color.Transparent,
                    palette.accentSecondary.copy(alpha = if (palette.isDark) 0.09f else 0.10f)
                )
            )
        } else {
            null
        }
    }

    val borderStroke = remember(palette, effects.effectiveLighting) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.glassHighlightBorder.copy(alpha = if (effects.effectiveLighting) 0.85f else 0.4f),
                    palette.glassSubtleBorder,
                    palette.accentSecondary.copy(alpha = if (effects.effectiveLighting) 0.34f else 0.16f)
                )
            )
        )
    }

    val shadowElevation = if (effects.effectiveLighting && tier.shadowDp > 0f) {
        (tier.shadowDp * (if (palette.isDark) 1f else 0.7f)).dp
    } else 0.dp

    val interactionSource = if (onClick != null && effects.effectiveAnimations) {
        remember { MutableInteractionSource() }
    } else null
    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    val pressScaleState = if (interactionSource != null) {
        animateFloatAsState(
            targetValue = if (isPressed) 0.972f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "card_press_scale"
        )
    } else null

    var rootPosX by remember { mutableFloatStateOf(0f) }
    var rootPosY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .then(
                if (pressScaleState != null) {
                    Modifier.graphicsLayer {
                        val s = pressScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                } else Modifier
            )
            .then(
                if (canRealBlur) {
                    Modifier.onGloballyPositioned { coords ->
                        val p = coords.positionInRoot()
                        if (rootPosX != p.x) rootPosX = p.x
                        if (rootPosY != p.y) rootPosY = p.y
                    }
                } else Modifier
            )
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        ambientColor = palette.accentGlow,
                        spotColor = palette.accentGlow
                    )
                } else Modifier
            )
            .clip(shape)
            .drawBehind {
                drawRect(brush = bgBrush)
                if (specularBrush != null) {
                    drawRect(brush = specularBrush)
                }
            }
            .border(borderStroke, shape)
            .then(
                if (onClick != null) {
                    if (interactionSource != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                    } else {
                        Modifier.clickable(onClick = onClick)
                    }
                } else Modifier
            )
    ) {
        // Real hardware-accelerated blurred refraction of the content behind hero/dock/modal panels
        if (canRealBlur && backdropLayer != null) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .blur(blurDp.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            ) {
                if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                    translate(left = -rootPosX, top = -rootPosY) {
                        drawLayer(backdropLayer)
                    }
                }
            }
        }

        content()
    }
}

@Composable
fun LumaLogoMark(size: Dp = 32.dp) {
    val palette = LocalLumaPalette.current
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.84f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(palette.accentSecondary, palette.accentPrimary, Color(0xFF8C6BFF))
            )
        )
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.78f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun LumaAiLogoMark(
    size: Dp = 32.dp,
    glowPhase: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val rose = Color(0xFFFF6BB5)
    val violet = Color(0xFF9E6BFF)
    val pureWhite = Color.White

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val minDim = minOf(w, h)
        val radius = minDim * 0.42f

        // Outer translucent Liquid Glass halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    rose.copy(alpha = 0.24f + glowPhase * 0.14f),
                    violet.copy(alpha = 0.20f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.52f
            ),
            radius = minDim * 0.52f,
            center = Offset(cx, cy)
        )

        // Frosted inner prism core
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    pureWhite.copy(alpha = if (palette.isDark) 0.24f else 0.72f),
                    rose.copy(alpha = 0.36f),
                    violet.copy(alpha = 0.48f)
                ),
                start = Offset(w * 0.15f, h * 0.12f),
                end = Offset(w * 0.88f, h * 0.88f)
            ),
            radius = radius,
            center = Offset(cx, cy)
        )

        // Specular outer glass rim
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    pureWhite.copy(alpha = 0.92f),
                    rose.copy(alpha = 0.78f),
                    violet.copy(alpha = 0.82f)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = (minDim * 0.065f).coerceAtLeast(1.4f))
        )

        // Harmonic orbital arc inside emblem
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    pureWhite.copy(alpha = 0.88f),
                    rose.copy(alpha = 0.75f),
                    Color.Transparent,
                    violet.copy(alpha = 0.8f),
                    pureWhite.copy(alpha = 0.88f)
                ),
                center = Offset(cx, cy)
            ),
            startAngle = -35f + glowPhase * 18f,
            sweepAngle = 215f,
            useCenter = false,
            topLeft = Offset(cx - radius * 0.72f, cy - radius * 0.72f),
            size = Size(radius * 1.44f, radius * 1.44f),
            style = Stroke(
                width = (minDim * 0.055f).coerceAtLeast(1.1f),
                cap = StrokeCap.Round
            )
        )

        // Crisp 4-point Luma AI spark star
        val starOuter = radius * 0.56f
        val starInner = radius * 0.17f
        val starPath = Path().apply {
            moveTo(cx, cy - starOuter)
            quadraticTo(cx + starInner * 0.55f, cy - starInner * 0.55f, cx + starOuter, cy)
            quadraticTo(cx + starInner * 0.55f, cy + starInner * 0.55f, cx, cy + starOuter)
            quadraticTo(cx - starInner * 0.55f, cy + starInner * 0.55f, cx - starOuter, cy)
            quadraticTo(cx - starInner * 0.55f, cy - starInner * 0.55f, cx, cy - starOuter)
            close()
        }
        drawPath(
            path = starPath,
            brush = Brush.linearGradient(
                colors = listOf(pureWhite, Color(0xFFFFD8EC), Color(0xFFE4D2FF)),
                start = Offset(cx, cy - starOuter),
                end = Offset(cx, cy + starOuter)
            )
        )

        // Small accent companion spark
        val miniCx = cx + radius * 0.42f
        val miniCy = cy - radius * 0.40f
        drawCircle(
            color = pureWhite.copy(alpha = 0.92f),
            radius = (minDim * 0.052f).coerceAtLeast(1.3f),
            center = Offset(miniCx, miniCy)
        )
    }
}

@Composable
fun LumaAiFloatingButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()

    val infiniteTransition = rememberInfiniteTransition(label = "luma_ai_fab")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (effects.effectiveAnimations) 1f else 0.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "luma_ai_fab_pulse"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && effects.effectiveAnimations) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "luma_ai_fab_scale"
    )

    val backdropLayer = LocalLumaContentLayer.current ?: LocalLumaBackdropLayer.current
    val shape = RoundedCornerShape(22.dp)
    val blurDp = (LumaGlassTier.DOCK.baseBlurDp * effects.effectiveBlurLevel).coerceAtLeast(0f)
    val canRealBlur = backdropLayer != null && blurDp >= 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var rootPosX by remember { mutableFloatStateOf(0f) }
    var rootPosY by remember { mutableFloatStateOf(0f) }

    val rose = Color(0xFFFF6BB5)
    val violet = Color(0xFF9E6BFF)
    val floatY = if (effects.effectiveAnimations) (pulse - 0.5f) * 4f else 0f

    Box(
        modifier = modifier
            .size(60.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                translationY = floatY
            }
            .then(
                if (canRealBlur) {
                    Modifier.onGloballyPositioned { coords ->
                        val p = coords.positionInRoot()
                        if (rootPosX != p.x) rootPosX = p.x
                        if (rootPosY != p.y) rootPosY = p.y
                    }
                } else Modifier
            )
            .shadow(
                elevation = if (effects.effectiveLighting) 14.dp else 4.dp,
                shape = shape,
                ambientColor = rose.copy(alpha = 0.55f),
                spotColor = violet.copy(alpha = 0.65f)
            )
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.78f),
                            rose.copy(alpha = if (palette.isDark) 0.24f else 0.28f),
                            violet.copy(alpha = if (palette.isDark) 0.30f else 0.32f)
                        )
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (palette.isDark) 0.22f + pulse * 0.10f else 0.55f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.22f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .border(
                BorderStroke(
                    1.25.dp,
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f),
                            rose.copy(alpha = 0.72f),
                            violet.copy(alpha = 0.78f)
                        )
                    )
                ),
                shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                haptics.impact()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (canRealBlur && backdropLayer != null) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .blur(blurDp.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            ) {
                if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                    translate(left = -rootPosX, top = -rootPosY) {
                        drawLayer(backdropLayer)
                    }
                }
            }
        }
        LumaAiLogoMark(
            size = 38.dp,
            glowPhase = pulse
        )
    }
}

private val FallbackArtPalettes = listOf(
    Color(0xFF1E40AF) to Color(0xFF38BDF8),
    Color(0xFF4338CA) to Color(0xFF818CF8),
    Color(0xFF6D28D9) to Color(0xFFC084FC),
    Color(0xFF0F766E) to Color(0xFF34D399),
    Color(0xFF9D174D) to Color(0xFFF472B6),
    Color(0xFF1D4ED8) to Color(0xFF60A5FA),
    Color(0xFFB45309) to Color(0xFFFBBF24)
)

@Composable
fun ArtworkThumbnail(
    artUri: Uri?,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    targetSizeDp: Dp = 72.dp,
    enableCrossfade: Boolean = false
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(density, targetSizeDp) {
        with(density) { targetSizeDp.roundToPx().coerceAtLeast(64) }
    }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val (fallbackBrush, borderColor) = remember(title, palette) {
        val hash = abs(title.ifBlank { "Luma" }.hashCode())
        val (c1, c2) = FallbackArtPalettes[hash % FallbackArtPalettes.size]
        val brush = Brush.linearGradient(
            colors = listOf(c1.copy(alpha = 0.85f), c2.copy(alpha = 0.78f))
        )
        brush to palette.glassHighlightBorder.copy(alpha = 0.35f)
    }

    val imageRequest = remember(context, artUri, targetPx, enableCrossfade, effects.effectiveAnimations) {
        artUri?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(targetPx)
                .scale(Scale.FILL)
                .allowRgb565(true)
                .crossfade(enableCrossfade && effects.effectiveAnimations)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fallbackBrush)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.42f,
                    center = Offset(size.width * 0.78f, size.height * 0.22f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = title,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    if (playbackState.currentMediaId == null) return

    var verticalDragAccum by remember { mutableFloatStateOf(0f) }
    val animDuration = effects.duration(260)

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .pointerInput(playbackState.currentMediaId) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragAccum = 0f },
                    onDragEnd = {
                        if (verticalDragAccum < -42f) {
                            haptics.impact()
                            onOpenPlayer()
                        }
                        verticalDragAccum = 0f
                    },
                    onDragCancel = { verticalDragAccum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        verticalDragAccum += dragAmount
                    }
                )
            },
        cornerRadius = 22.dp,
        strong = true,
        tier = LumaGlassTier.DOCK,
        useContentBackdrop = true,
        onClick = {
            haptics.tick()
            onOpenPlayer()
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = Triple(
                        playbackState.currentMediaId,
                        playbackState.currentTitle,
                        playbackState.currentArtUri
                    ),
                    transitionSpec = {
                        if (!effects.effectiveAnimations) {
                            fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                        } else {
                            (slideInHorizontally(tween(animDuration)) { it / 5 } + fadeIn(tween(animDuration)))
                                .togetherWith(
                                    slideOutHorizontally(tween(animDuration)) { -it / 5 } + fadeOut(tween(animDuration / 2))
                                )
                        }
                    },
                    label = "mini_track_transition",
                    modifier = Modifier.weight(1f)
                ) { (_, title, artUri) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkThumbnail(
                            artUri = artUri,
                            title = title,
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 12.dp,
                            targetSizeDp = 44.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.ifBlank { "Sin título" },
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (playbackState.videoMinimizedToAudio) {
                                    "${playbackState.currentSubtitle} · Audio en segundo plano"
                                } else {
                                    playbackState.currentSubtitle.ifBlank { "Luma Player" }
                                },
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        haptics.tick()
                        onTogglePlayPause()
                    }
                ) {
                    AnimatedContent(
                        targetState = playbackState.isPlaying,
                        transitionSpec = {
                            (scaleIn(tween(effects.duration(160)), initialScale = 0.75f) + fadeIn(tween(effects.duration(140))))
                                .togetherWith(scaleOut(tween(effects.duration(120))) + fadeOut(tween(effects.duration(120))))
                        },
                        label = "mini_play_icon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pausar" else "Reproducir",
                            tint = palette.textPrimary
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptics.tick()
                        onNext()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Siguiente",
                        tint = palette.textSecondary
                    )
                }
            }

            MiniPlayerProgressTrack(
                progressFlow = progressFlow,
                fallbackDurationMs = playbackState.durationMs
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressTrack(
    progressFlow: StateFlow<PlaybackProgress>,
    fallbackDurationMs: Long
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val progress by progressFlow.collectAsState()
    val dur = progress.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val targetProgress = if (dur > 0L) {
        (progress.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val smoothProgressState = animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = if (effects.effectiveAnimations) 200 else 1),
        label = "mini_player_progress"
    )
    val progressBrush = remember(palette.accentPrimary, palette.accentSecondary) {
        Brush.horizontalGradient(listOf(palette.accentPrimary, palette.accentSecondary))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(palette.glassSubtleBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = smoothProgressState.value
                }
                .background(progressBrush)
        )
    }
}

enum class BottomNavTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Inicio", Icons.Rounded.Home),
    MUSIC("music", "Música", Icons.Rounded.LibraryMusic),
    VIDEOS("videos", "Vídeos", Icons.Rounded.VideoLibrary),
    PLAYLISTS("playlists", "Playlists", Icons.Rounded.QueueMusic),
    SETTINGS("settings", "Ajustes", Icons.Rounded.Settings)
}

@Composable
fun LiquidGlassBottomNav(
    currentRoute: String,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val tabs = BottomNavTab.entries
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        cornerRadius = 28.dp,
        strong = true,
        tier = LumaGlassTier.DOCK,
        useContentBackdrop = true
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val tabWidth = maxWidth / tabs.size
            val indicatorOffsetState = animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = if (effects.effectiveAnimations) {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                } else tween(1),
                label = "nav_indicator_offset"
            )
            val pillShape = remember { RoundedCornerShape(20.dp) }
            val pillBrush = remember(palette.accentSecondary, palette.accentPrimary) {
                Brush.verticalGradient(
                    colors = listOf(
                        palette.accentSecondary.copy(alpha = 0.28f),
                        palette.accentPrimary.copy(alpha = 0.18f)
                    )
                )
            }

            // Sliding Liquid Glass selection pill (layout-deferred offset)
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorOffsetState.value.roundToPx(), 0) }
                    .width(tabWidth)
                    .height(50.dp)
                    .padding(horizontal = 2.dp)
                    .clip(pillShape)
                    .background(pillBrush)
                    .border(
                        width = 1.dp,
                        color = palette.glassHighlightBorder.copy(alpha = 0.45f),
                        shape = pillShape
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected && effects.effectiveAnimations) 1.14f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "nav_icon_scale_$idx"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.tick()
                                onSelectTab(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) palette.accentSecondary else palette.textMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = if (selected) palette.textPrimary else palette.textMuted,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MiniEqualizerIndicator(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val effects = LocalLumaEffects.current
    val transition = rememberInfiniteTransition(label = "mini_eq")
    val bar0 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq0"
    )
    val bar1 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(510, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )

    Canvas(modifier = modifier.size(width = 18.dp, height = 16.dp)) {
        val bars = if (isPlaying && effects.effectiveAnimations) {
            floatArrayOf(bar0, bar1, bar2, bar3)
        } else if (isPlaying) {
            floatArrayOf(0.55f, 0.95f, 0.7f, 0.45f)
        } else {
            floatArrayOf(0.30f, 0.50f, 0.38f, 0.28f)
        }
        val count = bars.size
        val barW = (size.width / count) * 0.58f
        val gap = (size.width / count) * 0.42f
        for (i in 0 until count) {
            val h = (size.height * bars[i]).coerceAtLeast(3f)
            val x = i * (barW + gap) + gap / 2f
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
fun AudioVisualizerCanvas(
    frame: AudioVisualizerFrame,
    mode: VisualizerMode,
    isPlaying: Boolean,
    dynamicColors: List<Color>? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val wavePath = remember { Path() }
    val waveGlowPath = remember { Path() }

    val colorA = dynamicColors?.getOrNull(0) ?: palette.accentSecondary
    val colorB = dynamicColors?.getOrNull(1) ?: palette.accentPrimary
    val colorC = dynamicColors?.getOrNull(2) ?: Color(0xFF9C6BFF)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bands = frame.spectrumBands
        val wave = frame.waveformSamples

        when (mode) {
            VisualizerMode.SPECTRUM -> {
                val count = bands.size
                val barW = (w / count) * 0.58f
                val gap = (w / count) * 0.42f
                val centerY = h * 0.52f
                for (i in 0 until count) {
                    val amp = if (isPlaying) bands[i].coerceAtLeast(0.05f) else 0.04f
                    val barH = amp * h * 0.84f
                    val x = i * (barW + gap) + gap / 2f
                    val frac = i.toFloat() / count
                    val color = if (frac < 0.5f) {
                        lerpColor(colorA, colorB, frac * 2f)
                    } else {
                        lerpColor(colorB, colorC, (frac - 0.5f) * 2f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            VisualizerMode.BARS -> {
                val count = 24
                val barW = (w / count) * 0.65f
                val gap = (w / count) * 0.35f
                for (i in 0 until count) {
                    val srcIdx = (i * bands.size / count).coerceIn(0, bands.lastIndex)
                    val amp = if (isPlaying) bands[srcIdx].coerceAtLeast(0.05f) else 0.04f
                    val barH = amp * h * 0.9f
                    val x = i * (barW + gap) + gap / 2f
                    val topY = h - barH
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(colorA, colorB)
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                    if (isPlaying && amp > 0.12f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.72f),
                            topLeft = Offset(x, (topY - 5f).coerceAtLeast(0f)),
                            size = Size(barW, 2.5f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
            }

            VisualizerMode.WAVEFORM -> {
                wavePath.reset()
                val midY = h / 2f
                val step = w / (wave.size - 1).coerceAtLeast(1)
                for (i in wave.indices) {
                    val sample = if (isPlaying) wave[i] else 0f
                    val x = i * step
                    val y = midY + sample * (h * 0.42f)
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(
                        listOf(colorA, colorB, colorC)
                    ),
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )
            }

            VisualizerMode.CIRCULAR -> {
                val cx = w / 2f
                val cy = h / 2f
                val baseRadius = minOf(w, h) * 0.28f
                val pulse = if (isPlaying) (frame.bassEnergy * 5f + frame.energy * 3f) else 0f
                drawCircle(
                    color = colorA.copy(alpha = 0.45f),
                    radius = baseRadius + pulse,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2f)
                )
                val count = bands.size
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count) - PI / 2.0
                    val amp = if (isPlaying) bands[i].coerceAtLeast(0.05f) else 0.04f
                    val len = amp * minOf(w, h) * 0.22f
                    val startX = cx + ((baseRadius + pulse) * cos(angle)).toFloat()
                    val startY = cy + ((baseRadius + pulse) * sin(angle)).toFloat()
                    val endX = cx + ((baseRadius + pulse + len) * cos(angle)).toFloat()
                    val endY = cy + ((baseRadius + pulse + len) * sin(angle)).toFloat()
                    drawLine(
                        color = lerpColor(colorA, colorC, i.toFloat() / count),
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }
            }

            VisualizerMode.ANIMATED_WAVES -> {
                val midY = h * 0.54f
                val points = 40
                val stepX = w / (points - 1).coerceAtLeast(1)
                val layers = listOf(
                    Triple(0, colorA.copy(alpha = 0.92f), 4.5f),
                    Triple(10, colorB.copy(alpha = 0.72f), 3.2f),
                    Triple(20, colorC.copy(alpha = 0.58f), 2.4f)
                )
                layers.forEach { (bandOffset, strokeColor, strokeW) ->
                    waveGlowPath.reset()
                    for (i in 0 until points) {
                        val t = i.toFloat() / (points - 1)
                        val bandIdx = ((i * (bands.size - 1) / points) + bandOffset) % bands.size
                        val bandAmp = if (isPlaying) bands[bandIdx] else 0.02f
                        val waveSample = if (isPlaying) wave[(i * wave.size / points).coerceIn(0, wave.lastIndex)] else 0f
                        val envelope = sin(t * PI).toFloat()
                        val displacement = (bandAmp * 0.72f + waveSample * 0.35f) * h * 0.44f * envelope
                        val y = midY + sin(t * PI * (3 + bandOffset * 0.1f)).toFloat() * displacement
                        val x = i * stepX
                        if (i == 0) waveGlowPath.moveTo(x, y) else waveGlowPath.lineTo(x, y)
                    }
                    drawPath(
                        path = waveGlowPath,
                        color = strokeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
fun RotaryKnobControl(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        deg = (deg + 450f) % 360f
                        val normalized = when {
                            deg >= 225f -> (deg - 225f) / 270f
                            deg <= 135f -> (deg + 135f) / 270f
                            else -> if (deg < 180f) 1f else 0f
                        }.coerceIn(0f, 1f)
                        onValueChange(normalized)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 8.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = palette.glassSubtleBorder,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(palette.accentPrimary, palette.accentSecondary, palette.accentPrimary)
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * value.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                val knobRadius = size.minDimension * 0.34f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.glassSurfaceStrong, palette.backgroundMid)
                    ),
                    radius = knobRadius
                )
                drawCircle(
                    color = palette.glassHighlightBorder.copy(alpha = 0.5f),
                    radius = knobRadius,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                val indicatorAngle = Math.toRadians((135f + 270f * value).toDouble())
                val ix = center.x + (knobRadius * 0.65f * cos(indicatorAngle)).toFloat()
                val iy = center.y + (knobRadius * 0.65f * sin(indicatorAngle)).toFloat()
                drawCircle(
                    color = palette.accentSecondary,
                    radius = 4.dp.toPx(),
                    center = Offset(ix, iy)
                )
            }
            Text(
                text = "${(value * 100).toInt()}%",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
