package com.teledrive.app.ui.theme

import android.util.Log
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

enum class ThemePreset(val displayName: String, val description: String, val icon: String) {
    TELEFY_MODERN("Day Mode (Clean Light)", "Minimalist Crisp Light & Deep Obsidian Contrast", "☀️"),
    AMOLED_BLACK("Full Black High-Contrast", "Pure #000000 Black & 100% Readable Text", "🖤"),
    IPHONE_GLASS("iPhone Frosted Glass", "Translucent Glass Effect & Crystal-Clear Text", "🧊"),
    CYBERPUNK_MIDNIGHT("Cyberpunk Midnight", "Electric Cyan & Deep Navy Blue", "🌌"),
    OCEANIC_GLASS("Oceanic Glass", "Frosted Aquamarine & Live Glass Blur", "🌊"),
    MATERIAL_EXPRESSIVE("Material Expressive", "Android 15 Sunset Violet & Amber", "🎨"),
    MATERIAL_YOU("Material You Dynamic", "Matches Your Device Wallpaper", "✨")
}

data class ThemeGradients(
    val primaryGradient: Brush,
    val cardGlowGradient: Brush,
    val surfaceGradient: Brush
)

object ThemeManager {
    private const val PREFS_NAME = "teledrive_theme_prefs"
    private const val KEY_PRESET = "selected_theme_preset"
    private const val KEY_ACCENT_ARGB = "custom_accent_argb"

    var currentPreset by mutableStateOf(ThemePreset.TELEFY_MODERN)
    var isDarkMode by mutableStateOf(false)
    var customAccentColor by mutableStateOf<Color?>(null)
    var glassAlpha by mutableStateOf(0.80f)

    fun saveGlassAlpha(context: android.content.Context, alpha: Float) {
        glassAlpha = alpha.coerceIn(0.55f, 0.95f)
        context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putFloat("glass_alpha", glassAlpha).apply()
    }

    fun init(context: android.content.Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val savedPreset = prefs.getString(KEY_PRESET, null)
        if (savedPreset != null) {
            try {
                currentPreset = ThemePreset.valueOf(savedPreset)
                isDarkMode = currentPreset != ThemePreset.TELEFY_MODERN
            } catch (e: Exception) { Log.w("ThemeManager", "Ignored exception: ${e.message}", e) }
        }
        val argb = prefs.getInt(KEY_ACCENT_ARGB, 0)
        customAccentColor = if (argb != 0) Color(argb) else null
    }

    fun savePreset(context: android.content.Context, preset: ThemePreset) {
        currentPreset = preset
        isDarkMode = preset != ThemePreset.TELEFY_MODERN
        context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putString(KEY_PRESET, preset.name).apply()
    }

