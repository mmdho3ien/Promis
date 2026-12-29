package app.promise.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Rich jewel & metallic color architecture for each of the 10 Promise Ranks
 * (Bronze -> Silver -> Gold -> Sapphire -> Ruby -> Emerald -> Amethyst -> Rose Pearl -> Diamond -> Prismatic Apex).
 */
data class RankCrestPalette(
    val highlight: Color,
    val accent: Color,
    val mid: Color,
    val deep: Color,
    val wellTop: Color,
    val wellBottom: Color,
    val emblemLight: Color,
    val emblemMid: Color,
    val ambientGlow: Color,
    val isPrismatic: Boolean = false,
)

fun rankCrestPaletteForLevel(level: Int): RankCrestPalette = when (level.coerceIn(1, 10)) {
    1 -> RankCrestPalette( // Novice · Burnished Bronze
        highlight = Color(0xFFF6CB9B),
        accent = Color(0xFFD88A4E),
        mid = Color(0xFFC57B42),
        deep = Color(0xFF753D17),
        wellTop = Color(0xFF6B3615),
        wellBottom = Color(0xFF3E1C09),
        emblemLight = Color(0xFFFFE5C4),
        emblemMid = Color(0xFFE3A26B),
        ambientGlow = Color(0xFFC9783E),
    )

    2 -> RankCrestPalette( // Ember · Brushed Silver
        highlight = Color(0xFFF4FAFF),
        accent = Color(0xFFAEC5D8),
        mid = Color(0xFF93AABF),
        deep = Color(0xFF475A6E),
        wellTop = Color(0xFF435568),
        wellBottom = Color(0xFF232F3D),
        emblemLight = Color(0xFFFFFFFF),
        emblemMid = Color(0xFFC7D8E6),
        ambientGlow = Color(0xFF9AB4CC),
    )

    3 -> RankCrestPalette( // Igniter · Radiant Gold
        highlight = Color(0xFFFFF494),
        accent = Color(0xFFF9BD24),
        mid = Color(0xFFE9A512),
        deep = Color(0xFF935505),
        wellTop = Color(0xFF8C5105),
        wellBottom = Color(0xFF4D2902),
        emblemLight = Color(0xFFFFFAE0),
        emblemMid = Color(0xFFFFCE47),
        ambientGlow = Color(0xFFEDAA1C),
    )

    4 -> RankCrestPalette( // Striker · Electric Sapphire
        highlight = Color(0xFF96E9FF),
        accent = Color(0xFF28A9FA),
        mid = Color(0xFF148CE6),
        deep = Color(0xFF07498A),
        wellTop = Color(0xFF0A4D91),
        wellBottom = Color(0xFF05244C),
        emblemLight = Color(0xFFDDF7FF),
        emblemMid = Color(0xFF5CC8FF),
        ambientGlow = Color(0xFF1D96F0),
    )

    5 -> RankCrestPalette( // Vanguard · Crimson Ruby
        highlight = Color(0xFFFFA599),
        accent = Color(0xFFF5474E),
        mid = Color(0xFFD92B34),
        deep = Color(0xFF82121B),
        wellTop = Color(0xFF7D131D),
        wellBottom = Color(0xFF43070E),
        emblemLight = Color(0xFFFFE0DC),
        emblemMid = Color(0xFFFF7A7A),
        ambientGlow = Color(0xFFE83A43),
    )

    6 -> RankCrestPalette( // Catalyst · Lush Emerald
        highlight = Color(0xFFB3FC6A),
        accent = Color(0xFF3FD122),
        mid = Color(0xFF24AD15),
        deep = Color(0xFF10630A),
        wellTop = Color(0xFF13690D),
        wellBottom = Color(0xFF093506),
        emblemLight = Color(0xFFE9FFD1),
        emblemMid = Color(0xFF78EE54),
        ambientGlow = Color(0xFF28BE38),
    )

    7 -> RankCrestPalette( // Architect · Royal Amethyst
        highlight = Color(0xFFEFB5FF),
        accent = Color(0xFFB64FF9),
        mid = Color(0xFF9430DE),
        deep = Color(0xFF4E0E8A),
        wellTop = Color(0xFF4E128A),
        wellBottom = Color(0xFF27074B),
        emblemLight = Color(0xFFF9E5FF),
        emblemMid = Color(0xFFD68AFF),
        ambientGlow = Color(0xFFA23FE8),
    )

    8 -> RankCrestPalette( // Sovereign · Luminous Rose Pearl
        highlight = Color(0xFFFFC7EB),
        accent = Color(0xFFF558B6),
        mid = Color(0xFFD43496),
        deep = Color(0xFF7F1257),
        wellTop = Color(0xFF7A1455),
        wellBottom = Color(0xFF41072D),
        emblemLight = Color(0xFFFFE8F7),
        emblemMid = Color(0xFFFF8FD4),
        ambientGlow = Color(0xFFE645A6),
    )

    9 -> RankCrestPalette( // Titan · Electric Diamond
        highlight = Color(0xFFC7FDFF),
        accent = Color(0xFF24D8FA),
        mid = Color(0xFF0BB1D9),
        deep = Color(0xFF065673),
        wellTop = Color(0xFF085C7A),
        wellBottom = Color(0xFF042D3F),
        emblemLight = Color(0xFFE8FEFF),
        emblemMid = Color(0xFF7AEBFF),
        ambientGlow = Color(0xFF1CC8EB),
    )

    else -> RankCrestPalette( // Apex · Iridescent Prismatic Champion
        highlight = Color(0xFFFFF2A6),
        accent = Color(0xFFC28CFF),
        mid = Color(0xFF9C7BFF),
        deep = Color(0xFF2B1F6B),
        wellTop = Color(0xFF241B63),
        wellBottom = Color(0xFF0E183B),
        emblemLight = Color(0xFFFFFAE6),
        emblemMid = Color(0xFFFFD980),
        ambientGlow = Color(0xFF9E75FF),
        isPrismatic = true,
    )
}

