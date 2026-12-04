package dev.tortugas.artemis.desktop.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NocturneColors {
    val CanvasInk = Color(0xFF090C12)
    val SidebarSurface = Color(0xFF0D121B)
    val GlassSurface = Color(0xE0131924)
    val IslandGlass = Color(0xE0131922)
    val CardSurface = Color(0xFF161D2A)
    val CardSurfaceFocused = Color(0xFF1E2738)

    val AmbientGlowAmber = Color(0x33F59E0B)
    val AmbientGlowCyan = Color(0x2922D3EE)

    val SpecularBorder = Color(0x26FFFFFF)
    val HairlineBorder = Color(0xFF243044)

    val AccentGaming = Color(0xFFF59E0B)
    val AccentGamingBright = Color(0xFFFBBF24)
    val AccentDesktop = Color(0xFF22D3EE)
    val AccentDesktopBright = Color(0xFF38BDF8)
    val CardBorderGlowStart = Color(0xFF22D3EE)
    val CardBorderGlowEnd = Color(0xFFF59E0B)

    val StatusOnline = Color(0xFF10B981)
    val StatusOffline = Color(0xFF475569)
    val Danger = Color(0xFFF43F5E)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val NocturneColorScheme = darkColorScheme(
    primary = NocturneColors.AccentDesktop,
    onPrimary = NocturneColors.CanvasInk,
    secondary = NocturneColors.AccentGaming,
    onSecondary = NocturneColors.CanvasInk,
    background = NocturneColors.CanvasInk,
    onBackground = NocturneColors.TextPrimary,
    surface = NocturneColors.CardSurface,
    onSurface = NocturneColors.TextPrimary,
    surfaceVariant = NocturneColors.GlassSurface,
    onSurfaceVariant = NocturneColors.TextSecondary,
    outline = NocturneColors.HairlineBorder,
    error = NocturneColors.Danger
)

val NocturneTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp)
)

fun Modifier.nocturneGlass(
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = NocturneColors.GlassSurface,
    borderColor: Color = NocturneColors.HairlineBorder
): Modifier = this
    .clip(shape)
    .background(containerColor, shape)
    .border(1.dp, borderColor, shape)
    .drawBehind {
        drawLine(color = NocturneColors.SpecularBorder, start = Offset(12f, 1f), end = Offset(size.width - 12f, 1f), strokeWidth = 1.dp.toPx())
    }

@Composable
fun ArtemisDesktopTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NocturneColorScheme, typography = NocturneTypography, content = content)
}
