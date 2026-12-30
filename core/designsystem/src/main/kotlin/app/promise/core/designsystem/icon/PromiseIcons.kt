package app.promise.core.designsystem.icon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.promise.core.designsystem.theme.PromiseTheme

/**
 * Family 1: 3-Layer Opaque Die-Cut Vinyl Sticker Icons (32x32 design grid).
 * Every geometry is traced 1:1 from the approved reference board.
 */
enum class StickerIcon {
    Flame,
    Bolt,
    Rocket,
    Trophy,
    Freeze,
    Book,
    Math,
    Flask,
    Doc,
    Ticket,
    Crown,
    Clock,
    Droplet,
    Sun,
    Moon,
    Cap,
}

/**
 * Family 2: 2.3dp Rounded Geometric Minimal Chrome Icons (24x24 design grid).
 */
enum class MinimalIcon {
    Menu,
    Gear,
    Haptic,
    Volume,
    Pencil,
    User,
    Bell,
    Back,
    Close,
    Plus,
    ChevronRight,
    Refresh,
    Check,
    Checklist,
    Trash,
    Swap,
    Cloud,
    Minus,
    Book,
    Timer,
    SunRoutine,
}

/**
 * Bottom Navigation Tabs (24x24 design grid: inactive = 2.3dp #4F515E outline,
 * active = 100% solid #F4F2FF silhouette with #090B18 negative-space cutouts).
 */
enum class NavTabIcon {
    TodayFlame,
    StudyBook,
    ProjectsTarget,
    ProgressTrophy,
}

private data class StickerLayers(
    val rimPaths: List<Path>,
    val darkPaths: List<Path> = rimPaths,
    val corePaths: List<Path> = rimPaths,
    val coreStrokePaths: List<Path> = emptyList(),
    val coreStrokeWidth: Float = 0f,
    val detailPaths: List<Path> = emptyList(),
    val detailStrokeWidth: Float = 2.2f,
)

private fun parseAll(vararg svgPaths: String): List<Path> =
    svgPaths.map { PathParser().parsePathString(it).toPath() }