private data class CitadelCrestPaths(
    val outerShield: Path,
    val innerWell: Path,
    val topArchHighlight: Path,
    val bottomWellBounce: Path,
    val sheenPrimary: Path,
    val sheenSecondary: Path,
    val emblems: List<Path>,
)

private fun parseSvg(pathData: String): Path = PathParser().parsePathString(pathData).toPath()

private fun buildCitadelPaths(): CitadelCrestPaths {
    // Symmetrical soft-chamfered pentagon/citadel shield on a 120x120 canonical canvas
    val outerShield = parseSvg(
        "M60,18 " +
            "C65.5,18 85.5,27 91.5,33.5 " +
            "C95.5,38 94.5,66 89.5,77.5 " +
            "C84.5,88 66.5,98.5 60,99.5 " +
            "C53.5,98.5 35.5,88 30.5,77.5 " +
            "C25.5,66 24.5,38 28.5,33.5 " +
            "C34.5,27 54.5,18 60,18 Z",
    )
    val innerWell = parseSvg(
        "M60,26.5 " +
            "C64.2,26.5 79.8,33.5 84.2,38.4 " +
            "C87.2,41.8 86.4,63.5 82.4,72.4 " +
            "C78.4,80.4 64.6,88.6 60,89.4 " +
            "C55.4,88.6 41.6,80.4 37.6,72.4 " +
            "C33.6,63.5 32.8,41.8 35.8,38.4 " +
            "C40.2,33.5 55.8,26.5 60,26.5 Z",
    )
    val topArchHighlight = parseSvg(
        "M32,33.5 C39,26.8 54.8,19.8 60,19.8 C65.2,19.8 81,26.8 88,33.5",
    )
    val bottomWellBounce = parseSvg(
        "M41,76 C47,82.5 56.5,87.4 60,88 C63.5,87.4 73,82.5 79,76",
    )
    // Clean diagonal enamel reflection bands (clipped to innerWell)
    val sheenPrimary = parseSvg("M18,54 L88,20 L100,33 L30,67 Z")
    val sheenSecondary = parseSvg("M24,74 L94,40 L99,46 L29,80 Z")

    // 10 custom-sculpted geometric mastery emblems (zero mascot, crisp bold silhouette)
    val emblems = listOf(
        // 1 · Novice: Sculpted Spark Diamond
        parseSvg("M60,41 C63.5,51 66.5,54.5 72.5,58.5 C66.5,62.5 63.5,66 60,76 C56.5,66 53.5,62.5 47.5,58.5 C53.5,54.5 56.5,51 60,41 Z"),
        // 2 · Ember: Chunky Twin Rising Chevrons
        parseSvg(
            "M44,66.5 L60,51.5 L76,66.5 L71.2,71.5 L60,60.8 L48.8,71.5 Z " +
                "M48,54.5 L60,43 L72,54.5 L67.4,59.2 L60,52 L52.6,59.2 Z",
        ),
        // 3 · Igniter: Curved 4-Point Nova Star
        parseSvg(
            "M60,39.5 C62,51 66,55 77.5,58 C66,61 62,65 60,76.5 " +
                "C58,65 54,61 42.5,58 C54,55 58,51 60,39.5 Z",
        ),
        // 4 · Striker: Signature Tactile Lightning Bolt
        parseSvg(
            "M63.5,39.5 L45.5,60.2 C44.5,61.4 45.3,63.2 46.9,63.2 H57.8 " +
                "L55.2,76.8 C54.9,78.3 56.8,79.2 57.9,78 L74.8,56.8 " +
                "C75.7,55.6 74.9,53.8 73.3,53.8 H62.5 L65.5,40.8 " +
                "C65.9,39.3 64.5,38.4 63.5,39.5 Z",
        ),
        // 5 · Vanguard: Bold Spearhead Crest
        parseSvg(
            "M60,39 L75.5,54.5 L70,60 L63.8,53.8 V76.5 H56.2 V53.8 L50,60 L44.5,54.5 Z",
        ),
        // 6 · Catalyst: Sculpted 3-Peak Heraldic Crown (harmonizes directly with Ref 3)
        parseSvg(
            "M44.5,67.5 L41.5,48.5 L51.8,56.5 L60,42.5 L68.2,56.5 L78.5,48.5 L75.5,67.5 Z " +
                "M45.5,71.2 H74.5 C75.8,71.2 76.6,72.2 76.6,73.5 C76.6,74.8 75.8,75.8 74.5,75.8 " +
                "H45.5 C44.2,75.8 43.4,74.8 43.4,73.5 C43.4,72.2 44.2,71.2 45.5,71.2 Z",
        ),
        // 7 · Architect: Nested Precision Gem-Hex
        parseSvg(
            "M60,40.5 L75,49.2 V66.8 L60,75.5 L45,66.8 V49.2 Z " +
                "M60,47.5 L51,52.8 V63.2 L60,68.5 L69,63.2 V52.8 Z " +
                "M60,53.2 L64.5,58 L60,62.8 L55.5,58 Z",
        ).apply { fillType = PathFillType.EvenOdd },
        // 8 · Sovereign: Imperial Star-Crown
        parseSvg(
            "M43.5,69 L40.5,50 L51.5,57.5 L60,44.5 L68.5,57.5 L79.5,50 L76.5,69 Z " +
                "M45,72.4 H75 V76.5 H45 Z " +
                "M60,36 L63,40 L60,44 L57,40 Z",
        ),
        // 9 · Titan: Winged Nova Emblem
        parseSvg(
            "M60,39.5 L64.5,51.5 L78,46.5 L71,60 L75.5,67.5 L60,76.5 L44.5,67.5 L49,60 L42,46.5 L55.5,51.5 Z",
        ),
        // 10 · Apex: Grand 5-Peak Sovereign Crown + Starlight Apex
        parseSvg(
            "M42,69.5 L39,49 L48.5,57 L54,46 L60,55.5 L66,46 L71.5,57 L81,49 L78,69.5 Z " +
                "M43.5,73 H76.5 C77.6,73 78.4,73.9 78.4,75 C78.4,76.1 77.6,77 76.5,77 " +
                "H43.5 C42.4,77 41.6,76.1 41.6,75 C41.6,73.9 42.4,73 43.5,73 Z " +
                "M60,35.5 C61.2,39.5 62.5,40.8 66.5,42 C62.5,43.2 61.2,44.5 60,48.5 " +
                "C58.8,44.5 57.5,43.2 53.5,42 C57.5,40.8 58.8,39.5 60,35.5 Z",
        ),
    )

    return CitadelCrestPaths(
        outerShield = outerShield,
        innerWell = innerWell,
        topArchHighlight = topArchHighlight,
        bottomWellBounce = bottomWellBounce,
        sheenPrimary = sheenPrimary,
        sheenSecondary = sheenSecondary,
        emblems = emblems,
    )
}

