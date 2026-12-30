package app.promise.core.designsystem.component

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.NavTabIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseNavIcon
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.designsystem.theme.solidBlockLedge
import kotlinx.coroutines.delay

/**
 * Pure Compose text wrapper (zero Material LocalContentColor dependencies) with automatic
 * BiDi content direction so Persian/RTL user-authored strings render cleanly inside the LTR shell.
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
    val resolvedDirection = if (style.textDirection == TextDirection.Unspecified) {
        TextDirection.Content
    } else {
        style.textDirection
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textDirection = resolvedDirection),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * Draws a physical surface with a tapered solid bottom ledge (zero drop shadow, zero blur)
 * that sinks smoothly to zero ledge on press with immediate press-down haptic feedback
 * and a 90ms minimum visual press hold for crisp tactile feel on quick taps.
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
    val haptics = LocalHapticFeedback.current
    val currentHapticsEnabled by rememberUpdatedState(PromiseTheme.hapticsEnabled)
    val isInteractive = (onClick != null || onLongClick != null) && enabled

    var sunk by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource, isInteractive) {
        if (!isInteractive) {
            sunk = false
            return@LaunchedEffect
        }
        var pressedAt = 0L
        interactionSource.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    pressedAt = SystemClock.uptimeMillis()
                    sunk = true
                    if (currentHapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }

                is PressInteraction.Release -> {
                    val remaining = (90L - (SystemClock.uptimeMillis() - pressedAt)).coerceAtLeast(0L)
                    if (remaining > 0L) delay(remaining)
                    sunk = false
                }

                is PressInteraction.Cancel -> {
                    sunk = false
                }
            }
        }
    }

    val sinkTarget = if (isInteractive && sunk) ledgeHeight else 0.dp
    val pressOffset by animateDpAsState(
        targetValue = sinkTarget,
        animationSpec = if (sunk) {
            tween(durationMillis = 75)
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
            onClick = { onClick?.invoke() },
            onLongClick = {
                if (currentHapticsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onLongClick()
            },
        )

        onClick != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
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
            .graphicsLayer { translationY = pressOffset.toPx() }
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
        ledgeHeight = PromiseLedge.card,
        onClick = onClick,
        enabled = enabled,
        contentAlignment = Alignment.Center,
        contentPadding = PaddingValues(horizontal = 20.dp),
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
    enabled: Boolean = true,
) {
    val colors = PromiseTheme.colors
    Box(
        modifier = modifier.heightIn(min = PromiseLayout.minTouch),
        contentAlignment = Alignment.Center,
    ) {
        TactileLedgeBox(
            fillColor = if (enabled) colors.slateRaised else colors.drawerPanel,
            ledgeColor = if (enabled) colors.slateLedge else colors.inkNight,
            cornerRadius = 999.dp,
            ledgeHeight = PromiseLedge.chip,
            onClick = onClick,
            enabled = enabled,
            contentAlignment = Alignment.Center,
            contentPadding = PaddingValues(horizontal = 18.dp),
            modifier = Modifier.height(40.dp),
        ) {
            PromiseText(
                text = text,
                style = PromiseTheme.typography.meta,
                color = if (enabled) colors.paper else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PromiseOutlinedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PromiseLayout.rowPadding,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.inkNight,
        ledgeColor = colors.slateRaised,
        cornerRadius = PromiseShapes.cardRadius,
        ledgeHeight = PromiseLedge.card,
        strokeWidth = PromiseLedge.stroke,
        onClick = onClick,
        onLongClick = onLongClick,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

/**
 * Flat non-interactive outlined row (zero bottom ledge) for read-only metadata,
 * locked levels, and informational lists so non-tappable items never masquerade as buttons.
 */
