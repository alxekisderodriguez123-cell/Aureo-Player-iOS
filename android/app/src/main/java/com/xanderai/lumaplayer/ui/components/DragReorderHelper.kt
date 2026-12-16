package com.xanderai.lumaplayer.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Stable
class LazyListDragReorderState(
    val listState: LazyListState,
    private val edgeThresholdPx: Float,
    private val itemKeyPrefix: String = "",
    private val headerCountProvider: () -> Int,
    private val dataCountProvider: () -> Int,
    private val onMoveDataIndex: (fromDataIdx: Int, toDataIdx: Int) -> Unit,
    private val onDragStopped: () -> Unit = {}
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    var draggingDistanceY by mutableFloatStateOf(0f)
        private set

    var overscrollPerFramePx by mutableFloatStateOf(0f)
        private set

    fun startDrag(key: Any) {
        draggingKey = key
        draggingDistanceY = 0f
        overscrollPerFramePx = 0f
    }

    fun endDrag() {
        val wasDragging = draggingKey != null
        draggingKey = null
        draggingDistanceY = 0f
        overscrollPerFramePx = 0f
        if (wasDragging) {
            onDragStopped()
        }
    }

    fun isDragging(key: Any): Boolean = draggingKey == key

    fun currentDisplacementFor(key: Any): Float {
        return if (draggingKey == key) draggingDistanceY else 0f
    }

    fun onDragBy(deltaY: Float) {
        val activeKey = draggingKey ?: return
        draggingDistanceY += deltaY

        val layoutInfo = listState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val currentItem = visibleItems.firstOrNull { it.key == activeKey } ?: return

        val headers = headerCountProvider()
        val dataCount = dataCountProvider()
        val currentDataIdx = currentItem.index - headers
        if (currentDataIdx !in 0 until dataCount) return

        val currentTop = currentItem.offset + draggingDistanceY
        val currentBottom = currentTop + currentItem.size
        val currentMid = (currentTop + currentBottom) / 2f

        // Check edge proximity for auto-scroll
        val viewportTop = layoutInfo.viewportStartOffset.toFloat()
        val viewportBottom = layoutInfo.viewportEndOffset.toFloat()
        overscrollPerFramePx = when {
            currentBottom > viewportBottom - edgeThresholdPx -> {
                val ratio = ((currentBottom - (viewportBottom - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0f, 1.5f)
                18f * ratio
            }
            currentTop < viewportTop + edgeThresholdPx -> {
                val ratio = (((viewportTop + edgeThresholdPx) - currentTop) / edgeThresholdPx).coerceIn(0f, 1.5f)
                -18f * ratio
            }
            else -> 0f
        }

        // Check overlap with neighbor items belonging to the reorderable range
        val targetItem: LazyListItemInfo? = visibleItems.firstOrNull { candidate ->
            if (candidate.key == activeKey) return@firstOrNull false
            val candidateDataIdx = candidate.index - headers
            if (candidateDataIdx !in 0 until dataCount) return@firstOrNull false
            if (itemKeyPrefix.isNotEmpty() && candidate.key.toString().startsWith(itemKeyPrefix).not()) {
                return@firstOrNull false
            }
            val candidateMid = candidate.offset + candidate.size / 2f
            if (candidateDataIdx > currentDataIdx) {
                currentMid > candidateMid
            } else {
                currentMid < candidateMid
            }
        }

        if (targetItem != null) {
            val targetDataIdx = targetItem.index - headers
            if (targetDataIdx in 0 until dataCount && targetDataIdx != currentDataIdx) {
                val offsetDelta = targetItem.offset - currentItem.offset
                onMoveDataIndex(currentDataIdx, targetDataIdx)
                draggingDistanceY -= offsetDelta.toFloat()
            }
        }
    }
}

@Composable
fun rememberLazyListDragReorderState(
    listState: LazyListState,
    itemKeyPrefix: String = "",
    headerCount: () -> Int = { 0 },
    dataCount: () -> Int,
    onMove: (fromDataIdx: Int, toDataIdx: Int) -> Unit,
    onDragStopped: () -> Unit = {}
): LazyListDragReorderState {
    val latestHeaderCount by rememberUpdatedState(headerCount)
    val latestDataCount by rememberUpdatedState(dataCount)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnDragStopped by rememberUpdatedState(onDragStopped)
    val density = LocalDensity.current
    val edgeThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }

    val state = remember(listState, itemKeyPrefix, edgeThresholdPx) {
        LazyListDragReorderState(
            listState = listState,
            edgeThresholdPx = edgeThresholdPx,
            itemKeyPrefix = itemKeyPrefix,
            headerCountProvider = { latestHeaderCount() },
            dataCountProvider = { latestDataCount() },
            onMoveDataIndex = { from, to -> latestOnMove(from, to) },
            onDragStopped = { latestOnDragStopped() }
        )
    }

    LaunchedEffect(state.draggingKey) {
        while (state.draggingKey != null) {
            val step = state.overscrollPerFramePx
            if (kotlin.math.abs(step) > 0.5f) {
                val consumed = listState.scrollBy(step)
                if (kotlin.math.abs(consumed) > 0.2f) {
                    state.onDragBy(0f)
                }
            }
            delay(16L)
        }
    }

    return state
}
