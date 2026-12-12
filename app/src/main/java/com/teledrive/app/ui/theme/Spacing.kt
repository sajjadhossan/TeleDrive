package com.teledrive.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 4dp-based spacing scale. Use via `MaterialTheme.spacing` (or [TelefySpacing]
 * directly) instead of magic numbers like `padding(13.dp)`.
 */
@Immutable
data class TelefySpacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp
)

val LocalTelefySpacing = staticCompositionLocalOf { TelefySpacing() }

val MaterialTheme.spacing: TelefySpacing
    @Composable
    @ReadOnlyComposable
    get() = LocalTelefySpacing.current
