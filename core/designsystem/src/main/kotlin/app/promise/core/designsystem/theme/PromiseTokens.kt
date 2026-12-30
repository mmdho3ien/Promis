package app.promise.core.designsystem.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.promise.core.designsystem.sound.AndroidSynthesizedSoundPlayer
import app.promise.core.designsystem.sound.LocalPromiseSoundEnabled
import app.promise.core.designsystem.sound.LocalPromiseSoundPlayer
import app.promise.core.designsystem.sound.PromiseSoundPlayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.promise.core.designsystem.R

@Immutable
data class PromiseColorScheme(
    val inkNight: Color = Color(0xFF090B18),
    val stickerChannel: Color = Color(0xFF070812),
    val slateRaised: Color = Color(0xFF222430),
    val slateLedge: Color = Color(0xFF1B1E27),
    val drawerPanel: Color = Color(0xFF151723),
    val paper: Color = Color(0xFFF4F2FF),
    val paperLedge: Color = Color(0xFFDDDBE6),
    val textSecondary: Color = Color(0xFFA09FB1),
    val textTertiary: Color = Color(0xFF7D8091),
    val iconInactive: Color = Color(0xFF4F515E),
    val violet: Color = Color(0xFF9178E6),
    val violetDeep: Color = Color(0xFF1E174B),
    val violetDeepTrack: Color = Color(0xFF120E31),
    val violetIcon: Color = Color(0xFF917BE0),
    val xpBlue: Color = Color(0xFF5FA0FE),
    val streakOrange: Color = Color(0xFFFC7D5A),
    val mint: Color = Color(0xFF0FB380),
    val mintSoft: Color = Color(0xFF75E3BE),
    val rose: Color = Color(0xFFFF6A6B),
    val sun: Color = Color(0xFFF3B440),
    val bubblegum: Color = Color(0xFFFFBAE6),
    val sky: Color = Color(0xFFB5D1FF),
)

/**
 * Darkens a solid pastel block fill by ~26% RGB (~15% perceptual lightness)
 * to produce its solid bottom ledge per DESIGN.md's Ledge Rule.
 */
fun Color.solidBlockLedge(): Color = Color(
    red = (red * 0.73f).coerceIn(0f, 1f),
    green = (green * 0.73f).coerceIn(0f, 1f),
    blue = (blue * 0.73f).coerceIn(0f, 1f),
    alpha = alpha,
)

@OptIn(ExperimentalTextApi::class)
val BricolageGrotesqueFamily = FontFamily(
    Font(
        resId = R.font.bricolage_grotesque,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.width(100f),
            FontVariation.opticalSizing(18.sp),
        ),
    ),
    Font(
        resId = R.font.bricolage_grotesque,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.width(100f),
            FontVariation.opticalSizing(22.sp),
        ),
    ),
    Font(
        resId = R.font.bricolage_grotesque,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(800),
            FontVariation.width(100f),
            FontVariation.opticalSizing(32.sp),
        ),
    ),
)

@OptIn(ExperimentalTextApi::class)
val FigtreeFamily = FontFamily(
    Font(
        resId = R.font.figtree,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.figtree,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.figtree,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
)

@Immutable
data class PromiseTypographyScheme(
    val display: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp,
    ),
    val timer: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 74.sp,
        lineHeight = 76.sp,
        letterSpacing = (-2.0).sp,
        fontFeatureSettings = "tnum",
    ),
    val wheel: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 48.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.96).sp,
    ),
    val sectionTitle: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.35).sp,
    ),
    val headline: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
    ),
    val button: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.5.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.18).sp,
    ),
    val stat: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.18).sp,
    ),
    val title: TextStyle = TextStyle(
        fontFamily = BricolageGrotesqueFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.16).sp,
    ),
    val sectionLabel: TextStyle = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 18.sp,
    ),
    val body: TextStyle = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    val meta: TextStyle = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 16.5.sp,
    ),
    val overlineCaps: TextStyle = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 14.5.sp,
        letterSpacing = 0.6.sp,
    ),
)

object PromiseShapes {
    val card = RoundedCornerShape(24.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val wheelBox = RoundedCornerShape(26.dp)
    val field = RoundedCornerShape(18.dp)
    val block = RoundedCornerShape(14.dp)
    val pill = CircleShape

    val cardRadius: Dp = 24.dp
    val sheetRadius: Dp = 28.dp
    val wheelBoxRadius: Dp = 26.dp
    val fieldRadius: Dp = 18.dp
    val blockRadius: Dp = 14.dp
}

object PromiseLedge {
    val stroke: Dp = 1.5.dp
    val compact: Dp = 3.5.dp
    val chip: Dp = 4.dp
    val card: Dp = 4.5.dp
}

object PromiseLayout {
    val screenMargin: Dp = 16.dp
    val topBarHeight: Dp = 56.dp
    val sectionGap: Dp = 28.dp
    val sectionHeaderGap: Dp = 12.dp
    val cardGap: Dp = 10.dp
    val rowPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 16.dp)
    val minTouch: Dp = 48.dp
    val maxContentWidth: Dp = 600.dp
}

object PromiseSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 28.dp
}

/**
 * Explicit no-op Indication so zero Material ripples or default focus wash ever appear;
 * all press feedback is physical (ledge sink + spring + haptic).
 */
private object NoRippleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() {
                drawContent()
            }
        }

    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this
}

val LocalPromiseColors = staticCompositionLocalOf { PromiseColorScheme() }
val LocalPromiseTypography = staticCompositionLocalOf { PromiseTypographyScheme() }
val LocalPromiseHapticsEnabled = staticCompositionLocalOf { true }

object PromiseTheme {
    val colors: PromiseColorScheme
        @Composable get() = LocalPromiseColors.current

    val typography: PromiseTypographyScheme
        @Composable get() = LocalPromiseTypography.current

    val hapticsEnabled: Boolean
        @Composable get() = LocalPromiseHapticsEnabled.current

    val soundEffectsEnabled: Boolean
        @Composable get() = LocalPromiseSoundEnabled.current

    val soundPlayer: PromiseSoundPlayer
        @Composable get() = LocalPromiseSoundPlayer.current
}

@Composable
fun PromiseTheme(
    colors: PromiseColorScheme = PromiseColorScheme(),
    typography: PromiseTypographyScheme = PromiseTypographyScheme(),
    hapticsEnabled: Boolean = true,
    soundEffectsEnabled: Boolean = true,
    soundPlayer: PromiseSoundPlayer = AndroidSynthesizedSoundPlayer.Shared,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalPromiseColors provides colors,
        LocalPromiseTypography provides typography,
        LocalPromiseHapticsEnabled provides hapticsEnabled,
        LocalPromiseSoundEnabled provides soundEffectsEnabled,
        LocalPromiseSoundPlayer provides soundPlayer,
        LocalIndication provides NoRippleIndication,
        content = content,
    )
}
