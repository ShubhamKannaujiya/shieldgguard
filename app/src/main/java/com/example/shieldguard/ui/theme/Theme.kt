package com.example.shieldguard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.shieldguard.core.model.ThreatLevel

/** Neon-on-midnight palette. The app is always dark. */
object Palette {
    val Bg = Color(0xFF05080F)
    val Surface = Color(0xFF0E1424)
    val SurfaceHigh = Color(0xFF172038)
    val Cyan = Color(0xFF00E5FF)
    val Violet = Color(0xFF7C4DFF)
    val Pink = Color(0xFFFF4FD8)
    val Text = Color(0xFFEAF2FF)
    val Muted = Color(0xFF8A97B5)
    val Safe = Color(0xFF00E68A)
    val Warning = Color(0xFFFFB547)
    val Critical = Color(0xFFFF4D6D)
}

val SafeColor = Palette.Safe
val WarningColor = Palette.Warning
val CriticalColor = Palette.Critical

val AccentBrush: Brush = Brush.linearGradient(listOf(Palette.Cyan, Palette.Violet))
val VioletBrush: Brush = Brush.linearGradient(listOf(Palette.Violet, Palette.Pink))
val DangerBrush: Brush = Brush.linearGradient(listOf(Palette.Pink, Palette.Critical))

private val DarkScheme = darkColorScheme(
    primary = Palette.Cyan,
    onPrimary = Palette.Bg,
    secondary = Palette.Violet,
    onSecondary = Color.White,
    background = Palette.Bg,
    onBackground = Palette.Text,
    surface = Palette.Surface,
    onSurface = Palette.Text,
    surfaceVariant = Palette.SurfaceHigh,
    onSurfaceVariant = Palette.Muted,
    error = Palette.Critical,
    outline = Palette.Muted,
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displayMedium = t.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
    )
}

@Composable
fun ShieldGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, typography = AppTypography, content = content)
}

fun ThreatLevel.color(): Color = when (this) {
    ThreatLevel.SAFE -> SafeColor
    ThreatLevel.WARNING -> WarningColor
    ThreatLevel.CRITICAL -> CriticalColor
}

fun scoreColor(score: Int): Color = when {
    score >= 80 -> SafeColor
    score >= 50 -> WarningColor
    else -> CriticalColor
}
