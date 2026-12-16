
package com.xanderai.lumaplayer.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.xanderai.lumaplayer.data.model.GestureSensitivity
import kotlin.math.hypot

@Stable
class PinchZoomController {
    @Volatile
    private var lastPinchTimestampMs: Long = 0L

    fun markPinchActive() {
        lastPinchTimestampMs = SystemClock.uptimeMillis()
    }

    fun isClickSuppressed(cooldownMs: Long = 240L): Boolean {
        return SystemClock.uptimeMillis() - lastPinchTimestampMs < cooldownMs
    }
}

@Composable
fun rememberPinchZoomController(): PinchZoomController {
    return remember { PinchZoomController() }
}

/**
 * Detects 2-finger pinch gestures without interfering with
 * 1-finger scrolling, taps, or child menus.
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
        awaitPointerEventScope {
            var trackingPinch = false
            var baseSpan = 0f

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)

                if (!latestEnabled) {
                    trackingPinch = false
                    baseSpan = 0f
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
                        controller.markPinchActive()
                    } else if (baseSpan > 12f && span > 12f) {
                        controller.markPinchActive()

                        val ratio = span / baseSpan
                        val sens = latestSensitivity.coerceIn(0.6f, 1.5f)
                        val zoomInThreshold = 1f + (0.18f / sens)
                        val zoomOutThreshold = 1f - (0.16f / sens)

                        if (ratio >= zoomInThreshold) {
                            latestOnZoomIn()
                            baseSpan = span
                        } else if (ratio <= zoomOutThreshold) {
                            latestOnZoomOut()
                            baseSpan = span
                        }
                    }

                    event.changes.forEach { it.consume() }
                } else {
                    if (trackingPinch) {
                        controller.markPinchActive()
                        trackingPinch = false
                        baseSpan = 0f
                    }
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

private fun distanceBetween(a: Offset, b: Offset): Float {
    return hypot(
        (a.x - b.x).toDouble(),
        (a.y - b.y).toDouble()
    ).toFloat()
}
