package com.teledrive.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Corner radii mirrored from [TelefyShapes] for components that take a Dp. */
object TelefyCorners {
    val extraSmall = 8.dp
    val small = 12.dp
    val medium = 16.dp
    val large = 24.dp
    val extraLarge = 32.dp
    val pill = 50.dp
}

/**
 * Telefy shape scale. Prefer `MaterialTheme.shapes.*` over inline
 * `RoundedCornerShape(...)` so every surface rounds consistently.
 */
val TelefyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)
