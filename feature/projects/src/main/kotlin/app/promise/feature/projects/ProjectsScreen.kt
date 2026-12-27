package app.promise.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseCompletionRing
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme

@Composable
fun ProjectsRoute(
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
            PromiseText(text = "Projects", style = type.display)
            PromiseMinimalIcon(icon = MinimalIcon.Plus, size = 24.dp)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseStickerIcon(
                icon = StickerIcon.Rocket,
                accentColor = colors.streakOrange,
                size = 52.dp,
            )
            Spacer(Modifier.height(12.dp))
            PromiseText(text = "Promise Android v1", style = type.display)
            Spacer(Modifier.height(4.dp))
            PromiseText(
                text = "Clear all tasks once for +150 XP bonus",
                style = type.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(14.dp))
            PromiseProgressBar(
                progress = 0.25f,
                fillColor = colors.xpBlue,
                modifier = Modifier.width(190.dp),
            )

            Spacer(Modifier.height(28.dp))
            PromiseOutlinedCard(onClick = {}) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Bolt, accentColor = colors.streakOrange, size = 29.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Create your first project task", style = type.title)
                        PromiseText(
                            text = "Signal · 80 XP",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                    PromiseCompletionRing(checked = false)
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            PromisePrimaryButton(
                text = "New Project",
                onClick = {},
                trailingIcon = { PromiseMinimalIcon(icon = MinimalIcon.Plus, tint = colors.inkNight, size = 21.dp) },
            )
        }
    }
}