    fun saveCustomAccent(context: android.content.Context, color: Color?) {
        customAccentColor = color
        val argb = if (color != null) android.graphics.Color.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt()
        ) else 0
        context.applicationContext.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putInt(KEY_ACCENT_ARGB, argb).apply()
    }

    fun toggleDayNight() {
        isDarkMode = !isDarkMode
        currentPreset = if (isDarkMode) ThemePreset.AMOLED_BLACK else ThemePreset.TELEFY_MODERN
    }

    fun getColorScheme(preset: ThemePreset = currentPreset): ColorScheme {
        return when (preset) {
            ThemePreset.TELEFY_MODERN -> lightColorScheme(
                primary = Color(0xFF2563EB),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDBEAFE),
                secondary = Color(0xFF10B981),
                background = Color(0xFFF6F8FC),
                surface = Color(0xFFFFFFFF),
                surfaceVariant = Color(0xFFECEFF5),
                onBackground = Color(0xFF0F172A),
                onSurface = Color(0xFF0F172A),
                onSurfaceVariant = Color(0xFF475569)
            )
            ThemePreset.AMOLED_BLACK -> darkColorScheme(
                primary = Color(0xFF38BDF8),
                onPrimary = Color.Black,
                primaryContainer = Color(0xFF1A2234),
                secondary = Color(0xFF10B981),
                background = Color(0xFF000000),
                surface = Color(0xFF0A0B0E),
                surfaceVariant = Color(0xFF161820),
                onBackground = Color(0xFFFFFFFF),
                onSurface = Color(0xFFFFFFFF),
                onSurfaceVariant = Color(0xFFD1D5DB)
            )
            ThemePreset.IPHONE_GLASS -> darkColorScheme(
                primary = Color(0xFF38BDF8),
                onPrimary = Color(0xFF021627),
                primaryContainer = Color(0x991E3A5F),
                onPrimaryContainer = Color(0xFFFFFFFF),
                secondary = Color(0xFF60A5FA),
                onSecondary = Color(0xFF021627),
                background = Color(0xFF070D1A),
                surface = Color(0xFF162238).copy(alpha = glassAlpha),
                surfaceVariant = Color(0xFF24344F).copy(alpha = (glassAlpha - 0.08f).coerceAtLeast(0.45f)),
                outline = Color(0x66FFFFFF),
                outlineVariant = Color(0x33FFFFFF),
                onBackground = Color(0xFFFFFFFF),
                onSurface = Color(0xFFFFFFFF),
                onSurfaceVariant = Color(0xFFF1F5F9)
            )
            ThemePreset.CYBERPUNK_MIDNIGHT -> darkColorScheme(
                primary = Color(0xFF38BDF8),
                onPrimary = Color(0xFF001E2E),
                primaryContainer = Color(0xFF0F2B5C),
                secondary = Color(0xFF818CF8),
                background = Color(0xFF070C1E),
                surface = Color(0xFF0F1A3E),
                surfaceVariant = Color(0xFF162557),
                onBackground = Color.White,
                onSurface = Color.White,
                onSurfaceVariant = Color(0xFFA5B4FC)
            )
            ThemePreset.OCEANIC_GLASS -> darkColorScheme(
                primary = Color(0xFF64FFDA),
                onPrimary = Color(0xFF00382E),
                primaryContainer = Color(0xFF0A303D),
                secondary = Color(0xFF00E676),
                background = Color(0xFF0A192F),
                surface = Color(0xFF112240),
                surfaceVariant = Color(0xFF1D3557),
                onBackground = Color.White,
                onSurface = Color.White,
                onSurfaceVariant = Color(0xFF8892B0)
            )
            ThemePreset.MATERIAL_EXPRESSIVE, ThemePreset.MATERIAL_YOU -> darkColorScheme(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378B),
                secondary = Color(0xFFFFB74D),
                background = Color(0xFF130E20),
                surface = Color(0xFF1F1735),
                surfaceVariant = Color(0xFF2C224B),
                onBackground = Color.White,
                onSurface = Color.White,
                onSurfaceVariant = Color(0xFFCCC2DC)
            )
        }
    }

    /**
     * Semantic status colors for the active scheme. Dark/light is decided by
     * the background luminance, and the cloud accent follows the theme's
     * primary so every preset stays coherent.
     */
    fun getSemanticColors(scheme: ColorScheme): TelefySemanticColors {
        val base = if (scheme.background.luminance() < 0.5f) {
            TelefySemanticColors.dark()
        } else {
            TelefySemanticColors.light()
        }
        return base.copy(cloud = scheme.primary, onCloud = scheme.onPrimary)
    }

    fun getGradients(preset: ThemePreset = currentPreset): ThemeGradients {
        return when (preset) {
            ThemePreset.TELEFY_MODERN -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF38BDF8))),
                cardGlowGradient = Brush.linearGradient(listOf(Color(0xFF2563EB).copy(alpha = 0.2f), Color(0xFF38BDF8).copy(alpha = 0.05f))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FC)))
            )
            ThemePreset.AMOLED_BLACK -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8))),
                cardGlowGradient = Brush.linearGradient(listOf(Color(0xFF2C2C2E), Color(0xFF12141A))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xFF12141A), Color(0xFF000000)))
            )
            ThemePreset.CYBERPUNK_MIDNIGHT -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8))),
                cardGlowGradient = Brush.linearGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.5f), Color(0xFF818CF8).copy(alpha = 0.2f))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xFF0F1A3E), Color(0xFF070C1E)))
            )
            ThemePreset.OCEANIC_GLASS -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFF64FFDA), Color(0xFF00E676))),
                cardGlowGradient = Brush.linearGradient(listOf(Color(0xFF64FFDA).copy(alpha = 0.4f), Color(0xFF0A192F).copy(alpha = 0.1f))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xFF112240), Color(0xFF0A192F)))
            )
            ThemePreset.IPHONE_GLASS -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFFA78BFA))),
                cardGlowGradient = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color(0xFF38BDF8).copy(alpha = 0.08f))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xCC1E293B), Color(0xE60B1220)))
            )
            ThemePreset.MATERIAL_EXPRESSIVE, ThemePreset.MATERIAL_YOU -> ThemeGradients(
                primaryGradient = Brush.horizontalGradient(listOf(Color(0xFFD0BCFF), Color(0xFFFFB74D))),
                cardGlowGradient = Brush.linearGradient(listOf(Color(0xFFD0BCFF).copy(alpha = 0.5f), Color(0xFFFFB74D).copy(alpha = 0.2f))),
                surfaceGradient = Brush.verticalGradient(listOf(Color(0xFF1F1735), Color(0xFF130E20)))
            )
        }
    }
}
