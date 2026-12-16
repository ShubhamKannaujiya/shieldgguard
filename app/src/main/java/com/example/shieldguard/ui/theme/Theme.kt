package com.example.shieldguard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.shieldguard.core.model.ThreatLevel

val SafeColor = Color(0xFF2E7D32)
val WarningColor = Color(0xFFEF8F00)
val CriticalColor = Color(0xFFC62828)

private val LightScheme = lightColorScheme(primary = Color(0xFF0B57D0), secondary = Color(0xFF3A6A8C))
private val DarkScheme = darkColorScheme(primary = Color(0xFFA8C7FA), secondary = Color(0xFFB8CAD9))

@Composable
fun ShieldGuardTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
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
