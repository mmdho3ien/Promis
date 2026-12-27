package app.promise.feature.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.component.PromiseOutlinedCard
import app.promise.core.designsystem.component.PromiseProgressBar
import app.promise.core.designsystem.component.PromiseText
import app.promise.core.designsystem.icon.PromiseFlatBoltIcon
import app.promise.core.designsystem.icon.PromiseStickerIcon
import app.promise.core.designsystem.icon.StickerIcon
import app.promise.core.designsystem.theme.PromiseTheme

@Composable
fun ProgressRoute(
    modifier: Modifier = Modifier,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Centered Rank Hero (Starter League 6247.jpg composition, zero mascot)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PromiseText(text = "Rank 1 · Novice", style = type.display)
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PromiseStickerIcon(icon = StickerIcon.Clock, accentColor = colors.xpBlue, size = 20.dp)
                PromiseText(
                    text = "0 / 500 XP to Ember",
                    style = type.meta,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(14.dp))
            FacetedRankCrest()
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Freeze, accentColor = colors.sky, size = 20.dp)
                    PromiseText(text = "0/3 Main Freezes", style = type.meta, color = colors.textSecondary)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PromiseStickerIcon(icon = StickerIcon.Flame, accentColor = colors.streakOrange, size = 20.dp)
                    PromiseText(text = "0/3 Routine", style = type.meta, color = colors.textSecondary)
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PromiseText(text = "Weekly Quests", style = type.sectionLabel, color = colors.textSecondary)
            PromiseText(text = "Sat 4:00 AM", style = type.meta, color = colors.violet)
        }
        Spacer(Modifier.height(10.dp))
        QuestRow(
            icon = StickerIcon.Trophy,
            accent = colors.streakOrange,
            title = "Bronze · Log 120m Study",
            progress = 0f,
            status = "0 / 120",
        )
        Spacer(Modifier.height(10.dp))
        QuestRow(
            icon = StickerIcon.Bolt,
            accent = colors.xpBlue,
            title = "Silver · Complete 8 Signal tasks",
            progress = 0f,
            status = "0 / 8",
        )
        Spacer(Modifier.height(10.dp))
        QuestRow(
            icon = StickerIcon.Crown,
            accent = colors.sun,
            title = "Gold · Hit 5 Super Streak days",
            progress = 0f,
            status = "0 / 5",
        )

        Spacer(Modifier.height(26.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PromiseText(text = "Achievements", style = type.sectionLabel, color = colors.textSecondary)
            PromiseText(text = "8 visible Day 1", style = type.meta, color = colors.textSecondary)
        }
        Spacer(Modifier.height(8.dp))
        AchievementRow(
            icon = StickerIcon.Book,
            accent = colors.mint,
            title = "Deep Scholar · Lv 1",
            subtitle = "0 / 5 study hours",
            xp = "50 XP",
        )
        AchievementRow(
            icon = StickerIcon.Flame,
            accent = colors.streakOrange,
            title = "Inferno · Lv 1",
            subtitle = "0 / 3 Super Streak days",
            xp = "50 XP",
        )
    }
}

@Composable
private fun FacetedRankCrest() {
    val outer = remember { PathParser().parsePathString("M46 4L86 26L86 74L46 96L6 74L6 26Z").toPath() }
    val inner = remember { PathParser().parsePathString("M46 12L78 30L78 70L46 88L14 70L14 30Z").toPath() }
    val bolt = remember { PathParser().parsePathString("M49 26L33 53H46L43 74L59 47H46L49 26Z").toPath() }
    val mintSoft = PromiseTheme.colors.mintSoft

    Canvas(modifier = Modifier.size(width = 88.dp, height = 96.dp)) {
        val factor = size.width / 92f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            drawPath(outer, color = Color(0xFF0F3B2E), style = Fill)
            drawPath(outer, color = mintSoft, style = Stroke(width = 3.5f, join = StrokeJoin.Round))
            drawPath(inner, color = Color(0xFF134E3C), style = Fill)
            drawPath(bolt, color = mintSoft, style = Fill)
        }
    }
}

@Composable
private fun QuestRow(
    icon: StickerIcon,
    accent: Color,
    title: String,
    progress: Float,
    status: String,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    PromiseOutlinedCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PromiseStickerIcon(icon = icon, accentColor = accent, size = 29.dp)
            Column(modifier = Modifier.weight(1f)) {
                PromiseText(text = title, style = type.title)
                Spacer(Modifier.height(8.dp))
                PromiseProgressBar(progress = progress, fillColor = accent, height = 6.dp)
            }
            PromiseText(text = status, style = type.meta, color = colors.textSecondary)
        }
    }
}

@Composable
private fun AchievementRow(
    icon: StickerIcon,
    accent: Color,
    title: String,
    subtitle: String,
    xp: String,
) {
    val colors = PromiseTheme.colors
    val type = PromiseTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.slateRaised),
            contentAlignment = Alignment.Center,
        ) {
            PromiseStickerIcon(icon = icon, accentColor = accent, size = 23.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            PromiseText(text = title, style = type.title)
            PromiseText(text = subtitle, style = type.body, color = colors.textSecondary)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PromiseFlatBoltIcon(color = colors.textSecondary, size = 14.dp)
            PromiseText(text = xp, style = type.meta, color = colors.textSecondary)
        }
    }
}
