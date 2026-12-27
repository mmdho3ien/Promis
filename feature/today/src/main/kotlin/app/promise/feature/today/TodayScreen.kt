package app.promise.feature.today

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme
import androidx.compose.foundation.clickable

@Composable
fun TodayRoute(
    onOpenRoutines: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    var signalOneDone by rememberSaveable { mutableStateOf(false) }
    var signalTwoDone by rememberSaveable { mutableStateOf(true) }
    var noiseOneDone by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Top live stat header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Menu,
                size = 24.dp,
                modifier = Modifier.clickable(onClick = onOpenRoutines),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatCounter(value = "0", icon = StickerIcon.Bolt, color = colors.xpBlue)
                StatCounter(value = "0", icon = StickerIcon.Flame, color = colors.streakOrange)
                StatCounter(value = "0", icon = StickerIcon.Freeze, color = colors.sky)
            }
            PromiseMinimalIcon(
                icon = MinimalIcon.Gear,
                size = 25.dp,
                modifier = Modifier.clickable(onClick = onOpenSettings),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // Living Flame Hero Card (Zero mascot)
            PromisePromoCard(contentPadding = PaddingValues(20.dp)) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PromiseStickerIcon(
                            icon = StickerIcon.Flame,
                            accentColor = colors.streakOrange,
                            size = 38.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                PromiseText(text = "Ignite Today", style = type.headline)
                                PromiseText(
                                    text = "0 / 30m",
                                    style = type.meta,
                                    color = colors.textSecondary,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            PromiseText(
                                text = "1 Signal + 30m study lights your streak",
                                style = type.body,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    PromiseProgressBar(
                        progress = if (signalOneDone || signalTwoDone) 0.5f else 0.12f,
                        trackColor = colors.violetDeepTrack,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionRow(title = "Morning Routines", trailing = "Manage", onTrailingClick = onOpenRoutines)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PromiseChip(
                    label = "Hydrate 0/8",
                    onClick = onOpenRoutines,
                    leadingIcon = {
                        PromiseStickerIcon(icon = StickerIcon.Droplet, accentColor = colors.xpBlue, size = 23.dp)
                    },
                )
                PromiseChip(
                    label = "Read 10 pages",
                    onClick = onOpenRoutines,
                    leadingIcon = {
                        PromiseStickerIcon(icon = StickerIcon.Book, accentColor = colors.mint, size = 23.dp)
                    },
                )
                PromiseChip(
                    label = "Stretch",
                    onClick = onOpenRoutines,
                    leadingIcon = {
                        PromiseStickerIcon(icon = StickerIcon.Sun, accentColor = colors.sun, size = 23.dp)
                    },
                )
            }

            Spacer(Modifier.height(22.dp))
            SectionRow(title = "Signal", trailing = "2 of 3", trailingColor = colors.violet)
            Spacer(Modifier.height(10.dp))
            TaskCard(
                title = "Define your top high-leverage Signal",
                subtitle = "Signal · 80 XP",
                checked = signalOneDone,
                onToggle = { signalOneDone = !signalOneDone },
                leading = {
                    PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.streakOrange, size = 29.dp)
                },
            )
            Spacer(Modifier.height(10.dp))
            TaskCard(
                title = "Lock Tactile Night foundation",
                subtitle = "Promise v1 · 80 XP",
                checked = signalTwoDone,
                onToggle = { signalTwoDone = !signalTwoDone },
                leading = {
                    PromiseStickerIcon(icon = StickerIcon.Rocket, accentColor = colors.streakOrange, size = 29.dp)
                },
            )

            Spacer(Modifier.height(22.dp))
            SectionRow(title = "Noise", trailing = "+ Add")
            Spacer(Modifier.height(10.dp))
            TaskCard(
                title = "Review daily inbox",
                subtitle = "15 XP",
                checked = noiseOneDone,
                onToggle = { noiseOneDone = !noiseOneDone },
                leading = {
                    PromiseMinimalIcon(
                        icon = MinimalIcon.Checklist,
                        tint = if (noiseOneDone) colors.textTertiary else colors.textSecondary,
                        size = 25.dp,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
        }

        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            PromisePrimaryButton(
                text = "Start Focus",
                onClick = onStartFocus,
                trailingIcon = { PromiseFlatBoltIcon(color = colors.xpBlue, size = 21.dp) },
            )
        }
    }
}

@Composable
private fun StatCounter(
    value: String,
    icon: StickerIcon,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PromiseText(text = value, style = PromiseTheme.typography.stat, color = color)
        PromiseStickerIcon(icon = icon, accentColor = color, size = 23.dp)
    }
}

@Composable
private fun SectionRow(
    title: String,
    trailing: String,
    trailingColor: androidx.compose.ui.graphics.Color = PromiseTheme.colors.textSecondary,
    onTrailingClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        PromiseText(
            text = title,
            style = PromiseTheme.typography.sectionLabel,
            color = PromiseTheme.colors.textSecondary,
        )
        PromiseText(
            text = trailing,
            style = PromiseTheme.typography.meta,
            color = trailingColor,
            modifier = if (onTrailingClick != null) Modifier.clickable(onClick = onTrailingClick) else Modifier,
        )
    }
}

@Composable
private fun TaskCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading()
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(
                    text = title,
                    style = type.title,
                    color = if (checked) colors.textTertiary else colors.paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PromiseText(
                    text = subtitle,
                    style = type.body,
                    color = if (checked) colors.iconInactive else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PromiseCompletionRing(checked = checked)
        }
    }
}
