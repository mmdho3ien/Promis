package app.promise.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class RankCrestPalette(
    val accent: Color,
    val outerFill: Color,
    val innerFill: Color,
)

fun rankCrestPaletteForLevel(level: Int): RankCrestPalette = when (level.coerceIn(1, 10)) {
    1 -> RankCrestPalette(Color(0xFF9178E6), Color(0xFF1B1636), Color(0xFF261F4D)) // Novice
    2 -> RankCrestPalette(Color(0xFFFC7D5A), Color(0xFF3A1B16), Color(0xFF4F241D)) // Ember
    3 -> RankCrestPalette(Color(0xFFF3B440), Color(0xFF3A2A11), Color(0xFF4E3916)) // Igniter
    4 -> RankCrestPalette(Color(0xFF75E3BE), Color(0xFF0F3B2E), Color(0xFF134E3C)) // Striker (Style Board 04)
    5 -> RankCrestPalette(Color(0xFF5FA0FE), Color(0xFF142642), Color(0xFF1C365C)) // Vanguard
    6 -> RankCrestPalette(Color(0xFFFFBAE6), Color(0xFF3A1A2D), Color(0xFF4E223C)) // Catalyst
    7 -> RankCrestPalette(Color(0xFFB5D1FF), Color(0xFF1B273A), Color(0xFF25364F)) // Architect
    8 -> RankCrestPalette(Color(0xFFFF6A6B), Color(0xFF3B171A), Color(0xFF501E23)) // Sovereign
    9 -> RankCrestPalette(Color(0xFF0FB380), Color(0xFF0B3326), Color(0xFF104735)) // Titan
    else -> RankCrestPalette(Color(0xFFF3B440), Color(0xFF3D2D0E), Color(0xFF573F13)) // Apex
}

/**
 * Faceted hexagonal Rank Crest (92x100 design grid, zero mascot) matching Style Board 04 · Progress.
 */
@Composable
fun PromiseRankCrest(
    rankLevel: Int,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    showNeighbors: Boolean = false,
) {
    val palette = remember(rankLevel) { rankCrestPaletteForLevel(rankLevel) }
    val outer = remember { PathParser().parsePathString("M46 4L86 26L86 74L46 96L6 74L6 26Z").toPath() }
    val inner = remember { PathParser().parsePathString("M46 12L78 30L78 70L46 88L14 70L14 30Z").toPath() }
    val bolt = remember { PathParser().parsePathString("M49 26L33 53H46L43 74L59 47H46L49 26Z").toPath() }
    val crownFacet = remember { PathParser().parsePathString("M36 18L46 10L56 18L46 23Z").toPath() }

    val crestHeight = size * (100f / 92f)

    if (showNeighbors) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NeighborHexSilhouette()
            HexCrestCanvas(
                palette = palette,
                outer = outer,
                inner = inner,
                bolt = bolt,
                crownFacet = if (rankLevel >= 8) crownFacet else null,
                width = size,
                height = crestHeight,
            )
            NeighborHexSilhouette()
        }
    } else {
        HexCrestCanvas(
            palette = palette,
            outer = outer,
            inner = inner,
            bolt = bolt,
            crownFacet = if (rankLevel >= 8) crownFacet else null,
            width = size,
            height = crestHeight,
            modifier = modifier,
        )
    }
}

@Composable
private fun HexCrestCanvas(
    palette: RankCrestPalette,
    outer: androidx.compose.ui.graphics.Path,
    inner: androidx.compose.ui.graphics.Path,
    bolt: androidx.compose.ui.graphics.Path,
    crownFacet: androidx.compose.ui.graphics.Path?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val factor = this.size.width / 92f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            drawPath(outer, color = palette.outerFill, style = Fill)
            drawPath(outer, color = palette.accent, style = Stroke(width = 3.5f, join = StrokeJoin.Round))
            drawPath(inner, color = palette.innerFill, style = Fill)
            crownFacet?.let { facet ->
                drawPath(facet, color = palette.accent.copy(alpha = 0.85f), style = Fill)
            }
            drawPath(bolt, color = palette.accent, style = Fill)
        }
    }
}

@Composable
private fun NeighborHexSilhouette() {
    val hex = remember { PathParser().parsePathString("M20 2L37 12L37 32L20 42L3 32L3 12Z").toPath() }
    Canvas(modifier = Modifier.size(width = 38.dp, height = 42.dp)) {
        val factor = this.size.width / 40f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            drawPath(hex, color = Color(0xFF171926), style = Fill)
            drawPath(hex, color = Color(0xFF252838), style = Stroke(width = 2f, join = StrokeJoin.Round))
        }
    }
}
