package app.promise.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected as semanticsSelected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.NavTabIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseNavIcon
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.designsystem.theme.solidBlockLedge
import kotlin.math.roundToInt

/**
 * Pure Compose text wrapper (zero Material LocalContentColor dependencies).
 */
@Composable
fun PromiseText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = PromiseTheme.colors.paper,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * Draws a physical surface with a tapered solid bottom ledge (zero drop shadow, zero blur)
 * that sinks smoothly by [sinkDistance] when pressed.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TactileLedgeBox(
    fillColor: Color,
    ledgeColor: Color,
    cornerRadius: Dp,
    ledgeHeight: Dp,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled

    val isInteractive = (onClick != null || onLongClick != null) && enabled
    val sinkTarget = if (isInteractive && isPressed) (ledgeHeight - 1.dp).coerceAtLeast(0.dp) else 0.dp
    val pressOffset by animateDpAsState(
        targetValue = sinkTarget,
        animationSpec = if (isPressed) {
            tween(durationMillis = 80)
        } else {
            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "ledge_sink",
    )

    val clickModifier = when {
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = {
                if (onClick != null) {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            },
            onLongClick = {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )

        onClick != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )

        else -> Modifier
    }

    Box(
        modifier = modifier
            .then(clickModifier)
            .drawBehind {
                val rPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                val swPx = strokeWidth.toPx()
                val ledgePx = ledgeHeight.toPx()
                val sinkPx = pressOffset.toPx()

                // Outer rounded shape (creates both the border and the tapered bottom crescent ledge)
                drawRoundRect(
                    color = ledgeColor,
                    topLeft = Offset(0f, sinkPx),
                    size = Size(size.width, (size.height - sinkPx).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(rPx, rPx),
                )

                // Inner top face shifted above the bottom ledge
                val innerTop = sinkPx + swPx
                val innerBottomInset = (ledgePx - sinkPx).coerceAtLeast(swPx)
                val innerHeight = (size.height - innerTop - innerBottomInset).coerceAtLeast(0f)
                val innerWidth = (size.width - swPx * 2f).coerceAtLeast(0f)
                val innerRadius = (rPx - swPx).coerceAtLeast(0f)

                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(swPx, innerTop),
                    size = Size(innerWidth, innerHeight),
                    cornerRadius = CornerRadius(innerRadius, innerRadius),
                )
            }
            .offset { IntOffset(0, pressOffset.roundToPx()) }
            .padding(bottom = ledgeHeight)
            .padding(contentPadding),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
fun PromisePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = if (enabled) colors.paper else colors.slateRaised,
        ledgeColor = if (enabled) colors.paperLedge else colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = 4.5.dp,
        onClick = onClick,
        enabled = enabled,
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(
                text = text,
                style = PromiseTheme.typography.button,
                color = if (enabled) colors.inkNight else colors.textTertiary,
            )
            trailingIcon?.invoke()
        }
    }
}

@Composable
fun PromiseSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(PromiseShapes.pill)
            .background(colors.slateRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        PromiseText(
            text = text,
            style = PromiseTheme.typography.sectionLabel.copy(fontSize = PromiseTheme.typography.body.fontSize),
            color = colors.paper,
        )
    }
}

@Composable
fun PromiseOutlinedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.inkNight,
        ledgeColor = colors.slateRaised,
        cornerRadius = PromiseShapes.cardRadius,
        ledgeHeight = 4.5.dp,
        strokeWidth = 1.5.dp,
        onClick = onClick,
        onLongClick = onLongClick,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
fun PromisePromoCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(PromiseShapes.card)
            .background(PromiseTheme.colors.violetDeep)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun PromiseChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.slateRaised,
        ledgeColor = colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = 4.dp,
        onClick = onClick,
        contentPadding = PaddingValues(start = 11.dp, end = 16.dp),
        contentAlignment = Alignment.Center,
        modifier = modifier.height(40.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingIcon?.invoke()
            PromiseText(
                text = label,
                style = PromiseTheme.typography.meta.copy(fontSize = PromiseTheme.typography.body.fontSize),
                color = colors.paper,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun PromiseBookTile(
    title: String,
    subtitle: String,
    fillColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = PromiseTheme.colors.inkNight
    TactileLedgeBox(
        fillColor = fillColor,
        ledgeColor = fillColor.solidBlockLedge(),
        cornerRadius = PromiseShapes.blockRadius,
        ledgeHeight = 4.dp,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 14.dp),
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PromiseText(
                text = title,
                style = PromiseTheme.typography.title,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PromiseText(
                text = subtitle,
                style = PromiseTheme.typography.meta,
                color = ink.copy(alpha = 0.68f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Right-aligned 26dp completion ring (never placed on the left).
 */
@Composable
fun PromiseCompletionRing(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val fill by animateColorAsState(
        targetValue = if (checked) colors.violet else Color.Transparent,
        animationSpec = tween(150),
        label = "ring_fill",
    )
    Box(
        modifier = modifier
            .size(26.dp)
            .semantics {
                stateDescription = if (checked) "Completed" else "Incomplete"
            }
            .drawBehind {
                drawCircle(color = fill)
                drawCircle(color = colors.violet, style = Stroke(width = 2.4.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Check,
                tint = colors.inkNight,
                size = 16.dp,
            )
        }
    }
}

@Composable
fun PromiseSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.paper else colors.slateRaised,
        animationSpec = tween(180),
        label = "switch_track",
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) colors.inkNight else colors.textSecondary,
        animationSpec = tween(180),
        label = "switch_knob",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 26.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "switch_offset",
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .semantics {
                toggleableState = ToggleableState(checked)
                stateDescription = if (checked) "On" else "Off"
            }
            .clickable(
                role = Role.Switch,
                onClick = {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}

@Composable
fun PromiseProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = PromiseTheme.colors.violet,
    trackColor: Color = PromiseTheme.colors.slateRaised,
    height: Dp = 8.dp,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "progress_fill",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            }
            .clip(CircleShape)
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .clip(CircleShape)
                .background(fillColor),
        )
    }
}

@Composable
fun PromiseBottomNav(
    selectedTab: NavTabIcon,
    onSelectTab: (NavTabIcon) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .background(PromiseTheme.colors.inkNight),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavTabIcon.entries.forEach { tab ->
            NavSlot(
                tab = tab,
                selected = tab == selectedTab,
                onClick = {
                    if (tab != selectedTab) {
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(tab)
                    }
                },
            )
        }
    }
}

@Composable
private fun RowScope.NavSlot(
    tab: NavTabIcon,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tabLabel = when (tab) {
        NavTabIcon.TodayFlame -> "Today"
        NavTabIcon.StudyBook -> "Study"
        NavTabIcon.ProjectsTarget -> "Projects"
        NavTabIcon.ProgressTrophy -> "Progress"
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .size(48.dp)
            .semantics {
                contentDescription = tabLabel
                semanticsSelected = selected
            }
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PromiseNavIcon(tab = tab, selected = selected, size = 27.dp)
    }
}
