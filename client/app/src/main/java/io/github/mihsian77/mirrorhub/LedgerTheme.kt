package io.github.mihsian77.mirrorhub

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** C+ 纸本手册：纸 / 墨 / 琥珀是品牌色，蓝绿红只承担链接、通过、失败。 */
@Immutable
data class LedgerPalette(
    val bg: Color,
    val bg2: Color,
    val panel: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val line2: Color,
    val frame: Color,
    val blue: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val solid: Color,
    val onSolid: Color,
    val accentOnSolid: Color,
    val errorBg: Color,
    val amberSoft: Color,
    val blockRight: Color,
    val onBlockRight: Color,
    val contrastBg: Color,
    val contrastFg: Color,
)

val LightLedgerPalette = LedgerPalette(
    bg = Color(0xFFF4EFE4),
    bg2 = Color(0xFFEAE2D2),
    panel = Color(0xFFF8F4EB),
    text = Color(0xFF17150F),
    muted = Color(0xFF5F5749),
    faint = Color(0xFF7D7260),
    line = Color(0xFFBFB39D),
    line2 = Color(0xFFD6CCB9),
    frame = Color(0xFF17150F),
    blue = Color(0xFF1F55A3),
    green = Color(0xFF236149),
    amber = Color(0xFFE8D44D),
    red = Color(0xFFA93828),
    solid = Color(0xFF17150F),
    onSolid = Color(0xFFF4EFE4),
    accentOnSolid = Color(0xFFE8D44D),
    errorBg = Color(0xFFEFDCD5),
    amberSoft = Color(0xFFEEDFA6),
    blockRight = Color(0xFF17150F),
    onBlockRight = Color(0xFFF4EFE4),
    contrastBg = Color(0xFF17150F),
    contrastFg = Color(0xFFF4EFE4),
)

val DarkLedgerPalette = LedgerPalette(
    bg = Color(0xFF12110E),
    bg2 = Color(0xFF24211B),
    panel = Color(0xFF1C1A16),
    text = Color(0xFFF2EDE1),
    muted = Color(0xFFA99E8B),
    faint = Color(0xFF7E7565),
    line = Color(0xFF5C5446),
    line2 = Color(0xFF37322A),
    frame = Color(0xFF6F6554),
    blue = Color(0xFF7EA4E6),
    green = Color(0xFF6FC69C),
    amber = Color(0xFFEFD85A),
    red = Color(0xFFE58A7D),
    solid = Color(0xFFEFD85A),
    onSolid = Color(0xFF12110E),
    accentOnSolid = Color(0xFF12110E),
    errorBg = Color(0xFF3A1F1A),
    amberSoft = Color(0xFF3A3418),
    blockRight = Color(0xFFF2EDE1),
    onBlockRight = Color(0xFF12110E),
    contrastBg = Color(0xFF2A261F),
    contrastFg = Color(0xFFF2EDE1),
)

val LocalLedger = staticCompositionLocalOf { LightLedgerPalette }

val LedgerMono = FontFamily.Monospace
val LedgerSans = FontFamily.SansSerif

private val LedgerTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Black,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Black,
        fontSize = 22.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = LedgerSans,
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.5.sp,
    ),
)

private val ZeroShape = RoundedCornerShape(0.dp)
private val LedgerShapes = Shapes(
    extraSmall = ZeroShape,
    small = ZeroShape,
    medium = ZeroShape,
    large = ZeroShape,
    extraLarge = ZeroShape,
)

@Composable
fun MirrorHubTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkLedgerPalette else LightLedgerPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.solid,
            onPrimary = p.onSolid,
            primaryContainer = p.amber,
            onPrimaryContainer = p.onSolid,
            secondary = p.blue,
            onSecondary = p.bg,
            background = p.bg,
            onBackground = p.text,
            surface = p.panel,
            onSurface = p.text,
            surfaceVariant = p.bg2,
            onSurfaceVariant = p.muted,
            outline = p.frame,
            outlineVariant = p.line2,
            error = p.red,
            onError = p.bg,
        )
    } else {
        lightColorScheme(
            primary = p.solid,
            onPrimary = p.onSolid,
            primaryContainer = p.amber,
            onPrimaryContainer = p.text,
            secondary = p.blue,
            onSecondary = p.bg,
            background = p.bg,
            onBackground = p.text,
            surface = p.panel,
            onSurface = p.text,
            surfaceVariant = p.bg2,
            onSurfaceVariant = p.muted,
            outline = p.frame,
            outlineVariant = p.line2,
            error = p.red,
            onError = p.bg,
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalLedger provides p) {
        MaterialTheme(
            colorScheme = scheme,
            typography = LedgerTypography,
            shapes = LedgerShapes,
            content = content,
        )
    }
}