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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.promise.core.designsystem.theme.BricolageGrotesqueFamily
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Tactile Night vertical Drum Wheel Picker (DESIGN.md):
 * - #090B18 wheel with centered #222430 highlight box (148 x 72dp, 26dp radius).
 * - Numbers in Bricolage Grotesque 800: selected 48sp #F4F2FF, ±1 36sp #A09FB1,
 *   ±2 28sp #646672, ±3 22sp #4F515E.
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
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled by rememberUpdatedState(PromiseTheme.hapticsEnabled)
    val latestOnSelected by rememberUpdatedState(onValueSelected)
    val scope = rememberCoroutineScope()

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

    val totalHeight = itemHeight * (visibleSideCount * 2 + 1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight),
        contentAlignment = Alignment.Center,
    ) {
        // Centered #222430 highlight box (148 x 72dp, 26dp radius)
        Box(
            modifier = Modifier
                .width(highlightWidth)
                .height(72.dp)
                .clip(PromiseShapes.wheelBox)
                .background(colors.slateRaised),
        )

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight * visibleSideCount),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight),
        ) {
            items(count = values.size, key = { values[it] }) { index ->
                val distance = abs(index - centeredIndex)
                val fontSize = when (distance) {
                    0 -> 46.sp
                    1 -> 34.sp
                    2 -> 26.sp
                    else -> 22.sp
                }
                val textColor = when (distance) {
                    0 -> colors.paper
                    1 -> colors.textSecondary
                    2 -> colors.textTertiary
                    else -> colors.iconInactive
                }

                Box(
                    modifier = Modifier
                        .width(highlightWidth)
                        .height(itemHeight)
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
                        style = PromiseTheme.typography.display.copy(
                            fontFamily = BricolageGrotesqueFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = fontSize,
                            lineHeight = fontSize,
                        ),
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
