package com.xanderai.lumaplayer.ui.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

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

    var draggingIndex by mutableIntStateOf(-1)
        private set

    var draggingDistanceY by mutableFloatStateOf(0f)
        private set

    var overscrollPerFramePx by mutableFloatStateOf(0f)
        private set

    fun startDrag(key: Any, initialIndex: Int = -1) {
        draggingKey = key
        draggingIndex = initialIndex
        draggingDistanceY = 0f
        overscrollPerFramePx = 0f
    }

    fun endDrag() {
        val wasDragging = draggingKey != null
        draggingKey = null
        draggingIndex = -1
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
        draggingIndex = currentDataIdx

        val currentTop = currentItem.offset + draggingDistanceY
        val currentBottom = currentTop + currentItem.size
        val currentMid = (currentTop + currentBottom) / 2f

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
                draggingIndex = targetDataIdx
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
            if (abs(step) > 0.5f) {
                val consumed = listState.scrollBy(step)
                if (abs(consumed) > 0.2f) {
                    state.onDragBy(0f)
                }
            }
            delay(16L)
        }
    }

    return state
}

@Stable
class LazyGridDragReorderState(
    val gridState: LazyGridState,
    private val edgeThresholdPx: Float,
    private val itemKeyPrefix: String = "",
    private val headerCountProvider: () -> Int,
    private val dataCountProvider: () -> Int,
    private val onMoveDataIndex: (fromDataIdx: Int, toDataIdx: Int) -> Unit,
    private val onDragStopped: () -> Unit = {}
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set

    var draggingIndex by mutableIntStateOf(-1)
        private set

    var draggingDistanceX by mutableFloatStateOf(0f)
        private set

    var draggingDistanceY by mutableFloatStateOf(0f)
        private set

    var overscrollPerFramePx by mutableFloatStateOf(0f)
        private set

    fun startDrag(key: Any, initialIndex: Int = -1) {
        draggingKey = key
        draggingIndex = initialIndex
        draggingDistanceX = 0f
        draggingDistanceY = 0f
        overscrollPerFramePx = 0f
    }

    fun endDrag() {
        val wasDragging = draggingKey != null
        draggingKey = null
        draggingIndex = -1
        draggingDistanceX = 0f
        draggingDistanceY = 0f
        overscrollPerFramePx = 0f
        if (wasDragging) {
            onDragStopped()
        }
    }

    fun isDragging(key: Any): Boolean = draggingKey == key

    fun currentDisplacementXFor(key: Any): Float = if (draggingKey == key) draggingDistanceX else 0f

    fun currentDisplacementYFor(key: Any): Float = if (draggingKey == key) draggingDistanceY else 0f

    fun onDragBy(deltaX: Float, deltaY: Float) {
        val activeKey = draggingKey ?: return
        draggingDistanceX += deltaX
        draggingDistanceY += deltaY

        val layoutInfo = gridState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val currentItem = visibleItems.firstOrNull { it.key == activeKey } ?: return

        val headers = headerCountProvider()
        val dataCount = dataCountProvider()
        val currentDataIdx = currentItem.index - headers
        if (currentDataIdx !in 0 until dataCount) return
        draggingIndex = currentDataIdx

        val currentLeft = currentItem.offset.x + draggingDistanceX
        val currentTop = currentItem.offset.y + draggingDistanceY
        val currentCenterX = currentLeft + currentItem.size.width / 2f
        val currentCenterY = currentTop + currentItem.size.height / 2f
        val currentBottom = currentTop + currentItem.size.height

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

        val targetItem: LazyGridItemInfo? = visibleItems
            .asSequence()
            .filter { candidate ->
                if (candidate.key == activeKey) return@filter false
                val candidateDataIdx = candidate.index - headers
                if (candidateDataIdx !in 0 until dataCount) return@filter false
                if (itemKeyPrefix.isNotEmpty() && candidate.key.toString().startsWith(itemKeyPrefix).not()) {
                    return@filter false
                }
                val left = candidate.offset.x.toFloat()
                val top = candidate.offset.y.toFloat()
                val right = left + candidate.size.width
                val bottom = top + candidate.size.height
                currentCenterX in left..right && currentCenterY in top..bottom
            }
            .minByOrNull { candidate ->
                val cx = candidate.offset.x + candidate.size.width / 2f
                val cy = candidate.offset.y + candidate.size.height / 2f
                hypot((cx - currentCenterX).toDouble(), (cy - currentCenterY).toDouble())
            }

        if (targetItem != null) {
            val targetDataIdx = targetItem.index - headers
            if (targetDataIdx in 0 until dataCount && targetDataIdx != currentDataIdx) {
                val deltaOffsetX = targetItem.offset.x - currentItem.offset.x
                val deltaOffsetY = targetItem.offset.y - currentItem.offset.y
                onMoveDataIndex(currentDataIdx, targetDataIdx)
                draggingIndex = targetDataIdx
                draggingDistanceX -= deltaOffsetX.toFloat()
                draggingDistanceY -= deltaOffsetY.toFloat()
            }
        }
    }
}

@Composable
fun rememberLazyGridDragReorderState(
    gridState: LazyGridState,
    itemKeyPrefix: String = "",
    headerCount: () -> Int = { 0 },
    dataCount: () -> Int,
    onMove: (fromDataIdx: Int, toDataIdx: Int) -> Unit,
    onDragStopped: () -> Unit = {}
): LazyGridDragReorderState {
    val latestHeaderCount by rememberUpdatedState(headerCount)
    val latestDataCount by rememberUpdatedState(dataCount)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnDragStopped by rememberUpdatedState(onDragStopped)
    val density = LocalDensity.current
    val edgeThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }

    val state = remember(gridState, itemKeyPrefix, edgeThresholdPx) {
        LazyGridDragReorderState(
            gridState = gridState,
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
            if (abs(step) > 0.5f) {
                val consumed = gridState.scrollBy(step)
                if (abs(consumed) > 0.2f) {
                    state.onDragBy(0f, 0f)
                }
            }
            delay(16L)
        }
    }

    return state
}

@Composable
fun DragPositionBadge(
    positionOneBased: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        cornerRadius = 10.dp,
        strong = true,
        tier = LumaGlassTier.ROW,
        enableBackdropBlur = false,
        modifier = modifier
    ) {
        Text(
            text = "#$positionOneBased",
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
