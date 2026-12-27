package app.promise.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.theme.PromiseTheme
import app.promise.core.designsystem.theme.solidBlockLedge

/**
 * Pure Foundation Tactile Night bottom modal sheet (Zero Material 3).
 * Uses #090B18 ink-night surface with a #222430 border, centered handle pill, and IME padding.
 */
@Composable
fun PromiseSheetModal(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PromiseTheme.colors
    val scrimInteraction = remember { MutableInteractionSource() }
    val sheetInteraction = remember { MutableInteractionSource() }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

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
                    .fillMaxWidth()
                    .imePadding()
                    .clip(sheetShape)
                    .background(colors.inkNight)
                    .border(width = 1.5.dp, color = colors.slateRaised, shape = sheetShape)
                    .clickable(
                        interactionSource = sheetInteraction,
                        indication = null,
                        onClick = {}, // absorb taps inside sheet
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.slateRaised),
                )
                Spacer(Modifier.height(16.dp))
                content()
                Spacer(Modifier.height(8.dp))
            }
        }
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
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (isFocused) colors.violet else colors.slateRaised

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = type.title.copy(color = colors.paper),
        cursorBrush = SolidColor(colors.violet),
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
                    .border(width = 1.5.dp, color = borderColor, shape = shape)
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
        ledgeHeight = 4.5.dp,
        onClick = onClick,
        enabled = enabled,
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        PromiseText(
            text = text,
            style = PromiseTheme.typography.button,
            color = if (enabled) colors.inkNight else colors.textTertiary,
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
            ledgeHeight = 4.dp,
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
                )
            }
        }

        TactileLedgeBox(
            fillColor = if (!isLeftSelected) colors.paper else colors.slateRaised,
            ledgeColor = if (!isLeftSelected) colors.paperLedge else colors.slateLedge,
            cornerRadius = 999.dp,
            ledgeHeight = 4.dp,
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
        ledgeHeight = 4.dp,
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
            )
        }
    }
}
