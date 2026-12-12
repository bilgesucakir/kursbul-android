package com.kursbul.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing steps and sizes of tokens.css (`--s1` ... `--s7`, `--target`, `--chip-h`). Touch sizes only: this is a phone. */
object KursbulSpacing {
    val s1: Dp = 4.dp
    val s2: Dp = 7.dp
    val s3: Dp = 11.dp
    val s4: Dp = 14.dp
    val s5: Dp = 22.dp
    val s6: Dp = 30.dp
    val s7: Dp = 44.dp

    /** Height of buttons and fields on touch screens. */
    val target: Dp = 44.dp

    /** Chip height on touch screens. */
    val chipHeight: Dp = 36.dp

    /** Icon size (`--icon`, 1.25rem). */
    val icon: Dp = 24.dp
}