@Composable
fun PromiseInfoRow(
    modifier: Modifier = Modifier,
    fillColor: Color = PromiseTheme.colors.inkNight,
    borderColor: Color = PromiseTheme.colors.slateRaised,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(PromiseShapes.card)
            .background(fillColor)
            .border(width = PromiseLedge.stroke, color = borderColor, shape = PromiseShapes.card)
            .padding(contentPadding),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

@Composable
fun PromisePromoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = PromiseTheme.colors
    if (onClick != null) {
        TactileLedgeBox(
            fillColor = colors.violetDeep,
            ledgeColor = colors.violetDeepTrack,
            cornerRadius = PromiseShapes.cardRadius,
            ledgeHeight = PromiseLedge.card,
            onClick = onClick,
            contentPadding = contentPadding,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(PromiseShapes.card)
                .background(colors.violetDeep)
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun PromiseChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.slateRaised,
        ledgeColor = colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = PromiseLedge.chip,
        onClick = onClick,
        contentPadding = PaddingValues(start = 11.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 40.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingIcon?.invoke()
            PromiseText(
                text = label,
                style = PromiseTheme.typography.meta.copy(fontSize = PromiseTheme.typography.body.fontSize),
                color = colors.paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailingIcon?.invoke()
        }
    }
}

/**
 * Unified compact tactile option pill replacing inline deadline/filter/choice pills across screens.
 */
@Composable
fun PromiseOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = PromiseTheme.colors.paper,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val fill = if (selected) accentColor else colors.slateRaised
    val ledge = if (selected) {
        if (accentColor == colors.paper) colors.paperLedge else accentColor.solidBlockLedge()
    } else {
        colors.slateLedge
    }
    val textColor = if (selected) colors.inkNight else colors.paper

    Box(
        modifier = modifier.heightIn(min = PromiseLayout.minTouch),
        contentAlignment = Alignment.Center,
    ) {
        TactileLedgeBox(
            fillColor = fill,
            ledgeColor = ledge,
            cornerRadius = 999.dp,
            ledgeHeight = PromiseLedge.compact,
            onClick = onClick,
            contentAlignment = Alignment.Center,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
            modifier = Modifier.heightIn(min = 38.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leadingIcon?.invoke()
                PromiseText(
                    text = label,
                    style = PromiseTheme.typography.meta,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                trailingIcon?.invoke()
            }
        }
    }
}

/**
 * Standard 56dp top bar with 48dp leading/trailing touch slots and centered Bricolage title.
 */
@Composable
fun PromiseTopBar(
    title: String,
    modifier: Modifier = Modifier,
    titleAlpha: Float = 1f,
    onBack: (() -> Unit)? = null,
    backContentDescription: String = "Back",
    leadingSlot: (@Composable BoxScope.() -> Unit)? = null,
    trailingSlot: (@Composable BoxScope.() -> Unit)? = null,
) {
    val type = PromiseTheme.typography
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PromiseLayout.topBarHeight)
            .padding(horizontal = 8.dp),
    ) {
        when {
            leadingSlot != null -> Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .heightIn(min = PromiseLayout.minTouch),
                contentAlignment = Alignment.CenterStart,
                content = leadingSlot,
            )

            onBack != null -> Box(
                modifier = Modifier
                    .size(PromiseLayout.minTouch)
                    .align(Alignment.CenterStart)
                    .semantics { contentDescription = backContentDescription }
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                PromiseMinimalIcon(icon = MinimalIcon.Back, size = 24.dp)
            }
        }

        if (titleAlpha > 0.005f) {
            PromiseText(
                text = title,
                style = type.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp)
                    .graphicsLayer { alpha = titleAlpha },
            )
        }

        if (trailingSlot != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .heightIn(min = PromiseLayout.minTouch),
                contentAlignment = Alignment.CenterEnd,
                content = trailingSlot,
            )
        }
    }
}

/**
 * Calm tactile secondary pill button (#222430 Slate Raised fill + 3.5dp #161822 bottom ledge)
 * used opposite section headings (+ Add, Manage, Books, Exam, Reroll) inside a 48dp touch target
 * so section actions do not compete with the single Paper white bottom CTA.
 */
