package com.kursbul.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Corner sizes of Design 3.0 (tokens.css `--d3-radius-*`; table in `docs/design-3.0.md`).
 */
object KursbulShapes {
    /** Buttons, fields, chips, menu items: 24, half a control's height, so they read as pills (`--d3-radius-control`). */
    val control = RoundedCornerShape(24.dp)

    /** Cards, sheets, dialogs, messages: 16 (`--d3-radius-card`). */
    val card = RoundedCornerShape(16.dp)

    /** The kurum square on a row or a band: 14 (`--d3-radius-logo`). */
    val logo = RoundedCornerShape(14.dp)

    /** Buttons, fields and rows of the kurum panel ("quiet" Design 3.0): 12 (`--d3-radius-quiet`). */
    val quiet = RoundedCornerShape(12.dp)

    /** Pills, avatars, the type dots. */
    val pill = CircleShape
}

internal val KursbulMaterialShapes = Shapes(
    extraSmall = KursbulShapes.quiet,
    small = KursbulShapes.control,
    medium = KursbulShapes.card,
    large = KursbulShapes.card,
    extraLarge = KursbulShapes.card,
)