private data class WingTierPaths(
    val backLayer: Path?,
    val frontLayer: Path?,
    val topCrownBack: Path?,
    val topCrownFront: Path?,
    val bottomSpur: Path?,
)

/**
 * Stepped, aerodynamic 2-layer wing & crest silhouettes inspired by Reference 1's progressive craft:
 * zero thin wireframe strokes; depth comes strictly from stacked back/front tonal planes.
 */
private fun buildWingPathsForLevel(level: Int): WingTierPaths = when (level) {
    1 -> WingTierPaths(null, null, null, null, null)

    2 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,43 L13,38 L17.5,53 L28,58 Z " +
                "M91,43 L107,38 L102.5,53 L92,58 Z",
        ),
        frontLayer = parseSvg(
            "M29,44 L17.5,41 L20.5,51.5 L28.5,54.5 Z " +
                "M91,44 L102.5,41 L99.5,51.5 L91.5,54.5 Z",
        ),
        topCrownBack = null,
        topCrownFront = null,
        bottomSpur = null,
    )

    3 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,40 L10.5,34 L16.5,50 L12.5,55 L21.5,67 L31,68 Z " +
                "M91,40 L109.5,34 L103.5,50 L107.5,55 L98.5,67 L89,68 Z",
        ),
        frontLayer = parseSvg(
            "M29,41.5 L15.5,37.5 L20,49.5 L17,54 L23.5,63 L30.5,64 Z " +
                "M91,41.5 L104.5,37.5 L100,49.5 L103,54 L96.5,63 L89.5,64 Z",
        ),
        topCrownBack = parseSvg("M49,22 L60,11.5 L71,22 Z"),
        topCrownFront = parseSvg("M53,21.5 L60,14.5 L67,21.5 Z"),
        bottomSpur = null,
    )

    4 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,38 L8.5,30.5 L15.5,48.5 L10,54.5 L20.5,69.5 L32,71.5 Z " +
                "M91,38 L111.5,30.5 L104.5,48.5 L110,54.5 L99.5,69.5 L88,71.5 Z",
        ),
        frontLayer = parseSvg(
            "M29,39.5 L14,34 L19.5,48.5 L15.5,53.5 L23.5,65.5 L31,67 Z " +
                "M91,39.5 L106,34 L100.5,48.5 L104.5,53.5 L96.5,65.5 L89,67 Z",
        ),
        topCrownBack = parseSvg("M45,23.5 L40,13.5 L54,19.5 Z M75,23.5 L80,13.5 L66,19.5 Z"),
        topCrownFront = parseSvg("M47.5,23 L44,16.5 L53,20 Z M72.5,23 L76,16.5 L67,20 Z"),
        bottomSpur = null,
    )

    5 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,37 L7,28 L15,47.5 L9,54.5 L19.5,71 L33.5,75 Z " +
                "M91,37 L113,28 L105,47.5 L111,54.5 L100.5,71 L86.5,75 Z",
        ),
        frontLayer = parseSvg(
            "M29,39 L13,32 L19.5,48 L14.5,54 L22.5,67 L32,70 Z " +
                "M91,39 L107,32 L100.5,48 L105.5,54 L97.5,67 L88,70 Z",
        ),
        topCrownBack = parseSvg("M44,23.5 L38,11.5 L54,18.5 L60,10.5 L66,18.5 L82,11.5 L76,23.5 Z"),
        topCrownFront = parseSvg("M47,23 L42.5,15 L54.5,19.8 L60,13.5 L65.5,19.8 L77.5,15 L73,23 Z"),
        bottomSpur = null,
    )

    6 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,36 C16,31 8,23.5 6,25 C7,41 12.5,51 18,56 L11.5,61.5 C16.5,74.5 26.5,81 37,82.5 Z " +
                "M91,36 C104,31 112,23.5 114,25 C113,41 107.5,51 102,56 L108.5,61.5 C103.5,74.5 93.5,81 83,82.5 Z",
        ),
        frontLayer = parseSvg(
            "M29,38.5 C18.5,34.5 12,28.5 10.5,30 C11.5,42 16,50.5 21,54.5 L16.5,59.5 C20.5,70 28,76 36,77.5 Z " +
                "M91,38.5 C101.5,34.5 108,28.5 109.5,30 C108.5,42 104,50.5 99,54.5 L103.5,59.5 C99.5,70 92,76 84,77.5 Z",
        ),
        topCrownBack = parseSvg("M43,23.5 L37,11 L53,18 L60,9.5 L67,18 L83,11 L77,23.5 Z"),
        topCrownFront = parseSvg("M46.5,23 L42,14.8 L54,19.5 L60,13 L66,19.5 L78,14.8 L73.5,23 Z"),
        bottomSpur = parseSvg("M45,90 L42,102 L54,96.5 Z M75,90 L78,102 L66,96.5 Z"),
    )

    7 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,35.5 L5.5,24 L14,46.5 L7.5,54 L18.5,72.5 L15,78 L37,84.5 Z " +
                "M91,35.5 L114.5,24 L106,46.5 L112.5,54 L101.5,72.5 L105,78 L83,84.5 Z",
        ),
        frontLayer = parseSvg(
            "M29,38 L11.5,29.5 L18.5,47.5 L13.5,54 L22,69 L35.5,78.5 Z " +
                "M91,38 L108.5,29.5 L101.5,47.5 L106.5,54 L98,69 L84.5,78.5 Z",
        ),
        topCrownBack = parseSvg("M42,24 L35.5,10.5 L52,18 L60,8 L68,18 L84.5,10.5 L78,24 Z"),
        topCrownFront = parseSvg("M45.5,23.5 L40.5,14 L53.5,19.5 L60,11.5 L66.5,19.5 L79.5,14 L74.5,23.5 Z"),
        bottomSpur = parseSvg("M47,91 L60,107.5 L73,91 Z"),
    )

    8 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,35 C14,28.5 5.5,19.5 4,21.5 C4.5,38 10.5,50 17,56 L9.5,62.5 C15,77.5 26,85.5 39,88.5 Z " +
                "M91,35 C106,28.5 114.5,19.5 116,21.5 C115.5,38 109.5,50 103,56 L110.5,62.5 C105,77.5 94,85.5 81,88.5 Z",
        ),
        frontLayer = parseSvg(
            "M29,37.5 C17,32 10.5,25.5 9.5,27.5 C10,40.5 15,50 20.5,55 L15,60.5 C19.5,73 28.5,80 38,83 Z " +
                "M91,37.5 C103,32 109.5,25.5 110.5,27.5 C110,40.5 105,50 99.5,55 L105,60.5 C100.5,73 91.5,80 82,83 Z",
        ),
        topCrownBack = parseSvg("M40,24.5 L32,9.5 L50,17.5 L60,6.5 L70,17.5 L88,9.5 L80,24.5 Z"),
        topCrownFront = parseSvg("M44,24 L37.5,13.5 L52,19.5 L60,10.5 L68,19.5 L82.5,13.5 L76,24 Z"),
        bottomSpur = parseSvg("M43,89 L38.5,104 L52.5,97.5 L60,108 L67.5,97.5 L81.5,104 L77,89 Z"),
    )

    9 -> WingTierPaths(
        backLayer = parseSvg(
            "M29,34.5 C13,27 4,17 2.5,18.5 C2.5,36 9,49.5 16.5,56.5 L7.5,63 C13.5,79.5 25.5,88 39.5,91 Z " +
                "M91,34.5 C107,27 116,17 117.5,18.5 C117.5,36 111,49.5 103.5,56.5 L112.5,63 C106.5,79.5 94.5,88 80.5,91 Z",
        ),
        frontLayer = parseSvg(
            "M29,37 C16.5,31 9.5,23.5 8.5,25 C8.5,39.5 14,50 20.5,55.5 L14,61 C19,74.5 28.5,82 39,85 Z " +
                "M91,37 C103.5,31 110.5,23.5 111.5,25 C111.5,39.5 106,50 99.5,55.5 L106,61 C101,74.5 91.5,82 81,85 Z",
        ),
        topCrownBack = parseSvg("M38.5,25 L29,8.5 L49,17.5 L60,5 L71,17.5 L91,8.5 L81.5,25 Z"),
        topCrownFront = parseSvg("M42.5,24.5 L35,12.5 L51.5,19.5 L60,9.5 L68.5,19.5 L85,12.5 L77.5,24.5 Z"),
        bottomSpur = parseSvg("M42,88.5 L36.5,105.5 L52,98.5 L60,111 L68,98.5 L83.5,105.5 L78,88.5 Z"),
    )

    else -> WingTierPaths( // Rank 10 · Apex: Grand Sweeping Sovereign Wings + 3-Spire Crown
        backLayer = parseSvg(
            "M29,34 C12,26 3,15.5 1.5,16.5 C1.5,35 8,50 16,57.5 L6,64 C12.5,81 24.5,90 39.5,93.5 Z " +
                "M91,34 C108,26 117,15.5 118.5,16.5 C118.5,35 112,50 104,57.5 L114,64 C107.5,81 95.5,90 80.5,93.5 Z",
        ),
        frontLayer = parseSvg(
            "M29,36.8 C16,30.2 8.8,22.2 7.8,23.5 C7.8,38.8 13.5,50 20,56.2 L12.8,61.8 C18,75.8 28,83.5 39,86.8 Z " +
                "M91,36.8 C104,30.2 111.2,22.2 112.2,23.5 C112.2,38.8 106.5,50 100,56.2 L107.2,61.8 C102,75.8 92,83.5 81,86.8 Z",
        ),
        topCrownBack = parseSvg("M36,26 L26,8.5 L47,18 L54,5.5 L60,12.5 L66,5.5 L73,18 L94,8.5 L84,26 Z"),
        topCrownFront = parseSvg("M40.5,25 L33,12.5 L49.5,19.8 L55,9.5 L60,15 L65,9.5 L70.5,19.8 L87,12.5 L79.5,25 Z"),
        bottomSpur = parseSvg("M41,89 L35,107 L51.5,99.5 L60,113 L68.5,99.5 L85,107 L79,89 Z"),
    )
}

