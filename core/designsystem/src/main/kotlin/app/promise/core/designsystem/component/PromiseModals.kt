package app.promise.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.theme.PromiseLayout
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.designsystem.theme.solidBlockLedge
import kotlinx.coroutines.launch

@Stable
class PromiseOverlaySheetEntry(
    initialVisible: Boolean,
    initialOnDismiss: () -> Unit,
    initialContent: @Composable ColumnScope.() -> Unit,
) {
    var visible by mutableStateOf(initialVisible)
    var onDismiss by mutableStateOf(initialOnDismiss)
    var content by mutableStateOf(initialContent)
}

/**
 * Root-level overlay host state mounted in PromiseAppShell above PromiseBottomNav and outside
 * system-bar inset padding, so modal scrims cover the entire screen and sheets hug the keyboard
 * with zero bottom-nav gap.
 */
@Stable
class PromiseOverlayHostState {
    private val _entries = mutableStateListOf<PromiseOverlaySheetEntry>()
    val entries: List<PromiseOverlaySheetEntry> get() = _entries

    fun register(entry: PromiseOverlaySheetEntry) {
        if (entry !in _entries) {
            _entries.add(entry)
        }
    }

    fun unregister(entry: PromiseOverlaySheetEntry) {
        _entries.remove(entry)
    }
}

val LocalPromiseOverlayHost = compositionLocalOf<PromiseOverlayHostState?> { null }

@Composable
fun rememberPromiseOverlayHostState(): PromiseOverlayHostState = remember { PromiseOverlayHostState() }

@Composable
fun PromiseOverlayHost(
    state: PromiseOverlayHostState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        state.entries.forEach { entry ->
            key(entry) {
                PromiseSheetModalSurface(
                    visible = entry.visible,
                    onDismiss = entry.onDismiss,
                    applyNavigationBarPadding = true,
                    content = entry.content,
                )
            }
        }
    }
}

/**
 * Pure Foundation Tactile Night bottom modal sheet (Zero Material 3).
 * Automatically portals into [LocalPromiseOverlayHost] when mounted inside PromiseAppShell so
 * scrims cover the bottom navigation bar & system bars and sheets hug the IME without a 60dp gap.
 */
@Composable
fun PromiseSheetModal(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val overlayHost = LocalPromiseOverlayHost.current
    if (overlayHost != null) {
        val entry = remember {
            PromiseOverlaySheetEntry(
                initialVisible = visible,
                initialOnDismiss = onDismiss,
                initialContent = content,
            )
        }
        SideEffect {
            entry.visible = visible
            entry.onDismiss = onDismiss
            entry.content = content
        }
        DisposableEffect(overlayHost, entry) {
            overlayHost.register(entry)
            onDispose { overlayHost.unregister(entry) }
        }
    } else {
        PromiseSheetModalSurface(
            visible = visible,
            onDismiss = onDismiss,
            applyNavigationBarPadding = false,
            modifier = modifier,
            content = content,
        )
    }
}

@Composable
private fun PromiseSheetModalSurface(
    visible: Boolean,
    onDismiss: () -> Unit,
    applyNavigationBarPadding: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PromiseTheme.colors
    val scrimInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }
    val sheetShape = PromiseShapes.sheet
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.88f
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            dragOffsetY.snapTo(0f)
        }
    }

    val dragState = rememberDraggableState { delta ->
        scope.launch {
            dragOffsetY.snapTo((dragOffsetY.value + delta).coerceAtLeast(0f))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC205060E))
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(tween(150)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(180),
            ) + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = PromiseLayout.maxContentWidth)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffsetY.value }
                    .heightIn(max = maxSheetHeight)
                    .clip(sheetShape)
                    .background(colors.inkNight)
                    .drawWithContent {
                        drawContent()
                        // Draw top arc + left/right borders ONLY (no bottom stroke)
                        val sw = PromiseLedge.stroke.toPx()
                        val half = sw / 2f
                        val r = PromiseShapes.sheetRadius.toPx().coerceAtMost(size.width / 2f)
                        val strokePath = Path().apply {
                            moveTo(half, size.height)
                            lineTo(half, r)
                            arcTo(
                                rect = Rect(half, half, r * 2f - half, r * 2f - half),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(size.width - r, half)
                            arcTo(
                                rect = Rect(size.width - r * 2f + half, half, size.width - half, r * 2f - half),
                                startAngleDegrees = 270f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false,
                            )
                            lineTo(size.width - half, size.height)
                        }
                        drawPath(strokePath, color = colors.slateRaised, style = Stroke(width = sw))
                    }
                    .clickable(
                        interactionSource = sheetInteraction,
                        indication = null,
                        onClick = {}, // absorb taps inside sheet
                    )
                    .then(
                        if (applyNavigationBarPadding) {
                            Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        } else {
                            Modifier
                        },
                    )
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 18.dp),
            ) {
                // Generous draggable top handle zone (drag down >= 96dp to dismiss)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (dragOffsetY.value >= dismissThresholdPx || velocity > 1_200f) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.72f,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.slateRaised),
                    )
                }

                content()
            }
        }
    }
}

