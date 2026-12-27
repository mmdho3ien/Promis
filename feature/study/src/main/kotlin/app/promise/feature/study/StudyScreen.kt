package app.promise.feature.study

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseBookTile
import app.promise.core.designsystem.component.PromiseChip
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromisePromoCard
import app.promise.core.designsystem.component.PromiseSecondaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme

@Composable
fun StudyRoute(
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PromiseText(text = "Study", style = type.display)
            PromiseChip(
                label = "25:00",
                onClick = {},
                leadingIcon = {
                    PromiseStickerIcon(icon = StickerIcon.Clock, accentColor = colors.xpBlue, size = 22.dp)
                },
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            PromisePromoCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Cap, accentColor = colors.violetIcon, size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Focus Timer Ready", style = type.title)
                        PromiseText(
                            text = "Add your first book to track sessions",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                    PromiseSecondaryButton(text = "Start", onClick = {})
                }
            }

            Spacer(Modifier.height(24.dp))
            PromiseText(
                text = "Upcoming Exams",
                style = type.sectionLabel,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            PromiseOutlinedCard(onClick = {}) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Flask, accentColor = colors.mint, size = 32.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Create your first 3-stage exam", style = type.title)
                        PromiseText(
                            text = "Read · Practice · Review mastery",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        PromiseProgressBar(progress = 0f, fillColor = colors.mint, height = 6.dp)
                    }
                    PromiseMinimalIcon(icon = MinimalIcon.ChevronRight, tint = colors.textSecondary, size = 20.dp)
                }
            }

            Spacer(Modifier.height(24.dp))
            PromiseText(
                text = "Books",
                style = type.sectionLabel,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PromiseBookTile(
                    title = "+ Add Book",
                    subtitle = "Auto chapters",
                    fillColor = colors.mintSoft,
                    onClick = {},
                    modifier = Modifier.weight(1f),
                )
                PromiseBookTile(
                    title = "+ Homework",
                    subtitle = "40 XP flat",
                    fillColor = colors.xpBlue,
                    onClick = {},
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
