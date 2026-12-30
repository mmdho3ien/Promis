package app.promise.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Tactile Night vertical Drum Wheel Picker (DESIGN.md):
 * - #090B18 wheel with centered #222430 highlight box (26dp radius).
 * - Renders numbers at fixed 48sp (Bricolage Grotesque 800) and smoothly interpolates scale
 *   (1f -> 0.75f -> 0.583f -> 0.458f = 48/36/28/22sp) and color from continuous scroll distance.
 * - Enforces minimum 60dp item height so the highlight box never overlaps adjacent rows.
 * - Pure Compose Foundation snap fling + haptic ticks (zero Material).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PromiseDrumWheelPicker(
    values: List<Int>,
    selectedValue: Int,
    onValueSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visibleSideCount: Int = 1,
    valueFormatter: (Int) -> String = { it.toString() },
    highlightWidth: Dp = 148.dp,
    itemHeight: Dp = 68.dp,
) {
    require(values.isNotEmpty()) { "PromiseDrumWheelPicker requires at least one value." }

    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled by rememberUpdatedState(PromiseTheme.hapticsEnabled)
    val latestOnSelected by rememberUpdatedState(onValueSelected)
    val scope = rememberCoroutineScope()

    val effectiveItemHeight = itemHeight.coerceAtLeast(60.dp)
    val highlightHeight = (effectiveItemHeight + 4.dp).coerceAtMost(72.dp)

    val initialIndex = remember(values) {
        values.indexOf(selectedValue).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val items = layoutInfo.visibleItemsInfo
            if (items.isEmpty()) {
                listState.firstVisibleItemIndex.coerceIn(0, values.lastIndex)
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                items.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index?.coerceIn(0, values.lastIndex) ?: 0
            }
        }
    }

    LaunchedEffect(listState, values) {
        var lastReported = values[initialIndex]
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .collect { idx ->
                val value = values[idx]
                if (value != lastReported) {
                    lastReported = value
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    latestOnSelected(value)
                }
            }
    }

    // Sync external value changes smoothly when not actively scrolling
    LaunchedEffect(selectedValue, values) {
        val targetIdx = values.indexOf(selectedValue)
        if (targetIdx >= 0 && targetIdx != centeredIndex && !listState.isScrollInProgress) {
            listState.scrollToItem(targetIdx)
        }
    }

    val totalHeight = effectiveItemHeight * (visibleSideCount * 2 + 1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight),
        contentAlignment = Alignment.Center,
    ) {
        // Centered #222430 highlight box (26dp radius, bounded to effectiveItemHeight)
        Box(
            modifier = Modifier
                .width(highlightWidth)
                .height(highlightHeight)
                .clip(PromiseShapes.wheelBox)
                .background(colors.slateRaised),
        )

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = effectiveItemHeight * visibleSideCount),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight),
        ) {
            items(count = values.size, key = { values[it] }) { index ->
                val normalizedDistance by remember(index) {
                    derivedStateOf {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                        if (itemInfo == null || itemInfo.size == 0) {
                            abs(index - centeredIndex).toFloat()
                        } else {
                            val viewportCenter =
                                (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            abs(itemCenter - viewportCenter) / itemInfo.size.toFloat()
                        }
                    }
                }

                val scale = interpolateWheelScale(normalizedDistance)
                val textColor = interpolateWheelColor(
                    distance = normalizedDistance,
                    center = colors.paper,
                    near = colors.textSecondary,
                    mid = colors.textTertiary,
                    far = colors.iconInactive,
                )

                Box(
                    modifier = Modifier
                        .width(highlightWidth)
                        .height(effectiveItemHeight)
                        .clickable(
                            onClick = {
                                if (index != centeredIndex) {
                                    scope.launch { listState.animateScrollToItem(index) }
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    PromiseText(
                        text = valueFormatter(values[index]),
                        style = type.wheel,
                        color = textColor,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    )
                }
            }
        }
    }
}

private fun interpolateWheelScale(distance: Float): Float = when {
    distance <= 1f -> lerpFloat(1f, 0.75f, distance.coerceIn(0f, 1f))
    distance <= 2f -> lerpFloat(0.75f, 0.583f, (distance - 1f).coerceIn(0f, 1f))
    else -> lerpFloat(0.583f, 0.458f, (distance - 2f).coerceIn(0f, 1f))
}

private fun interpolateWheelColor(
    distance: Float,
    center: Color,
    near: Color,
    mid: Color,
    far: Color,
): Color = when {
    distance <= 1f -> lerpColor(center, near, distance.coerceIn(0f, 1f))
    distance <= 2f -> lerpColor(near, mid, (distance - 1f).coerceIn(0f, 1f))
    else -> lerpColor(mid, far, (distance - 2f).coerceIn(0f, 1f))
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction
