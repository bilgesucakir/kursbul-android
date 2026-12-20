package com.kursbul.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing steps and sizes of tokens.css (`--s1` ... `--s7`) and the Design 3.0 sizes (`--d3-*`). Touch sizes only: this is a phone. */
object KursbulSpacing {
    val s1: Dp = 4.dp
    val s2: Dp = 7.dp
    val s3: Dp = 11.dp
    val s4: Dp = 14.dp
    val s5: Dp = 22.dp
    val s6: Dp = 30.dp
    val s7: Dp = 44.dp

    /** Height of buttons and fields on touch screens (48 so it is also the smallest touch target). */
    val target: Dp = 48.dp

    /** Height of the round search field (`--d3-h-field` is 56); the funnel button next to it is the same size. */
    val fieldBox: Dp = 56.dp

    /** The smallest touch target Android asks for. */
    val touch: Dp = 48.dp

    /** Chip height on touch screens. */
    val chipHeight: Dp = 40.dp

    /** Icon size (`--icon`, 1.25rem). */
    val icon: Dp = 24.dp

    // ---- Design 3.0 ----
    /** A course-type pill on the band (`--d3-h-type`). */
    val typePill: Dp = 46.dp

    /** The coloured circle with a type icon, and the icon in it (`--d3-size-dot`, `--d3-size-dot-icon`). */
    val typeDot: Dp = 30.dp
    val typeDotIcon: Dp = 16.dp

    /** The kurum square on a result row (`--d3-size-logo-phone`). */
    val logo: Dp = 52.dp

    /** The kurum square on the band (`--d3-size-logo-band`). */
    val logoBand: Dp = 52.dp

    /** The five-colour stripe at the foot of the band (`--d3-h-stripe`). */
    val stripe: Dp = 6.dp

    /** How far the first card rises over the band on a phone (`--d3-overlap-phone`). */
    val overlap: Dp = 44.dp

    /** A segmented switch (`--d3-h-seg` is 36; 44 here so a segment is a comfortable tap). */
    val segment: Dp = 44.dp

    /** The width of a sign-in card (`--d3-w-auth`, 30rem). */
    val authWidth: Dp = 480.dp

    /** A step of the course finder's progress strip (`--d3-h-bar`). */
    val progressBar: Dp = 8.dp
    /** The course finder's arrow steps on the band (web `.chev li`): height, the point's depth, how far each tucks into the one before. */
    val chev: Dp = 40.dp
    val chevPoint: Dp = 12.dp
    val chevOverlap: Dp = 8.dp
}
