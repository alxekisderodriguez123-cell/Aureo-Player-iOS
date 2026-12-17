package com.xanderai.lumaplayer.ui.components

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xanderai.lumaplayer.ui.theme.LocalLumaEffects
import kotlin.math.abs
import kotlinx.coroutines.launch

@Composable
fun <T> CoverFlowCarousel(
    items: List<T>,
    key: (Int, T) -> Any,
    onItemClick: (Int, T) -> Unit,
    modifier: Modifier = Modifier,
    baseCardWidth: Dp = 166.dp,
    itemSpacing: Dp = 10.dp,
    contentType: String = "cover_flow_card",
    itemContent: @Composable (
        index: Int,
        item: T,
        isCentered: Boolean,
        cardWidth: Dp,
        onCardClick: () -> Unit
    ) -> Unit
) {
    if (items.isEmpty()) return

    val effects = LocalLumaEffects.current
    val haptics = rememberLumaHaptics()
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val useCoverFlow = effects.effectiveCoverFlow
    val motionScale = effects.motionIntensity.speedMultiplier.coerceIn(0.45f, 1.0f)
    val scaledWidth = remember(baseCardWidth, effects.cardScale) {
        baseCardWidth * effects.cardScale.coerceIn(0.82f, 1.25f)
    }
    val spacingPx = remember(density, itemSpacing) {
        with(density) { itemSpacing.toPx() }
    }

    val centeredIndex by remember(listState, useCoverFlow) {
        derivedStateOf {
            if (!useCoverFlow) 0
            else {
                val layoutInfo = listState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) 0
                else {
                    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                    visible.minByOrNull { abs((it.offset + it.size / 2f) - viewportCenter) }?.index ?: 0
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val horizontalPadding = if (useCoverFlow) {
            ((maxWidth - scaledWidth) / 2f).coerceAtLeast(18.dp)
        } else {
            18.dp
        }

        LazyRow(
            state = listState,
            flingBehavior = snapFling,
            contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (useCoverFlow) itemSpacing else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = items,
                key = key,
                contentType = { _, _ -> contentType }
            ) { index, item ->
                val isCentered = !useCoverFlow || index == centeredIndex
                val zOrder = if (!useCoverFlow) 0f
                else if (index == centeredIndex) 12f
                else (8f - abs(index - centeredIndex)).coerceAtLeast(0f)

                Box(
                    modifier = Modifier
                        .width(scaledWidth)
                        .zIndex(zOrder)
                        .graphicsLayer {
                            if (!useCoverFlow) return@graphicsLayer
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                ?: return@graphicsLayer
                            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val step = (itemInfo.size + spacingPx).coerceAtLeast(1f)
                            val rawDist = (itemCenter - viewportCenter) / step
                            val clamped = rawDist.coerceIn(-2.3f, 2.3f)
                            val absDist = abs(clamped)
                            val perspective = effects.effectivePerspective.coerceIn(0.25f, 1.4f)

                            val scale = (1.06f - (absDist * 0.20f * motionScale).coerceAtMost(0.32f)).coerceIn(0.72f, 1.06f)
                            scaleX = scale
                            scaleY = scale
                            rotationY = (-clamped * 32f * perspective * motionScale).coerceIn(-46f, 46f)
                            translationX = (-clamped * itemInfo.size * 0.16f * perspective * motionScale)
                            alpha = (1f - (absDist * 0.22f)).coerceIn(0.46f, 1f)
                            cameraDistance = 14f * this.density
                        }
                ) {
                    val onCardClick: () -> Unit = {
                        if (useCoverFlow && index != centeredIndex) {
                            haptics.tick()
                            scope.launch {
                                listState.animateScrollToItem(index)
                            }
                        } else {
                            if (effects.effectiveGestureHaptics) {
                                haptics.impact()
                            } else {
                                haptics.tick()
                            }
                            onItemClick(index, item)
                        }
                    }

                    itemContent(index, item, isCentered, scaledWidth, onCardClick)
                }
            }
        }
    }
}

@Composable
fun rememberVerticalWheelCenteredIndex(
    listState: LazyListState,
    enabled: Boolean
): State<Int> {
    return remember(listState, enabled) {
        derivedStateOf {
            if (!enabled) -1
            else {
                val layoutInfo = listState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) 0
                else {
                    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                    visible.minByOrNull { abs((it.offset + it.size / 2f) - viewportCenter) }?.index ?: 0
                }
            }
        }
    }
}

fun verticalWheelZIndex(
    itemIndex: Int,
    centeredIndex: Int,
    enabled: Boolean,
    isDragging: Boolean = false
): Float {
    if (isDragging) return 24f
    if (!enabled || centeredIndex < 0) return 0f
    return if (itemIndex == centeredIndex) 12f
    else (9f - abs(itemIndex - centeredIndex)).coerceAtLeast(0f)
}

