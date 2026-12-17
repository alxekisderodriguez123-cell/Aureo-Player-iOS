package com.xanderai.lumaplayer.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xanderai.lumaplayer.data.model.GestureSensitivity
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import com.xanderai.lumaplayer.ui.theme.LocalLumaPalette
import kotlin.math.hypot

@Stable
class PinchZoomController {
    @Volatile
    private var lastPinchTimestampMs: Long = 0L

    var isPinching by mutableStateOf(false)
        internal set

    var liveScale by mutableFloatStateOf(1f)
        internal set

    fun markPinchActive() {
        lastPinchTimestampMs = SystemClock.uptimeMillis()
    }

    fun isClickSuppressed(cooldownMs: Long = 240L): Boolean {
        return isPinching || (SystemClock.uptimeMillis() - lastPinchTimestampMs < cooldownMs)
    }
}

@Composable
fun rememberPinchZoomController(): PinchZoomController {
    return remember { PinchZoomController() }
}

/**
 * Detects 2-finger pinch gestures on Initial pass without interfering with
 * 1-finger scrolling, taps, or child menus, while reporting live continuous scale
 * for Samsung Gallery-style progressive zoom transitions.
 */
@Composable
fun Modifier.lumaPinchToZoom(
    enabled: Boolean,
    controller: PinchZoomController,
    sensitivity: Float = 1f,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit
): Modifier {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnZoomIn by rememberUpdatedState(onZoomIn)
    val latestOnZoomOut by rememberUpdatedState(onZoomOut)
    val latestSensitivity by rememberUpdatedState(sensitivity)

    if (!enabled) return this

    return pointerInput(controller) {
        awaitEachGesture {
            var trackingPinch = false
            var baseSpan = 0f

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)

                if (!latestEnabled) {
                    trackingPinch = false
                    baseSpan = 0f
                    controller.isPinching = false
                    controller.liveScale = 1f
                    if (event.changes.none { it.pressed }) break
                    continue
                }

                val pressed = event.changes.filter { it.pressed }

                if (pressed.size >= 2) {
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = distanceBetween(p0, p1)

                    if (!trackingPinch) {
                        trackingPinch = true
                        baseSpan = span.coerceAtLeast(16f)
                        controller.isPinching = true
                        controller.liveScale = 1f
                        controller.markPinchActive()
                    } else if (baseSpan > 12f && span > 12f) {
                        controller.markPinchActive()
                        val ratio = span / baseSpan
                        controller.liveScale = ratio.coerceIn(0.76f, 1.32f)

                        val sens = latestSensitivity.coerceIn(0.6f, 1.5f)
                        val zoomInThreshold = 1f + (0.18f / sens)
                        val zoomOutThreshold = 1f - (0.16f / sens)

                        if (ratio >= zoomInThreshold) {
                            latestOnZoomIn()
                            baseSpan = span
                            controller.liveScale = 1f
                        } else if (ratio <= zoomOutThreshold) {
                            latestOnZoomOut()
                            baseSpan = span
                            controller.liveScale = 1f
                        }
                    }

                    event.changes.forEach { it.consume() }
                } else {
                    if (trackingPinch) {
                        controller.markPinchActive()
                        trackingPinch = false
                        baseSpan = 0f
                        controller.isPinching = false
                        controller.liveScale = 1f
                    }
                    if (pressed.isEmpty()) break
                }
            }
        }
    }
}

/**
 * Overload for the app's persisted sensitivity setting.
 * Keeps existing screen calls compatible without changing their behavior.
 */
@Composable
fun Modifier.lumaPinchToZoom(
    enabled: Boolean,
    controller: PinchZoomController,
    sensitivity: GestureSensitivity,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit
): Modifier {
    val multiplier = when (sensitivity) {
        GestureSensitivity.LOW -> 0.75f
        GestureSensitivity.MEDIUM -> 1.0f
        GestureSensitivity.HIGH -> 1.3f
    }

    return lumaPinchToZoom(
        enabled = enabled,
        controller = controller,
        sensitivity = multiplier,
        onZoomIn = onZoomIn,
        onZoomOut = onZoomOut
    )
}

/**
 * Applies a subtle live progressive scale & opacity cue during 2-finger pinch gestures
 * so grids/lists visibly respond in real time before & during column layout morphs.
 */
@Composable
fun Modifier.pinchZoomSurfaceTransform(
    controller: PinchZoomController,
    enabled: Boolean
): Modifier {
    val effects = LocalLumaEffects.current
    if (!enabled || !effects.effectiveAnimations) return this

    val targetScale = if (controller.isPinching) {
        1f + (controller.liveScale - 1f) * 0.24f
    } else {
        1f
    }
    val targetAlpha = if (controller.isPinching) 0.94f else 1f

    val animScale by animateFloatAsState(
        targetValue = targetScale.coerceIn(0.92f, 1.08f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pinch_surface_scale"
    )
    val animAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = effects.duration(180)),
        label = "pinch_surface_alpha"
    )

    return this.graphicsLayer {
        scaleX = animScale
        scaleY = animScale
        alpha = animAlpha
    }
}

@Composable
fun PinchZoomOverlayBadge(
    label: String?,
    modifier: Modifier = Modifier
) {
    val palette = LocalLumaPalette.current
    val effects = LocalLumaEffects.current
    val dur = effects.duration(220)
    AnimatedVisibility(
        visible = label != null,
        enter = fadeIn(tween(dur)) + scaleIn(tween(dur), initialScale = 0.88f),
        exit = fadeOut(tween(dur)) + scaleOut(tween(dur), targetScale = 0.92f),
        modifier = modifier
    ) {
        if (label != null) {
            LiquidGlassCard(
                cornerRadius = 18.dp,
                strong = true,
                tier = LumaGlassTier.MODAL,
                enableBackdropBlur = false
            ) {
                Text(
                    text = label,
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

private fun distanceBetween(a: Offset, b: Offset): Float {
    return hypot(
        (a.x - b.x).toDouble(),
        (a.y - b.y).toDouble()
    ).toFloat()
}
