package com.github.yohannestz.geoforge.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.LocalElevationOverlay
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Shapes
import androidx.compose.material.Typography
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.yohannestz.geoforge.data.settings.ThemeMode

// Ride-hailing style: ink-black primary, one bright green accent, quiet greys.
private val Ink = Color(0xFF111111)
private val Green = Color(0xFF1DB954)
private val GreenDark = Color(0xFF2BD86A)
private val Coral = Color(0xFFFF5A36)

private val LightColors = lightColors(
    primary = Ink,
    primaryVariant = Color.Black,
    onPrimary = Color.White,
    secondary = Green,
    secondaryVariant = Color(0xFF14833B),
    onSecondary = Color.White,
    background = Color(0xFFF3F3F3),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    error = Color(0xFFE11900),
    onError = Color.White,
)

private val DarkColors = darkColors(
    primary = Color.White,
    primaryVariant = Color(0xFFE0E0E0),
    onPrimary = Ink,
    secondary = GreenDark,
    secondaryVariant = Green,
    onSecondary = Ink,
    background = Color(0xFF0B0B0B),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xFFF2F2F2),
    error = Color(0xFFFF6B57),
    onError = Ink,
)

/** Extra tokens M2's [Colors] doesn't have. */
@Immutable
data class ExtendedColors(
    /** Grey input / chip fill (the "Where to?" field). */
    val fill: Color,
    val fillStrong: Color,
    /** Selected segment inside a [fill] track. */
    val tabSelected: Color,
    val divider: Color,
    val muted: Color,
    val destination: Color,
    val accent: Color,
    val onAccent: Color,
    val mapRoute: Color,
    val mapCasing: Color,
    val scrim: Color,
)

private val LightExtended = ExtendedColors(
    fill = Color(0xFFF1F1F1),
    fillStrong = Color(0xFFE4E4E4),
    tabSelected = Color.White,
    divider = Color(0xFFE8E8E8),
    muted = Color(0xFF6B6B6B),
    destination = Coral,
    accent = Green,
    onAccent = Color.White,
    mapRoute = Ink,
    mapCasing = Color.White,
    scrim = Color(0x14000000),
)

private val DarkExtended = ExtendedColors(
    fill = Color(0xFF262626),
    fillStrong = Color(0xFF333333),
    tabSelected = Color(0xFF3D3D3D),
    divider = Color(0xFF2A2A2A),
    muted = Color(0xFFA0A0A0),
    destination = Color(0xFFFF7A5C),
    accent = GreenDark,
    onAccent = Ink,
    mapRoute = Color.White,
    mapCasing = Color(0xFF111111),
    scrim = Color(0x33000000),
)

private val LocalExtendedColors = staticCompositionLocalOf { LightExtended }

object GeoTheme {
    val colors: ExtendedColors
        @Composable @ReadOnlyComposable get() = LocalExtendedColors.current
}

private val AppTypography = Typography(
    h4 = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.5).sp),
    h5 = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.3).sp),
    h6 = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.2).sp),
    subtitle1 = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    subtitle2 = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    body1 = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp),
    body2 = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp),
    button = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.sp),
    caption = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    overline = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GeoForgeTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalExtendedColors provides if (darkTheme) DarkExtended else LightExtended,
        // Flat dark surfaces: no M2 elevation tint, so greys stay exactly as designed.
        LocalElevationOverlay provides null,
    ) {
        MaterialTheme(
            colors = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
