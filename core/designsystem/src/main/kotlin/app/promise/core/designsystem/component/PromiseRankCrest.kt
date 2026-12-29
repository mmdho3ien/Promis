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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.theme.PromiseTheme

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

private data class CrestGeometry(
    val outer: Path,
    val apexOuterRim: Path,
    val inner: Path,
    val facets: List<Path>,
    val bolt: Path,
    val leftNotch: Path,
    val rightNotch: Path,
    val crown: Path,
)

private fun buildFacetQuad(a: Offset, b: Offset, c: Offset, d: Offset): Path = Path().apply {
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    lineTo(d.x, d.y)
    close()
}

private fun buildHexPath(vertices: List<Offset>): Path = Path().apply {
    moveTo(vertices[0].x, vertices[0].y)
    for (i in 1 until vertices.size) {
        lineTo(vertices[i].x, vertices[i].y)
    }
    close()
}

private fun buildCrestGeometry(): CrestGeometry {
    // 92x100 design grid with generous headroom for Lv 7-10 crown & side notches
    val outerVerts = listOf(
        Offset(46f, 13f), // 0: Top
        Offset(81f, 32f), // 1: Top-Right
        Offset(81f, 70f), // 2: Bottom-Right
        Offset(46f, 90f), // 3: Bottom
        Offset(11f, 70f), // 4: Bottom-Left
        Offset(11f, 32f), // 5: Top-Left
    )
    val innerVerts = listOf(
        Offset(46f, 23f),
        Offset(72f, 37f),
        Offset(72f, 65f),
        Offset(46f, 80f),
        Offset(20f, 65f),
        Offset(20f, 37f),
    )
    val apexRimVerts = listOf(
        Offset(46f, 8.5f),
        Offset(85.5f, 29.5f),
        Offset(85.5f, 72.5f),
        Offset(46f, 94.5f),
        Offset(6.5f, 72.5f),
        Offset(6.5f, 29.5f),
    )

    // 6 bevel facets in clockwise order around the perimeter
    val facets = (0 until 6).map { i ->
        val next = (i + 1) % 6
        buildFacetQuad(outerVerts[i], outerVerts[next], innerVerts[next], innerVerts[i])
    }

    val bolt = PathParser().parsePathString("M49 30L35 54H46L43 73L57 49H46L49 30Z").toPath()
    val leftNotch = PathParser().parsePathString("M11 41L4.5 46V56L11 61Z").toPath()
    val rightNotch = PathParser().parsePathString("M81 41L87.5 46V56L81 61Z").toPath()
    val crown = PathParser().parsePathString("M31 19L35 6L41.5 12.5L46 3.5L50.5 12.5L57 6L61 19Z").toPath()

    return CrestGeometry(
        outer = buildHexPath(outerVerts),
        apexOuterRim = buildHexPath(apexRimVerts),
        inner = buildHexPath(innerVerts),
        facets = facets,
        bolt = bolt,
        leftNotch = leftNotch,
        rightNotch = rightNotch,
        crown = crown,
    )
}

/**
 * Faceted hexagonal Rank Crest (92x100 design grid, zero mascot) with 6 opaque bevel facets
 * and 4 progressive silhouette tiers across Ranks 1..10.
 */
@Composable
fun PromiseRankCrest(
    rankLevel: Int,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    showNeighbors: Boolean = false,
) {
    val clampedLevel = rankLevel.coerceIn(1, 10)
    val palette = remember(clampedLevel) { rankCrestPaletteForLevel(clampedLevel) }
    val geometry = remember { buildCrestGeometry() }
    val sunRimColor = PromiseTheme.colors.sun
    val crestHeight = size * (100f / 92f)

    if (showNeighbors) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NeighborHexSilhouette()
            HexCrestCanvas(
                rankLevel = clampedLevel,
                palette = palette,
                geometry = geometry,
                sunRimColor = sunRimColor,
                width = size,
                height = crestHeight,
            )
            NeighborHexSilhouette()
        }
    } else {
        HexCrestCanvas(
            rankLevel = clampedLevel,
            palette = palette,
            geometry = geometry,
            sunRimColor = sunRimColor,
            width = size,
            height = crestHeight,
            modifier = modifier,
        )
    }
}

@Composable
private fun HexCrestCanvas(
    rankLevel: Int,
    palette: RankCrestPalette,
    geometry: CrestGeometry,
    sunRimColor: Color,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    // 100% opaque top-lit bevel tone (no alpha translucency)
    val litFacetColor = remember(palette) { lerp(palette.outerFill, palette.accent, 0.22f) }
    val hasNotches = rankLevel >= 4
    val hasCrown = rankLevel >= 7
    val isApex = rankLevel >= 10

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val factor = this.size.width / 92f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            // Tier 4 (Rank 10 Apex): second outer sun gold rim framing the hex
            if (isApex) {
                drawPath(
                    geometry.apexOuterRim,
                    color = sunRimColor,
                    style = Stroke(width = 2.4f, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
            }

            // Tier 2+ (Ranks 4-10): flanking geometric side notches
            if (hasNotches) {
                drawPath(geometry.leftNotch, color = litFacetColor, style = Fill)
                drawPath(
                    geometry.leftNotch,
                    color = palette.accent,
                    style = Stroke(width = 2.6f, join = StrokeJoin.Round),
                )
                drawPath(geometry.rightNotch, color = palette.outerFill, style = Fill)
                drawPath(
                    geometry.rightNotch,
                    color = palette.accent,
                    style = Stroke(width = 2.6f, join = StrokeJoin.Round),
                )
            }

            // Base outer fill + 6 opaque bevel facets (top-left, top-right, left = lit; right, bottom-right, bottom-left = shaded)
            drawPath(geometry.outer, color = palette.outerFill, style = Fill)
            geometry.facets.forEachIndexed { idx, facetPath ->
                val isLit = idx == 0 || idx == 4 || idx == 5
                drawPath(
                    facetPath,
                    color = if (isLit) litFacetColor else palette.outerFill,
                    style = Fill,
                )
            }

            // Crisp opaque outer accent rim & recessed inner hex face
            drawPath(
                geometry.outer,
                color = palette.accent,
                style = Stroke(width = 3.2f, join = StrokeJoin.Round),
            )
            drawPath(geometry.inner, color = palette.innerFill, style = Fill)

            // Tier 3+ (Ranks 7-10): solid opaque 3-point crown
            if (hasCrown) {
                drawPath(geometry.crown, color = palette.accent, style = Fill)
            }

            // Central lightning emblem
            drawPath(geometry.bolt, color = palette.accent, style = Fill)
        }
    }
}

@Composable
private fun NeighborHexSilhouette() {
    val fill = PromiseTheme.colors.drawerPanel
    val strokeColor = PromiseTheme.colors.slateRaised
    val hex = remember { PathParser().parsePathString("M20 2L37 12L37 32L20 42L3 32L3 12Z").toPath() }
    Canvas(modifier = Modifier.size(width = 38.dp, height = 42.dp)) {
        val factor = this.size.width / 40f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            drawPath(hex, color = fill, style = Fill)
            drawPath(hex, color = strokeColor, style = Stroke(width = 2f, join = StrokeJoin.Round))
        }
    }
}