@Composable
fun PromiseCompactPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillColor: Color = PromiseTheme.colors.slateRaised,
    ledgeColor: Color = PromiseTheme.colors.slateLedge,
    contentColor: Color = PromiseTheme.colors.paper,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val effectiveFill = if (enabled) fillColor else colors.slateRaised
    val effectiveLedge = if (enabled) ledgeColor else colors.slateLedge
    val effectiveContent = if (enabled) contentColor else colors.textTertiary

    Box(
        modifier = modifier.heightIn(min = PromiseLayout.minTouch),
        contentAlignment = Alignment.Center,
    ) {
        TactileLedgeBox(
            fillColor = effectiveFill,
            ledgeColor = effectiveLedge,
            cornerRadius = 999.dp,
            ledgeHeight = PromiseLedge.compact,
            onClick = onClick,
            enabled = enabled,
            contentAlignment = Alignment.Center,
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 34.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leadingIcon?.invoke()
                PromiseText(
                    text = text,
                    style = PromiseTheme.typography.button.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 14.sp,
                    ),
                    color = effectiveContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Standard section header (Bricolage Bold 21sp Paper) with optional quiet count
 * and calm Slate Raised tactile pill action button.
 */
@Composable
fun PromiseSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    countLabel: String? = null,
    actionLabel: String? = null,
    actionIcon: MinimalIcon? = null,
    actionColor: Color = PromiseTheme.colors.paper,
    onActionClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PromiseText(
                text = title,
                style = type.sectionTitle,
                color = colors.paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (countLabel != null) {
                PromiseText(
                    text = countLabel,
                    style = type.meta,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
        when {
            trailingContent != null -> trailingContent()
            actionLabel != null && onActionClick != null -> {
                val useCustomAccent = actionColor != colors.paper &&
                    actionColor != colors.violet &&
                    actionColor != colors.textSecondary
                val btnContent = if (useCustomAccent) actionColor else colors.paper
                val cleanLabel = actionLabel.removePrefix("+ ").removePrefix("+")
                val resolvedIcon = actionIcon ?: if (actionLabel.startsWith("+")) MinimalIcon.Plus else null
                PromiseCompactPrimaryButton(
                    text = cleanLabel,
                    onClick = onActionClick,
                    fillColor = colors.slateRaised,
                    ledgeColor = colors.slateLedge,
                    contentColor = btnContent,
                    leadingIcon = resolvedIcon?.let { icon ->
                        {
                            PromiseMinimalIcon(
                                icon = icon,
                                tint = btnContent,
                                size = 14.dp,
                            )
                        }
                    },
                )
            }

            actionLabel != null -> PromiseText(
                text = actionLabel,
                style = type.meta,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Smooth background-colored bottom fade veil drawn over the bottom edge of scrollable content
 * whenever more content continues below (`scrollState.canScrollForward`), fading out cleanly
 * once scrolled to the end. Never intercepts touch input.
 */
@Composable
fun PromiseBottomScrollFade(
    visible: Boolean,
    modifier: Modifier = Modifier,
    fadeColor: Color = PromiseTheme.colors.inkNight,
    height: Dp = 44.dp,
) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(180),
        label = "bottom_scroll_fade_alpha",
    )
    if (alpha > 0.01f) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .graphicsLayer { this.alpha = alpha }
                .background(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.68f to fadeColor.copy(alpha = 0.84f),
                        1f to fadeColor,
                    ),
                ),
        )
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
    val spineColor = fillColor.solidBlockLedge()
    TactileLedgeBox(
        fillColor = fillColor,
        ledgeColor = spineColor,
        cornerRadius = PromiseShapes.blockRadius,
        ledgeHeight = PromiseLedge.chip,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.heightIn(min = 84.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .clip(PromiseShapes.block)
                .drawBehind {
                    drawRect(
                        color = spineColor,
                        topLeft = Offset.Zero,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
                .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PromiseText(
                    text = title,
                    style = PromiseTheme.typography.title,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = subtitle,
                    style = PromiseTheme.typography.meta,
                    color = ink.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Right-aligned exact 26dp completion ring (never placed on the left) with inset 2.5dp stroke
 * and crisp spring scale entrance for the checkmark.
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
    val checkScale = remember { Animatable(if (checked) 1f else 0.4f) }
    LaunchedEffect(checked) {
        if (checked) {
            checkScale.snapTo(0.4f)
            checkScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
            )
        } else {
            checkScale.snapTo(0.4f)
        }
    }

    Box(
        modifier = modifier
            .size(26.dp)
            .semantics {
                stateDescription = if (checked) "Completed" else "Incomplete"
            }
            .drawBehind {
                val sw = 2.5.dp.toPx()
                val radius = (size.minDimension - sw) / 2f
                drawCircle(color = fill, radius = radius)
                drawCircle(color = colors.violet, radius = radius, style = Stroke(width = sw))
            },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Check,
                tint = colors.inkNight,
                size = 15.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = checkScale.value
                    scaleY = checkScale.value
                },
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

/**
 * Pill progress bar that keeps zero truly empty and ensures any non-zero progress renders
 * at least a full circular pill (`width >= height`) so low percentages never collapse into slivers.
 */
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
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            },
    ) {
        val r = size.height / 2f
        val corner = CornerRadius(r, r)
        drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
        if (clamped > 0f && animated > 0.001f) {
            val fillWidth = (size.width * animated).coerceAtLeast(size.height).coerceAtMost(size.width)
            drawRoundRect(
                color = fillColor,
                size = Size(fillWidth, size.height),
                cornerRadius = corner,
            )
        }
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
    val iconScale = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            iconScale.snapTo(0.86f)
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
            )
        }
    }

    Box(
        modifier = Modifier
            .weight(1f)
            .size(PromiseLayout.minTouch)
            .semantics {
                contentDescription = tabLabel
                semanticsSelected = selected
            }
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PromiseNavIcon(
            tab = tab,
            selected = selected,
            size = 27.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale.value
                scaleY = iconScale.value
            },
        )
    }
}