fun Modifier.verticalWheel3DEffect(
    listState: LazyListState,
    itemIndex: Int,
    enabled: Boolean,
    isDragging: Boolean = false,
    itemSpacingDp: Dp = 10.dp
): Modifier = composed {
    if (!enabled || isDragging) return@composed this
    val effects = LocalLumaEffects.current
    val density = LocalDensity.current
    val spacingPx = remember(density, itemSpacingDp) {
        with(density) { itemSpacingDp.toPx() }
    }
    val perspective = effects.effectivePerspective.coerceIn(0.25f, 1.4f)
    val motionScale = effects.motionIntensity.speedMultiplier.coerceIn(0.45f, 1.0f)

    this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
            ?: return@graphicsLayer
        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
        val itemCenter = itemInfo.offset + itemInfo.size / 2f
        val step = (itemInfo.size + spacingPx).coerceAtLeast(1f)
        val rawDist = (itemCenter - viewportCenter) / step
        val clamped = rawDist.coerceIn(-2.4f, 2.4f)
        val absDist = abs(clamped)

        val scale = (1.03f - (absDist * 0.13f * motionScale).coerceAtMost(0.26f)).coerceIn(0.76f, 1.03f)
        scaleX = scale
        scaleY = scale
        rotationX = (clamped * 22f * perspective * motionScale).coerceIn(-36f, 36f)
        translationY = (-clamped * itemInfo.size * 0.07f * perspective * motionScale)
        alpha = (1f - (absDist * 0.23f)).coerceIn(0.36f, 1f)
        cameraDistance = 14f * this.density
    }
}

@Composable
fun rememberVerticalStackFocusIndex(
    listState: LazyListState,
    enabled: Boolean,
    focalBias: Float = 0.54f
): State<Int> {
    return remember(listState, enabled, focalBias) {
        derivedStateOf {
            if (!enabled) -1
            else {
                val layoutInfo = listState.layoutInfo
                val visible = layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) 0
                else {
                    val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
                    val focalPoint = layoutInfo.viewportStartOffset + viewportHeight * focalBias
                    visible.minByOrNull { abs((it.offset + it.size / 2f) - focalPoint) }?.index ?: 0
                }
            }
        }
    }
}

fun verticalStackZIndex(
    itemIndex: Int,
    focusedIndex: Int,
    enabled: Boolean,
    isDragging: Boolean = false
): Float {
    if (isDragging) return 24f
    if (!enabled || focusedIndex < 0) return 0f
    return (20f - abs(itemIndex - focusedIndex)).coerceAtLeast(1f)
}

fun verticalStackOverlapSpacing(
    cardHeightDp: Dp,
    overlapFraction: Float
): Dp {
    val clampedOverlap = overlapFraction.coerceIn(0f, 0.75f)
    if (clampedOverlap <= 0.02f) return 8.dp
    return -((cardHeightDp.value * clampedOverlap * 0.54f).dp)
}

fun Modifier.verticalStack3DEffect(
    listState: LazyListState,
    itemIndex: Int,
    enabled: Boolean,
    isDragging: Boolean = false,
    focalBias: Float = 0.54f,
    overlapFraction: Float = 0.34f
): Modifier = composed {
    if (!enabled || isDragging) return@composed this
    val effects = LocalLumaEffects.current
    val perspective = effects.effectiveVerticalStackPerspective.coerceIn(0.25f, 1.45f)
    val baseCardScale = effects.verticalStackCardScale.coerceIn(0.85f, 1.20f)
    val motionScale = effects.verticalStackMotionIntensity.speedMultiplier.coerceIn(0.45f, 1.0f)
    val overlap = overlapFraction.coerceIn(0f, 0.75f)

    this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
            ?: return@graphicsLayer
        val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
        val focalPoint = layoutInfo.viewportStartOffset + viewportHeight * focalBias
        val itemCenter = itemInfo.offset + itemInfo.size / 2f
        val step = (itemInfo.size * (1f - overlap * 0.38f)).coerceAtLeast(1f)
        val rawDist = (itemCenter - focalPoint) / step
        val clamped = rawDist.coerceIn(-3.0f, 3.0f)
        val absDist = abs(clamped)

        val depthRatio = (1.02f - (absDist * 0.105f * motionScale).coerceAtMost(0.32f)).coerceIn(0.68f, 1.02f)
        val finalScale = (depthRatio * baseCardScale).coerceIn(0.64f, 1.22f)
        scaleX = finalScale
        scaleY = finalScale
        rotationX = (clamped * 24f * perspective * motionScale).coerceIn(-42f, 42f)
        translationY = (-clamped * itemInfo.size * (0.06f + overlap * 0.14f) * motionScale)
        alpha = (1f - (absDist * 0.13f)).coerceIn(0.56f, 1f)
        cameraDistance = (11.5f / perspective.coerceIn(0.35f, 1.45f)).coerceIn(7f, 24f) * this.density
    }
}

