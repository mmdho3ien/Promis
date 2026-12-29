package app.promise.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.sound.PromiseSoundCue
import app.promise.core.designsystem.theme.PromiseLedge
import app.promise.core.designsystem.theme.PromiseShapes
import app.promise.core.designsystem.theme.PromiseTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen Tactile Night celebration overlay (Zero Material 3, Zero Mascot).
 * Fires synthesized sound + haptic feedback on presentation and animates a 14-particle
 * geometric spark burst clearing the 96dp emblem (56dp -> 104dp over 820ms).
 */
@Composable
fun PromiseCelebrationOverlay(
    visible: Boolean,
    celebrationKey: Any?,
    eyebrow: String,
    title: String,
    subtitle: String,
    accentColor: Color,
    soundCue: PromiseSoundCue,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    rewardPillText: String? = null,
    emblem: @Composable () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = PromiseTheme.hapticsEnabled
    val soundEnabled = PromiseTheme.soundEffectsEnabled
    val soundPlayer = PromiseTheme.soundPlayer

    // Starts at false so even the very first celebration fades in cleanly on composition
    val visibleState = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) {
        visibleState.targetState = visible
    }

    val burstProgress = remember(celebrationKey) { Animatable(0f) }
    val cardScale = remember(celebrationKey) { Animatable(0.88f) }
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    LaunchedEffect(visible, celebrationKey) {
        if (visible) {
            if (hapticsEnabled) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            if (soundEnabled) {
                soundPlayer.play(soundCue)
            }
            burstProgress.snapTo(0f)
            cardScale.snapTo(0.88f)
            cardScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    LaunchedEffect(visible, celebrationKey) {
        if (visible) {
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820),
            )
        }
    }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xDE05060E))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .graphicsLayer {
                        scaleX = cardScale.value
                        scaleY = cardScale.value
                    }
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}, // absorb taps inside celebration card
                    ),
                contentAlignment = Alignment.Center,
            ) {
                TactileLedgeBox(
                    fillColor = colors.inkNight,
                    ledgeColor = colors.slateRaised,
                    cornerRadius = PromiseShapes.cardRadius,
                    ledgeHeight = PromiseLedge.card,
                    strokeWidth = PromiseLedge.stroke,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.size(220.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GeometricSparkBurst(
                                progress = burstProgress.value,
                                accentColor = accentColor,
                                secondaryColor = colors.paper,
                                modifier = Modifier.fillMaxSize(),
                            )
                            emblem()
                        }

                        PromiseText(
                            text = eyebrow,
                            style = type.overlineCaps.copy(textAlign = TextAlign.Center),
                            color = accentColor,
                        )
                        Spacer(Modifier.height(8.dp))
                        PromiseText(
                            text = title,
                            style = type.display.copy(textAlign = TextAlign.Center),
                            color = colors.paper,
                        )
                        Spacer(Modifier.height(8.dp))
                        PromiseText(
                            text = subtitle,
                            style = type.body.copy(textAlign = TextAlign.Center),
                            color = colors.textSecondary,
                        )

                        if (rewardPillText != null) {
                            Spacer(Modifier.height(18.dp))
                            TactileLedgeBox(
                                fillColor = colors.slateRaised,
                                ledgeColor = colors.slateLedge,
                                cornerRadius = 999.dp,
                                ledgeHeight = PromiseLedge.compact,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PromiseText(
                                    text = rewardPillText,
                                    style = type.sectionLabel,
                                    color = accentColor,
                                    maxLines = 1,
                                )
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                        PromisePrimaryButton(
                            text = "Continue",
                            onClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeometricSparkBurst(
    progress: Float,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val startRadius = 56.dp.toPx()
        val endRadius = 104.dp.toPx()
        val alpha = if (progress < 0.72f) 1f else ((1f - progress) / 0.28f).coerceIn(0f, 1f)
        val eased = 1f - (1f - progress) * (1f - progress)
        val count = 14

        for (i in 0 until count) {
            val angleDeg = i * (360f / count) - 12f
            val angleRad = angleDeg * (PI / 180.0)
            val baseDist = startRadius + (endRadius - startRadius) * eased
            val dist = baseDist * (if (i % 2 == 0) 1f else 0.88f)
            val px = center.x + (cos(angleRad) * dist).toFloat()
            val py = center.y + (sin(angleRad) * dist).toFloat()
            val color = (if (i % 2 == 0) accentColor else secondaryColor).copy(alpha = alpha)

            if (i % 2 == 0) {
                val r = 5.8.dp.toPx() * (1f - 0.35f * progress)
                val diamond = Path().apply {
                    moveTo(px, py - r)
                    lineTo(px + r * 0.72f, py)
                    lineTo(px, py + r)
                    lineTo(px - r * 0.72f, py)
                    close()
                }
                drawPath(diamond, color = color)
            } else {
                drawCircle(
                    color = color,
                    radius = 3.4.dp.toPx() * (1f - 0.3f * progress),
                    center = Offset(px, py),
                )
            }
        }
    }
}