@Composable
fun PromiseStickerIcon(
    icon: StickerIcon,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
) {
    val ink = PromiseTheme.colors.stickerChannel
    val parsed = remember(icon) { buildStickerGeometry(icon) }
    val showFreezeSubBranches = size >= 24.dp

    Canvas(modifier = modifier.size(size)) {
        val factor = this.size.minDimension / 32f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            if (icon == StickerIcon.Freeze) {
                drawFreezeSnowflake(
                    layers = parsed,
                    accentColor = accentColor,
                    ink = ink,
                    includeSubBranches = showFreezeSubBranches,
                )
            } else {
                val rimStroke = Stroke(width = 7.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val darkStroke = Stroke(width = 3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val detailStroke = Stroke(
                    width = parsed.detailStrokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )

                // Layer 1: 100% opaque accent vinyl rim (7.0u)
                parsed.rimPaths.forEach { path ->
                    drawPath(path, color = accentColor, style = Fill)
                    drawPath(path, color = accentColor, style = rimStroke)
                }
                // Layer 2: Solid #070812 ink channel (3.0u)
                parsed.darkPaths.forEach { path ->
                    drawPath(path, color = ink, style = Fill)
                    drawPath(path, color = ink, style = darkStroke)
                }
                // Layer 3: 100% solid opaque accent core (fills + thin stroked cores for Trophy/Sun)
                parsed.corePaths.forEach { path ->
                    drawPath(path, color = accentColor, style = Fill)
                }
                if (parsed.coreStrokePaths.isNotEmpty() && parsed.coreStrokeWidth > 0f) {
                    val coreStroke = Stroke(
                        width = parsed.coreStrokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    parsed.coreStrokePaths.forEach { path ->
                        drawPath(path, color = accentColor, style = coreStroke)
                    }
                }
                // Layer 4: Crisp #070812 interior cutout details (2.2u default, 2.0u for Math)
                parsed.detailPaths.forEach { path ->
                    drawPath(path, color = ink, style = detailStroke)
                }
            }
        }
    }
}

private fun DrawScope.drawFreezeSnowflake(
    layers: StickerLayers,
    accentColor: Color,
    ink: Color,
    includeSubBranches: Boolean,
) {
    val rimStroke = Stroke(width = 7.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val darkStroke = Stroke(width = 3.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val branchStroke = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val mainAxes = layers.rimPaths[0]
    val subBranches = layers.rimPaths[1]
    val hex = layers.corePaths[0]

    drawPath(mainAxes, color = accentColor, style = rimStroke)
    if (includeSubBranches) drawPath(subBranches, color = accentColor, style = rimStroke)
    drawPath(hex, color = accentColor, style = Fill)
    drawPath(hex, color = accentColor, style = rimStroke)

    drawPath(mainAxes, color = ink, style = darkStroke)
    if (includeSubBranches) drawPath(subBranches, color = ink, style = darkStroke)
    drawPath(hex, color = ink, style = Fill)
    drawPath(hex, color = ink, style = darkStroke)

    drawPath(mainAxes, color = accentColor, style = branchStroke)
    if (includeSubBranches) drawPath(subBranches, color = accentColor, style = branchStroke)
    drawPath(hex, color = accentColor, style = Fill)
    drawCircle(color = ink, radius = 1.5f, center = Offset(16f, 16f))
}

private fun buildStickerGeometry(icon: StickerIcon): StickerLayers = when (icon) {
    StickerIcon.Flame -> {
        val outer = "M12.2 26.8C8.8 25.1 7.2 21.8 7.6 17.8C8.0 14.3 9.7 12.1 10.6 11.4C11.4 13.0 12.4 13.8 13.4 13.6C13.6 9.5 15.8 6.4 18.4 4.8C19.6 7.8 21.6 10.2 23.0 13.2C24.5 16.4 25.0 19.8 23.8 22.9C22.6 25.6 20.1 27.1 17.6 27.3"
        val body = "M12.2 26.8C8.8 25.1 7.2 21.8 7.6 17.8C8.0 14.3 9.7 12.1 10.6 11.4C11.4 13.0 12.4 13.8 13.4 13.6C13.6 9.5 15.8 6.4 18.4 4.8C19.6 7.8 21.6 10.2 23.0 13.2C24.5 16.4 25.0 19.8 23.8 22.9C22.6 25.6 20.1 27.1 17.6 27.3C15.8 27.5 13.8 27.4 12.2 26.8Z"
        val inner = "M12.2 26.8C11.1 23.6 11.6 21.1 13.4 19.8C13.6 20.8 13.9 21.8 14.3 22.4C15.9 21.2 17.3 18.8 18.2 16.2C19.1 17.6 19.8 19.4 19.8 21.5C19.8 24.0 18.9 25.9 17.4 27.3"
        StickerLayers(
            rimPaths = parseAll(body),
            darkPaths = parseAll(outer),
            corePaths = parseAll(body),
            detailPaths = parseAll(inner),
        )
    }

    StickerIcon.Bolt -> StickerLayers(
        rimPaths = parseAll("M17.2 5.2L7.5 18.1H16.2L15.1 27.0L24.9 14.1H16.3L17.2 5.2Z"),
    )

    StickerIcon.Rocket -> {
        val parts = parseAll(
            "M26.0 6.0C20.2 6.4 15.4 10.0 13.0 15.6L16.4 19.0C22.0 16.6 25.6 11.8 26.0 6.0Z",
            "M14.2 11.4L10.4 11.4L7.6 15.8L12.6 15.8Z",
            "M20.6 17.8L20.6 21.6L16.2 24.4L16.2 19.4Z",
            "M6.4 25.6C6.8 22.2 8.8 20.2 11.2 20.4C11.8 22.8 9.8 25.2 6.4 25.6Z",
        )
        StickerLayers(rimPaths = parts, darkPaths = parts, corePaths = parts)
    }

    StickerIcon.Trophy -> {
        val cup = "M9.4 6.6H22.6V14.2C22.6 18.4 19.7 21.4 16 21.4C12.3 21.4 9.4 18.4 9.4 14.2Z"
        val handlesAndBase = "M5.2 8.4V14.6M26.8 8.4V14.6M16 21.4V25.6M10.8 25.8H21.2"
        val all = parseAll(cup, handlesAndBase)
        StickerLayers(
            rimPaths = all,
            darkPaths = all,
            corePaths = parseAll(cup),
            coreStrokePaths = parseAll(handlesAndBase),
            coreStrokeWidth = 1.4f,
        )
    }

    StickerIcon.Freeze -> StickerLayers(
        rimPaths = parseAll(
            // Main 3 snowflake axes (always drawn)
            "M16 5.2V26.8M6.6 10.6L25.4 21.4M25.4 10.6L6.6 21.4",
            // 6 crystalline sub-branches (omitted below 24dp to preserve dark channel clarity)
            "M13.2 7.8L16 10.4L18.8 7.8M13.2 24.2L16 21.6L18.8 24.2" +
                "M8.0 14.2L11.2 13.2L10.4 9.8M24.0 17.8L20.8 18.8L21.6 22.2" +
                "M21.6 9.8L20.8 13.2L24.0 14.2M10.4 22.2L11.2 18.8L8.0 17.8",
        ),
        corePaths = parseAll("M16 12.4L19.1 14.2L19.1 17.8L16 19.6L12.9 17.8L12.9 14.2Z"),
    )

    StickerIcon.Book -> StickerLayers(
        rimPaths = parseAll(
            "M6.6 9.8C6.6 8.1 8 7.2 10.6 7.2C13 7.2 14.9 7.9 16 9.2C17.1 7.9 19 7.2 21.4 7.2" +
                "C24 7.2 25.4 8.1 25.4 9.8V22.2C25.4 23.7 24.1 24.5 21.7 24.5C19.2 24.5 17.2 25 16 25.9" +
                "C14.8 25 12.8 24.5 10.3 24.5C7.9 24.5 6.6 23.7 6.6 22.2Z",
        ),
        detailPaths = parseAll("M16 9.4V25.5"),
    )

    StickerIcon.Math -> StickerLayers(
        rimPaths = parseAll(
            "M11.4 7.2H20.6C23.0 7.2 24.8 9.0 24.8 11.4V20.6C24.8 23.0 23.0 24.8 20.6 24.8H11.4" +
                "C9.0 24.8 7.2 23.0 7.2 20.6V11.4C7.2 9.0 9.0 7.2 11.4 7.2Z",
        ),
        detailPaths = parseAll("M12.2 9.8V14.8M9.7 12.3H14.7M11.6 21.2L20.4 11.4M17.2 20.4H22.0"),
        detailStrokeWidth = 2.0f,
    )

    StickerIcon.Flask -> StickerLayers(
        rimPaths = parseAll(
            "M13.2 10.4H18.8M14.2 10.4V14.2L9.4 21.6C8.5 23.1 9.5 25 11.4 25H20.6C22.5 25 23.5 23.1 22.6 21.6L17.8 14.2V10.4Z",
            "M15 5.6A1.1 1.1 0 1 0 15 7.8A1.1 1.1 0 1 0 15 5.6Z",
            "M18.6 4.0A1.4 1.4 0 1 0 18.6 6.8A1.4 1.4 0 1 0 18.6 4.0Z",
        ),
        corePaths = parseAll(
            "M11 19.2C13.2 18.4 15.4 20.1 17.8 19.3C19.2 18.9 20.2 19 21 19.3L22.5 21.6C23.4 23 22.4 24.8 20.6 24.8H11.4C9.6 24.8 8.6 23 9.5 21.6Z",
            "M18.6 4.1A1.3 1.3 0 1 0 18.6 6.7A1.3 1.3 0 1 0 18.6 4.1Z",
        ),
        detailPaths = parseAll("M12.8 10.4H19.2"),
    )

    StickerIcon.Doc -> StickerLayers(
        rimPaths = parseAll(
            "M12.0 6.6H20.0C22.1 6.6 23.8 8.3 23.8 10.4V21.6C23.8 23.7 22.1 25.4 20.0 25.4H12.0" +
                "C9.9 25.4 8.2 23.7 8.2 21.6V10.4C8.2 8.3 9.9 6.6 12.0 6.6Z",
        ),
        detailPaths = parseAll("M11.8 11.6H20.2M11.8 15.8H18.6M11.8 20H15.8"),
    )

    StickerIcon.Ticket -> StickerLayers(
        rimPaths = parseAll(
            "M6.8 10.6C6.8 9.2 7.9 8.2 9.3 8.2H22.7C24.1 8.2 25.2 9.2 25.2 10.6V13.3" +
                "C23.6 13.3 22.4 14.5 22.4 16C22.4 17.5 23.6 18.7 25.2 18.7V21.4" +
                "C25.2 22.8 24.1 23.8 22.7 23.8H9.3C7.9 23.8 6.8 22.8 6.8 21.4V18.7" +
                "C8.4 18.7 9.6 17.5 9.6 16C9.6 14.5 8.4 13.3 6.8 13.3Z",
        ),
        detailPaths = parseAll("M14.2 12.2V13.8M14.2 18.2V19.8"),
    )

    StickerIcon.Crown -> StickerLayers(
        rimPaths = parseAll("M7.2 22.6L8.8 11.6L13.4 15.8L16 9.6L18.6 15.8L23.2 11.6L24.8 22.6Z"),
        detailPaths = parseAll("M8.4 19.6H23.6"),
    )

    StickerIcon.Clock -> StickerLayers(
        rimPaths = parseAll("M16 7.2A8.8 8.8 0 1 0 16 24.8A8.8 8.8 0 1 0 16 7.2Z"),
        detailPaths = parseAll("M16 11.6V16.2L19.2 18.2"),
    )

    StickerIcon.Droplet -> StickerLayers(
        rimPaths = parseAll("M16 6.2C19.4 10.8 22.6 14.8 22.6 19C22.6 22.8 19.7 25.8 16 25.8C12.3 25.8 9.4 22.8 9.4 19C9.4 14.8 12.6 10.8 16 6.2Z"),
        detailPaths = parseAll("M13.2 18.8C13.2 20.6 14.4 22 16.2 22"),
    )

    StickerIcon.Sun -> {
        val disk = "M16 9.8A6.2 6.2 0 1 0 16 22.2A6.2 6.2 0 1 0 16 9.8Z"
        // 8 radial rays (2.4u each) with colored vinyl core
        val rays = "M16 5.2V7.6M16 24.4V26.8M5.2 16H7.6M24.4 16H26.8" +
            "M8.4 8.4L10.1 10.1M21.9 21.9L23.6 23.6M23.6 8.4L21.9 10.1M10.1 21.9L8.4 23.6"
        val all = parseAll(disk, rays)
        StickerLayers(
            rimPaths = all,
            darkPaths = all,
            corePaths = parseAll(disk),
            coreStrokePaths = parseAll(rays),
            coreStrokeWidth = 1.3f,
        )
    }

    StickerIcon.Moon -> StickerLayers(
        rimPaths = parseAll("M23.4 20.2A9.2 9.2 0 1 1 14.0 7.0A10.5 10.5 0 0 0 23.4 20.2Z"),
    )

    StickerIcon.Cap -> StickerLayers(
        rimPaths = parseAll(
            "M16 8.2L25.2 12.8L16 17.4L6.8 12.8Z",
            "M10.4 15.2V20.6C10.4 22.2 12.9 23.6 16 23.6C19.1 23.6 21.6 22.2 21.6 20.6V15.2Z",
        ),
        detailPaths = parseAll("M9.6 14.4L16 17.6L22.4 14.4"),
    )
}

@Composable
fun PromiseMinimalIcon(
    icon: MinimalIcon,
    modifier: Modifier = Modifier,
    tint: Color = PromiseTheme.colors.paper,
    size: Dp = 24.dp,
) {
    val paths = remember(icon) {
        when (icon) {
            MinimalIcon.Menu -> parseAll("M4 6.5H20M4 12H20M4 17.5H14.5")
            MinimalIcon.Gear -> parseAll(
                "M12 3.8C13.1 3.8 13.8 5.1 14.8 5.5C15.9 5.9 17.2 5.2 18 6.0C18.8 6.8 18.1 8.1 18.5 9.2" +
                    "C18.9 10.2 20.2 10.9 20.2 12.0C20.2 13.1 18.9 13.8 18.5 14.8C18.1 15.9 18.8 17.2 18 18.0" +
                    "C17.2 18.8 15.9 18.1 14.8 18.5C13.8 18.9 13.1 20.2 12 20.2C10.9 20.2 10.2 18.9 9.2 18.5" +
                    "C8.1 18.1 6.8 18.8 6 18.0C5.2 17.2 5.9 15.9 5.5 14.8C5.1 13.8 3.8 13.1 3.8 12.0" +
                    "C3.8 10.9 5.1 10.2 5.5 9.2C5.9 8.1 5.2 6.8 6 6.0C6.8 5.2 8.1 5.9 9.2 5.5C10.2 5.1 10.9 3.8 12 3.8Z",
                "M12 9.2A2.8 2.8 0 1 0 12 14.8A2.8 2.8 0 1 0 12 9.2Z",
            )
            MinimalIcon.Haptic -> parseAll("M4.5 10V14M8.2 7.5V16.5M12 4.5V19.5M15.8 7.5V16.5M19.5 10V14")
            MinimalIcon.Volume -> parseAll(
                "M4.5 9.8H8L12.8 5.8V18.2L8 14.2H4.5C3.9 14.2 3.5 13.8 3.5 13.2V10.8C3.5 10.2 3.9 9.8 4.5 9.8Z",
                "M16.2 9.2C17.3 10.7 17.3 13.3 16.2 14.8M19.2 6.8C21.2 9.8 21.2 14.2 19.2 17.2",
            )
            MinimalIcon.Pencil -> parseAll(
                "M15.8 4.6C16.8 3.6 18.4 3.6 19.4 4.6C20.4 5.6 20.4 7.2 19.4 8.2L8.5 19.1L4.2 20L5.1 15.7L15.8 4.6Z",
                "M14.2 6.2L17.8 9.8",
            )
            MinimalIcon.User -> parseAll(
                "M12 4.2A3.6 3.6 0 1 0 12 11.4A3.6 3.6 0 1 0 12 4.2Z",
                "M5.4 19.6V18.2C5.4 15.7 7.6 14.2 10.6 14.2H13.4C16.4 14.2 18.6 15.7 18.6 18.2V19.6",
            )
            MinimalIcon.Bell -> parseAll(
                "M6.5 10.5C6.5 7.2 8.9 4.8 12 4.8C15.1 4.8 17.5 7.2 17.5 10.5C17.5 14.2 19.2 16 19.2 16H4.8C4.8 16 6.5 14.2 6.5 10.5Z",
                "M10.2 19.2C10.7 20 11.3 20.4 12 20.4C12.7 20.4 13.3 20 13.8 19.2",
            )
            MinimalIcon.Back -> parseAll("M19 12H5.5M11.2 6.2L5.2 12L11.2 17.8")
            MinimalIcon.Close -> parseAll("M6.5 6.5L17.5 17.5M17.5 6.5L6.5 17.5")
            MinimalIcon.Plus -> parseAll("M12 5.5V18.5M5.5 12H18.5")
            MinimalIcon.ChevronRight -> parseAll("M9.5 6.5L15 12L9.5 17.5")
            MinimalIcon.Refresh -> parseAll(
                "M19.2 10.2C18.4 6.9 15.5 4.6 12 4.6C8.2 4.6 5.1 7.4 4.7 11.1M19.5 5.8V10.4H14.9" +
                    "M4.8 13.8C5.6 17.1 8.5 19.4 12 19.4C15.8 19.4 18.9 16.6 19.3 12.9",
            )
            MinimalIcon.Check -> parseAll("M5.5 12.5L10 17L18.5 7.5")
            MinimalIcon.Checklist -> parseAll(
                "M7.9 4H16.1C18.0 4 19.5 5.5 19.5 7.4V16.6C19.5 18.5 18.0 20 16.1 20H7.9C6.0 20 4.5 18.5 4.5 16.6V7.4C4.5 5.5 6.0 4 7.9 4Z",
                "M8.2 12.2L10.8 14.8L15.8 9.4",
            )
            MinimalIcon.Trash -> parseAll(
                "M9.4 3.4H14.6M4.5 7.4H19.5M7 7.4L7.8 18.4C7.9 19.5 8.9 20.4 10.1 20.4H13.9C15.1 20.4 16.1 19.5 16.2 18.4L17 7.4",
                "M10.2 11.4V16.4M13.8 11.4V16.4",
            )
            MinimalIcon.Swap -> parseAll(
                "M5.5 8.5H18.5M14.8 5L18.5 8.5L14.8 12",
                "M18.5 15.5H5.5M9.2 12L5.5 15.5L9.2 19",
            )
            MinimalIcon.Cloud -> parseAll(
                "M7.2 18.2H17.2C19.5 18.2 21.2 16.6 21.2 14.5C21.2 12.6 19.8 11.1 17.9 10.9" +
                    "C17.3 7.8 14.7 5.6 11.6 5.6C8.5 5.6 6.0 7.9 5.5 11.0" +
                    "C3.9 11.5 2.8 12.9 2.8 14.6C2.8 16.6 4.7 18.2 7.2 18.2Z",
            )
            MinimalIcon.Minus -> parseAll("M5.5 12H18.5")
            MinimalIcon.Book -> parseAll(
                "M3.8 6.8C3.8 5.4 5 4.6 7.2 4.6C9.3 4.6 11 5.2 12 6.4C13 5.2 14.7 4.6 16.8 4.6C19 4.6 20.2 5.4 20.2 6.8V17.4C20.2 18.7 19.1 19.4 17 19.4C14.8 19.4 13.1 19.8 12 20.6C10.9 19.8 9.2 19.4 7 19.4C4.9 19.4 3.8 18.7 3.8 17.4Z",
                "M12 6.5V20.3",
            )
            MinimalIcon.Timer -> parseAll(
                "M12 6A7.2 7.2 0 1 0 12 20.4A7.2 7.2 0 1 0 12 6Z",
                "M12 9.6V13.2L14.5 14.8M9.4 3.2H14.6",
            )
            MinimalIcon.SunRoutine -> parseAll(
                "M12 7.8A4.2 4.2 0 1 0 12 16.2A4.2 4.2 0 1 0 12 7.8Z",
                "M12 3.2V5M12 19V20.8M3.2 12H5M19 12H20.8M5.8 5.8L7.1 7.1M16.9 16.9L18.2 18.2M18.2 5.8L16.9 7.1M7.1 16.9L5.8 18.2",
            )
        }
    }

    val compensatedStroke = (2.3f * 24f / size.value.coerceAtLeast(1f)).coerceIn(2.3f, 3.0f)

    Canvas(modifier = modifier.size(size)) {
        val factor = this.size.minDimension / 24f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            val stroke = Stroke(width = compensatedStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { drawPath(it, color = tint, style = stroke) }
        }
    }
}

@Composable
fun PromiseNavIcon(
    tab: NavTabIcon,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 27.dp,
) {
    val paper = PromiseTheme.colors.paper
    val ink = PromiseTheme.colors.inkNight
    val inactive = PromiseTheme.colors.iconInactive
    val outlinePaths = remember(tab) {
        when (tab) {
            NavTabIcon.TodayFlame -> parseAll("M12.5 3.5C15.6 7.4 19 10.8 19 15.2C19 19.2 15.9 21.8 12 21.8C8.1 21.8 5 19.1 5 15.1C5 12.6 6.2 10.6 8 9C7.8 10.6 8.5 11.7 9.5 12C9.1 8.8 10.4 5.8 12.5 3.5Z")
            NavTabIcon.StudyBook -> parseAll(
                "M3.8 6.8C3.8 5.4 5 4.6 7.2 4.6C9.3 4.6 11 5.2 12 6.4C13 5.2 14.7 4.6 16.8 4.6C19 4.6 20.2 5.4 20.2 6.8V17.4C20.2 18.7 19.1 19.4 17 19.4C14.8 19.4 13.1 19.8 12 20.6C10.9 19.8 9.2 19.4 7 19.4C4.9 19.4 3.8 18.7 3.8 17.4Z",
                "M12 6.5V20.3",
            )
            NavTabIcon.ProjectsTarget -> parseAll(
                "M12 4A8 8 0 1 0 12 20A8 8 0 1 0 12 4Z",
                "M12 8.2A3.8 3.8 0 1 0 12 15.8A3.8 3.8 0 1 0 12 8.2Z",
                "M12 12L18.5 5.5",
            )
            NavTabIcon.ProgressTrophy -> parseAll(
                "M7.2 4.8H16.8V10.8C16.8 13.8 14.7 16 12 16C9.3 16 7.2 13.8 7.2 10.8Z",
                "M4.2 6.6V11.4M19.8 6.6V11.4M12 16V19.8M8.2 20H15.8",
            )
        }
    }
    val solidMain = remember(tab) {
        when (tab) {
            NavTabIcon.TodayFlame -> parseAll(
                "M12.5 3.2C15.8 7.2 19.3 10.7 19.3 15.2C19.3 19.4 16.1 22 12 22C7.9 22 4.7 19.2 4.7 15.1C4.7 12.5 6 10.4 7.9 8.7C7.7 10.4 8.4 11.6 9.5 11.9C9.1 8.6 10.4 5.5 12.5 3.2Z",
                "M12.2 13.8C13.7 15.5 14.6 16.9 14.6 18.4C14.6 19.8 13.5 20.8 12 20.8C10.5 20.8 9.4 19.8 9.4 18.4C9.4 17.1 10.4 15.6 12.2 13.8Z",
            )
            NavTabIcon.StudyBook -> parseAll(
                "M3.6 6.8C3.6 5.3 4.9 4.4 7.2 4.4C9.4 4.4 10.9 5 12 6.2C13.1 5 14.6 4.4 16.8 4.4C19.1 4.4 20.4 5.3 20.4 6.8V17.5C20.4 18.9 19.2 19.6 17 19.6C14.8 19.6 13.1 20 12 20.8C10.9 20 9.2 19.6 7 19.6C4.8 19.6 3.6 18.9 3.6 17.5Z",
            )
            NavTabIcon.ProjectsTarget -> parseAll("M12.2 11.8L19.2 4.8")
            NavTabIcon.ProgressTrophy -> parseAll("M7 4.4H17V10.8C17 14 14.8 16.3 12 16.3C9.2 16.3 7 14 7 10.8Z")
        }
    }

    Canvas(modifier = modifier.size(size)) {
        val factor = this.size.minDimension / 24f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            if (!selected) {
                val stroke = Stroke(width = 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                outlinePaths.forEach { drawPath(it, color = inactive, style = stroke) }
            } else {
                when (tab) {
                    NavTabIcon.TodayFlame -> {
                        drawPath(solidMain[0], color = paper, style = Fill)
                        drawPath(solidMain[1], color = ink, style = Fill)
                    }
                    NavTabIcon.StudyBook -> {
                        drawPath(solidMain[0], color = paper, style = Fill)
                        drawRect(color = ink, topLeft = Offset(11.1f, 5.4f), size = Size(1.8f, 15.6f))
                    }
                    NavTabIcon.ProjectsTarget -> {
                        drawCircle(color = paper, radius = 8.6f, center = Offset(12f, 12f))
                        drawCircle(color = ink, radius = 5.3f, center = Offset(12f, 12f))
                        drawCircle(color = paper, radius = 2.6f, center = Offset(12f, 12f))
                        drawPath(solidMain[0], color = ink, style = Stroke(width = 3.8f, cap = StrokeCap.Round))
                        drawPath(solidMain[0], color = paper, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
                    }
                    NavTabIcon.ProgressTrophy -> {
                        drawPath(solidMain[0], color = paper, style = Fill)
                        drawRoundRect(paper, Offset(3.4f, 5.8f), Size(2.2f, 6.4f), CornerRadius(1.1f))
                        drawRoundRect(paper, Offset(18.4f, 5.8f), Size(2.2f, 6.4f), CornerRadius(1.1f))
                        drawRect(paper, Offset(10.8f, 15.8f), Size(2.4f, 3.6f))
                        drawRoundRect(paper, Offset(7.6f, 18.8f), Size(8.8f, 2.3f), CornerRadius(1.15f))
                    }
                }
            }
        }
    }
}

/**
 * Single-layer flat bolt used exclusively inside the #F4F2FF primary bottom CTA
 * and next to muted right-aligned XP amounts.
 */
@Composable
fun PromiseFlatBoltIcon(
    modifier: Modifier = Modifier,
    color: Color = PromiseTheme.colors.xpBlue,
    size: Dp = 20.dp,
) {
    val path = remember {
        PathParser().parsePathString("M13.8 2.8L5.6 13.4H11.6L10.2 21.2L18.4 10.6H12.4L13.8 2.8Z").toPath()
    }
    Canvas(modifier = modifier.size(size)) {
        val factor = this.size.minDimension / 24f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            drawPath(path, color = color, style = Fill)
            drawPath(path, color = color, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
        }
    }
}
