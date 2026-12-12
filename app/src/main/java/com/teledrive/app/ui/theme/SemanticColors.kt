package com.teledrive.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic colors that Material 3's [androidx.compose.material3.ColorScheme]
 * does not cover (success / warning / info / cloud / skeleton ...).
 *
 * Read them inside composables with `MaterialTheme.telefyColors.success`.
 * Never hardcode a status color again: a new theme only needs to override
 * these values in one place.
 */
@Immutable
data class TelefySemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val cloud: Color,
    val onCloud: Color,
    val glassBorder: Color,
    val skeleton: Color
) {
    companion object {
        fun dark(): TelefySemanticColors = TelefySemanticColors(
            success = Color(0xFF34D399),
            onSuccess = Color(0xFF022C22),
            successContainer = Color(0xFF064E3B),
            onSuccessContainer = Color(0xFFA7F3D0),
            warning = Color(0xFFFBBF24),
            onWarning = Color(0xFF451A03),
            warningContainer = Color(0xFF78350F),
            onWarningContainer = Color(0xFFFDE68A),
            danger = Color(0xFFF87171),
            onDanger = Color(0xFF450A0A),
            dangerContainer = Color(0xFF7F1D1D),
            onDangerContainer = Color(0xFFFECACA),
            info = Color(0xFF60A5FA),
            onInfo = Color(0xFF172554),
            infoContainer = Color(0xFF1E3A8A),
            onInfoContainer = Color(0xFFBFDBFE),
            cloud = Color(0xFF38BDF8),
            onCloud = Color(0xFF082F49),
            glassBorder = Color(0x33FFFFFF),
            skeleton = Color(0xFF243050)
        )

        fun light(): TelefySemanticColors = TelefySemanticColors(
            success = Color(0xFF047857),
            onSuccess = Color.White,
            successContainer = Color(0xFFD1FAE5),
            onSuccessContainer = Color(0xFF064E3B),
            warning = Color(0xFFB45309),
            onWarning = Color.White,
            warningContainer = Color(0xFFFEF3C7),
            onWarningContainer = Color(0xFF78350F),
            danger = Color(0xFFDC2626),
            onDanger = Color.White,
            dangerContainer = Color(0xFFFEE2E2),
            onDangerContainer = Color(0xFF7F1D1D),
            info = Color(0xFF2563EB),
            onInfo = Color.White,
            infoContainer = Color(0xFFDBEAFE),
            onInfoContainer = Color(0xFF1E3A8A),
            cloud = Color(0xFF0284C7),
            onCloud = Color.White,
            glassBorder = Color(0x1A0F172A),
            skeleton = Color(0xFFE2E8F0)
        )
    }
}

val LocalTelefySemanticColors = staticCompositionLocalOf { TelefySemanticColors.light() }

val MaterialTheme.telefyColors: TelefySemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalTelefySemanticColors.current
