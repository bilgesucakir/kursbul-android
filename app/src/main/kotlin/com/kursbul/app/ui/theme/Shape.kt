package com.kursbul.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Three corner sizes by what the thing is (tokens.css `--radius`, `--radius-card`, `--radius-pill`). */
object KursbulShapes {
    /** Fields, buttons, menu items, rows: 7. */
    val control = RoundedCornerShape(7.dp)

    /** Panels, cards, messages, dialogs: 11. */
    val card = RoundedCornerShape(11.dp)

    /** Chips, status pills, avatars. */
    val pill = CircleShape
}

internal val KursbulMaterialShapes = Shapes(
    extraSmall = KursbulShapes.control,
    small = KursbulShapes.control,
    medium = KursbulShapes.card,
    large = KursbulShapes.card,
    extraLarge = KursbulShapes.card,
)