/**
 * Hand-sculpted 2.5D "Tactile Citadel" Rank Crest (120x120 canonical design grid, zero mascot,
 * zero thin wireframe strokes). Features:
 * - Soft-chamfered pentagon shield with Tactile Night 3D bottom ledge
 * - 10 progressive 2-layer wing & crest silhouettes (Bronze -> Prismatic Apex)
 * - Carved recessed enamel well with top inner drop shadow + clipped diagonal enamel sheen
 * - 10 unique embossed geometric mastery emblems
 * - Translucent ambient-tinted frosted-glass locked state with centered minimal padlock
 */
@Composable
fun PromiseRankCrest(
    rankLevel: Int,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    locked: Boolean = false,
    lockedTint: Color = Color(0xFF9178E6),
) {
    val clampedLevel = rankLevel.coerceIn(1, 10)
    val palette = remember(clampedLevel) { rankCrestPaletteForLevel(clampedLevel) }
    val paths = remember { buildCitadelPaths() }
    val wings = remember(clampedLevel) { buildWingPathsForLevel(clampedLevel) }

    Canvas(modifier = modifier.size(size)) {
        val scaleFactor = this.size.minDimension / 120f
        scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero) {
            if (locked) {
                drawLockedCitadelCrest(
                    paths = paths,
                    wings = wings,
                    tint = lockedTint,
                )
            } else {
                drawUnlockedCitadelCrest(
                    rankLevel = clampedLevel,
                    palette = palette,
                    paths = paths,
                    wings = wings,
                )
            }
        }
    }
}