/**
 * Unified modal sheet header with accessible 48dp Close button (contentDescription = "Close").
 */
@Composable
fun PromiseSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leadingIcon?.invoke()
            PromiseText(
                text = title,
                style = type.headline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(PromiseLayout.minTouch)
                .semantics { contentDescription = "Close" }
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.CenterEnd,
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Close,
                tint = colors.textSecondary,
                size = 22.dp,
            )
        }
    }
}

/**
 * Retains the last non-null toast item during the 150ms fade-out animation so feedback pills
 * never vanish abruptly when state clears to null.
 */
@Composable
fun <T> PromiseToastHost(
    toast: T?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<T?>(null) }
    val shown = toast ?: last
    SideEffect {
        if (toast != null) last = toast
    }
    AnimatedVisibility(
        visible = toast != null,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(150)),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(150)),
        modifier = modifier,
    ) {
        shown?.let { content(it) }
    }
}

/**
 * Pure Foundation Tactile Night text input (Zero Material OutlinedTextField).
 */
@Composable
fun PromiseTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var isFocused by remember { mutableStateOf(false) }
    val shape = PromiseShapes.field
    val borderColor = when {
        isError -> colors.rose
        isFocused -> colors.violet
        else -> colors.slateRaised
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = type.title.copy(
            color = colors.paper,
            textDirection = TextDirection.Content,
        ),
        cursorBrush = SolidColor(if (isError) colors.rose else colors.violet),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onGo = { onImeAction?.invoke() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.inkNight)
                    .border(width = PromiseLedge.stroke, color = borderColor, shape = shape)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    PromiseText(
                        text = placeholder,
                        style = type.title,
                        color = colors.textTertiary,
                    )
                }
                innerTextField()
            }
        },
    )
}

/**
 * Solid Rose destructive button following DESIGN.md's solid-fill + darkened-ledge rule.
 */
@Composable
fun PromiseDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = if (enabled) colors.rose else colors.slateRaised,
        ledgeColor = if (enabled) colors.rose.solidBlockLedge() else colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = PromiseLedge.card,
        onClick = onClick,
        enabled = enabled,
        contentAlignment = Alignment.Center,
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        PromiseText(
            text = text,
            style = PromiseTheme.typography.button,
            color = if (enabled) colors.inkNight else colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Two-option tactile pill selector (Zero tonal translucent badges).
 * Active segment uses solid Paper #F4F2FF with #090B18 label; inactive uses Slate Raised #222430.
 */
@Composable
fun PromiseSegmentedPair(
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
    modifier: Modifier = Modifier,
    leftLeading: (@Composable () -> Unit)? = null,
    rightLeading: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TactileLedgeBox(
            fillColor = if (isLeftSelected) colors.paper else colors.slateRaised,
            ledgeColor = if (isLeftSelected) colors.paperLedge else colors.slateLedge,
            cornerRadius = 999.dp,
            ledgeHeight = PromiseLedge.chip,
            onClick = onSelectLeft,
            contentAlignment = Alignment.Center,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier
                .weight(1f)
                .height(46.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leftLeading?.invoke()
                PromiseText(
                    text = leftLabel,
                    style = type.title,
                    color = if (isLeftSelected) colors.inkNight else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        TactileLedgeBox(
            fillColor = if (!isLeftSelected) colors.paper else colors.slateRaised,
            ledgeColor = if (!isLeftSelected) colors.paperLedge else colors.slateLedge,
            cornerRadius = 999.dp,
            ledgeHeight = PromiseLedge.chip,
            onClick = onSelectRight,
            contentAlignment = Alignment.Center,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier
                .weight(1f)
                .height(46.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rightLeading?.invoke()
                PromiseText(
                    text = rightLabel,
                    style = type.title,
                    color = if (!isLeftSelected) colors.inkNight else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Floating tactile toast pill for instant XP deltas, revocations, Super Streak, or Rank-Up notices.
 */
@Composable
fun PromiseFeedbackPill(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    TactileLedgeBox(
        fillColor = colors.slateRaised,
        ledgeColor = colors.slateLedge,
        cornerRadius = 999.dp,
        ledgeHeight = PromiseLedge.chip,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingIcon?.invoke()
            PromiseText(
                text = text,
                style = PromiseTheme.typography.sectionLabel,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
