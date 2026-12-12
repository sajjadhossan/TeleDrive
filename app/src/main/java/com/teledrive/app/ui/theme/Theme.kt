package com.teledrive.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

@Composable
fun TelefyTheme(
    preset: ThemePreset = ThemeManager.currentPreset,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val baseScheme = if (preset == ThemePreset.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme || ThemeManager.isDarkMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        ThemeManager.getColorScheme(preset)
    }
    val customAccent = ThemeManager.customAccentColor
    val colorScheme = if (customAccent != null) baseScheme.copy(primary = customAccent) else baseScheme
    val semanticColors = ThemeManager.getSemanticColors(colorScheme)

    CompositionLocalProvider(
        LocalTelefySemanticColors provides semanticColors,
        LocalTelefySpacing provides TelefySpacing()
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TelefyTypography,
            shapes = TelefyShapes,
            content = content
        )
    }
}
