package com.mr.apkbuilder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Vibrant Colorful Light Palette
val BgLight = Color(0xFFF4F7FE)
val SurfaceWhite = Color(0xFFFFFFFF)
val PrimaryIndigo = Color(0xFF4F46E5)
val VibrantPurple = Color(0xFF7C3AED)
val ElectricCyan = Color(0xFF06B6D4)
val PinkAccent = Color(0xFFEC4899)
val OrangeWarm = Color(0xFFF97316)

val PrimarySoft = Color(0xFFEEF2FF)
val PurpleSoft = Color(0xFFF5F3FF)
val CyanSoft = Color(0xFFECFEFF)

val SuccessGreen = Color(0xFF10B981)
val SuccessBg = Color(0xFFD1FAE5)
val ErrorRed = Color(0xFFF43F5E)
val ErrorBg = Color(0xFFFFE4E6)
val WarningAmber = Color(0xFFF59E0B)
val WarningBg = Color(0xFFFEF3C7)

val TextDark = Color(0xFF0F172A)
val TextMuted = Color(0xFF64748B)
val BorderSoft = Color(0xFFE2E8F0)

val HeroGradientColors = listOf(PrimaryIndigo, VibrantPurple, ElectricCyan)

private val LightColors = lightColorScheme(
    primary = PrimaryIndigo,
    onPrimary = Color.White,
    primaryContainer = PrimarySoft,
    onPrimaryContainer = PrimaryIndigo,
    secondary = VibrantPurple,
    tertiary = ElectricCyan,
    background = BgLight,
    surface = SurfaceWhite,
    onBackground = TextDark,
    onSurface = TextDark,
    outlineVariant = BorderSoft
)

@Composable
fun MRApkBuilderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
