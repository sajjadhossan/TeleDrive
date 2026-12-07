package com.teledrive.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

val BrandNavy = Color(0xFF010F4E)
val BrandAccent = Color(0xFF5B8CFF)
val AppBackground = Color(0xFF050B25)
val SurfaceDark = Color(0xFF0B1437)
val SurfaceVariantDark = Color(0xFF111C44)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA3AED0)
val DangerRed = Color(0xFFFF5722)
val SuccessGreen = Color(0xFF1D873B)

val TelefyColorScheme = darkColorScheme(
    primary = BrandAccent,
    onPrimary = Color.White,
    primaryContainer = BrandNavy,
    onPrimaryContainer = Color.White,
    secondary = BrandAccent,
    onSecondary = Color.White,
    background = AppBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    error = DangerRed,
    onError = Color.White
)