private fun DrawScope.drawUnlockedCitadelCrest(
    rankLevel: Int,
    palette: RankCrestPalette,
    paths: CitadelCrestPaths,
    wings: WingTierPaths,
) {
    val prismaticRim = listOf(
        Color(0xFFFFF099),
        Color(0xFFFF96E0),
        Color(0xFF9B7BFF),
        Color(0xFF3BF0D0),
    )

    // 1. Soft atmospheric radial aura behind the crest (zero muddy shadow)
    drawCircle(
        brush = Brush.radialGradient(
            0f to palette.ambientGlow.copy(alpha = 0.36f),
            0.55f to palette.ambientGlow.copy(alpha = 0.12f),
            1f to Color.Transparent,
            center = Offset(60f, 60f),
            radius = 60f,
        ),
        radius = 60f,
        center = Offset(60f, 60f),
    )

    val wingBackBrush = if (palette.isPrismatic) {
        Brush.linearGradient(
            colors = listOf(Color(0xFF6B3FA8), Color(0xFF28206E), Color(0xFF134D6E)),
            start = Offset(0f, 15f),
            end = Offset(120f, 100f),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(palette.mid, palette.deep),
            startY = 12f,
            endY = 102f,
        )
    }

    val wingFrontBrush = if (palette.isPrismatic) {
        Brush.linearGradient(
            colors = prismaticRim,
            start = Offset(4f, 14f),
            end = Offset(116f, 92f),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(palette.highlight, palette.accent, palette.mid),
            startY = 12f,
            endY = 92f,
        )
    }

    // 2. Progressive 2-layer aerodynamic wings, top crown & lower pedestal spurs
    wings.bottomSpur?.let { spur ->
        translate(top = 2.5f) {
            drawPath(spur, color = palette.deep, style = Fill)
        }
        drawPath(spur, brush = wingFrontBrush, style = Fill)
    }
    wings.backLayer?.let { back ->
        translate(top = 3f) {
            drawPath(back, color = palette.deep.copy(alpha = 0.9f), style = Fill)
        }
        drawPath(back, brush = wingBackBrush, style = Fill)
    }
    wings.frontLayer?.let { front ->
        drawPath(front, brush = wingFrontBrush, style = Fill)
    }
    wings.topCrownBack?.let { crownBack ->
        drawPath(crownBack, brush = wingBackBrush, style = Fill)
    }
    wings.topCrownFront?.let { crownFront ->
        drawPath(crownFront, brush = wingFrontBrush, style = Fill)
    }

    // 3. Signature Promise Tactile 3D Bottom Ledge
    translate(top = 4.6f) {
        drawPath(
            path = paths.outerShield,
            color = palette.deep,
            style = Fill,
        )
    }

    // 4. Sculpted Beveled Outer Shield Rim
    val rimBrush = if (palette.isPrismatic) {
        Brush.linearGradient(
            colors = prismaticRim,
            start = Offset(20f, 16f),
            end = Offset(100f, 100f),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(palette.highlight, palette.accent, palette.deep),
            start = Offset(24f, 16f),
            end = Offset(96f, 100f),
        )
    }
    drawPath(paths.outerShield, brush = rimBrush, style = Fill)

    // Upper specular catch-light along the top chamfered bevel
    drawPath(
        path = paths.topArchHighlight,
        color = Color.White.copy(alpha = if (palette.isPrismatic) 0.72f else 0.56f),
        style = Stroke(width = 2.1f, cap = StrokeCap.Round),
    )

    // 5. Recessed Carved Enamel Inner Well
    val wellBrush = Brush.verticalGradient(
        colors = listOf(palette.wellTop, palette.wellBottom),
        startY = 26f,
        endY = 90f,
    )
    drawPath(paths.innerWell, brush = wellBrush, style = Fill)

    // Clipped internal lighting: top recessed drop-shadow + crisp Image-2 diagonal enamel sheen
    clipPath(paths.innerWell) {
        // Carved top inner recess shadow (gives physical concave depth)
        drawPath(
            path = paths.innerWell,
            color = Color(0xFF060812).copy(alpha = 0.42f),
            style = Stroke(width = 6.5f),
        )
        translate(top = 3.2f) {
            drawPath(paths.innerWell, brush = wellBrush, style = Fill)
        }

        // Diagonal glossy enamel highlight bands (Ref 2 signature)
        drawPath(
            path = paths.sheenPrimary,
            color = Color.White.copy(alpha = if (palette.isPrismatic) 0.14f else 0.17f),
            style = Fill,
        )
        drawPath(
            path = paths.sheenSecondary,
            color = Color.White.copy(alpha = 0.08f),
            style = Fill,
        )
    }

    // Subtle bounce-light catch along lower inner rim
    drawPath(
        path = paths.bottomWellBounce,
        color = palette.highlight.copy(alpha = 0.34f),
        style = Stroke(width = 1.4f, cap = StrokeCap.Round),
    )

    // 6. Sculpted Embossed Center Emblem (cast recess shadow + gradient face + micro top shine)
    val emblemPath = paths.emblems[rankLevel - 1]
    translate(top = 2.6f) {
        drawPath(
            path = emblemPath,
            color = Color(0xFF060812).copy(alpha = 0.50f),
            style = Fill,
        )
    }
    val emblemBrush = Brush.verticalGradient(
        colors = listOf(palette.emblemLight, palette.emblemMid),
        startY = 38f,
        endY = 78f,
    )
    drawPath(emblemPath, brush = emblemBrush, style = Fill)

    // Subtle luminous crest star dot for Apex Rank 10
    if (palette.isPrismatic) {
        drawCircle(
            color = Color(0xFFFFFCE0),
            radius = 2.8f,
            center = Offset(60f, 15f),
        )
    }
}

