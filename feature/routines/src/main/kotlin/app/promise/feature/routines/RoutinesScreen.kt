package app.promise.feature.routines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromisePrimaryButton
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.MinimalIcon
import app.promise.core.designsystem.icon.PromiseMinimalIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme

@Composable
fun RoutinesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 20.dp),
        ) {
            PromiseMinimalIcon(
                icon = MinimalIcon.Back,
                size = 24.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clickable(onClick = onBack),
            )
            PromiseText(
                text = "Daily Routines",
                style = type.title,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PromiseText(
                text = "Everyday · Morning, Day & Night",
                style = type.sectionLabel,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            PromiseOutlinedCard(onClick = {}) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Droplet, accentColor = colors.xpBlue, size = 30.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        PromiseText(text = "Add your first daily routine", style = type.title)
                        PromiseText(
                            text = "Milestones at 14d · 30d · 60d · 100d",
                            style = type.body,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            PromisePrimaryButton(text = "Add Routine", onClick = {})
        }
    }
}