private fun DrawScope.drawLockedCitadelCrest(
    paths: CitadelCrestPaths,
    wings: WingTierPaths,
    tint: Color,
) {
    // Translucent ambient-tinted frosted glass (harmonizes with the active rank's backdrop glow like Ref 3)
    val glassBack = tint.copy(alpha = 0.14f)
    val glassRimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.24f),
            tint.copy(alpha = 0.20f),
            Color(0xFF090B18).copy(alpha = 0.36f),
        ),
        startY = 16f,
        endY = 102f,
    )
    val glassWellBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF090B18).copy(alpha = 0.42f),
            tint.copy(alpha = 0.10f),
        ),
        startY = 26f,
        endY = 90f,
    )

    wings.bottomSpur?.let { drawPath(it, color = glassBack, style = Fill) }
    wings.backLayer?.let { drawPath(it, color = glassBack, style = Fill) }
    wings.topCrownBack?.let { drawPath(it, color = glassBack, style = Fill) }

    translate(top = 4f) {
        drawPath(paths.outerShield, color = Color(0xFF090B18).copy(alpha = 0.38f), style = Fill)
    }
    drawPath(paths.outerShield, brush = glassRimBrush, style = Fill)
    drawPath(
        path = paths.topArchHighlight,
        color = Color.White.copy(alpha = 0.28f),
        style = Stroke(width = 1.8f, cap = StrokeCap.Round),
    )
    drawPath(paths.innerWell, brush = glassWellBrush, style = Fill)

    // Clean, bold minimal padlock centered inside the frosted shield well
    val lockColor = Color(0xFFF4F2FF).copy(alpha = 0.58f)
    drawArc(
        color = lockColor,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(51.5f, 42.5f),
        size = Size(17f, 17f),
        style = Stroke(width = 3.4f, cap = StrokeCap.Round),
    )
    drawLine(
        color = lockColor,
        start = Offset(51.5f, 51f),
        end = Offset(51.5f, 56f),
        strokeWidth = 3.4f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = lockColor,
        start = Offset(68.5f, 51f),
        end = Offset(68.5f, 56f),
        strokeWidth = 3.4f,
        cap = StrokeCap.Round,
    )
    drawRoundRect(
        color = lockColor,
        topLeft = Offset(47.5f, 54.5f),
        size = Size(25f, 19.5f),
        cornerRadius = CornerRadius(5f, 5f),
    )
    // Crisp dark keyhole cutout
    val keyhole = Color(0xFF090B18).copy(alpha = 0.72f)
    drawCircle(color = keyhole, radius = 2.5f, center = Offset(60f, 62.2f))
    drawRoundRect(
        color = keyhole,
        topLeft = Offset(58.7f, 63.2f),
        size = Size(2.6f, 5.2f),
        cornerRadius = CornerRadius(1.3f, 1.3f),
    )
}
