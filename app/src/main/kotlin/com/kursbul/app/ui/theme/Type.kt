package com.kursbul.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kursbul.app.R

/**
 * Figtree (SIL Open Font License, `res/font/figtree.ttf`, the variable font), with the weights the web uses:
 * 400 text, 600 labels, 700 strong, 750 page titles, 800 the wordmark.
 */
val FigtreeFamily = FontFamily(
    listOf(400, 500, 600, 700, 750, 800).map { weight ->
        Font(
            resId = R.font.figtree,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

/** The web scale in rem of the base size (tokens.css `--fs-*`), with the Android base of 16sp. */
object KursbulType {
    /** The base size in sp, the same 15 as the web `--fs-base`; every other size is a rem ratio of it. */
    const val BASE: Float = 15f
    val display: TextUnit = (BASE * 1.875f).sp // 28: the one big title of a landing page
    val title: TextUnit = (BASE * 1.5f).sp // 22.5: page title
    val section: TextUnit = (BASE * 1.125f).sp // 17: section heading
    val item: TextUnit = (BASE * 1.0625f).sp // 16: list item title
    val body: TextUnit = BASE.sp // 15: text
    val small: TextUnit = (BASE * 0.875f).sp // 13: notes, captions, field errors
    val tag: TextUnit = 12.sp // tab-bar labels (the web's 0.65rem tag is too small for a thumb UI)

    /** The wordmark: 1.5 times the base size, the same as the web `.brand` (1.5rem). */
    val wordmark: TextUnit = (BASE * 1.5f).sp
    /** The wordmark above the sign-in card: `calc(var(--fs-display) * 1.6)` of the web `AuthLayout`, 45sp. */
    val authWordmark: TextUnit = (BASE * 1.875f * 1.6f).sp
    const val WORDMARK_WEIGHT: Int = 800

    const val LABEL_WEIGHT: Int = 600
    const val STRONG_WEIGHT: Int = 700
    const val TITLE_WEIGHT: Int = 750
    val titleTracking: TextUnit = (-0.02f).em
    const val LINE_HEIGHT: Float = 1.5f // --lh
    const val HEADING_LINE_HEIGHT: Float = 1.2f // --lh-heading
}

private fun style(size: TextUnit, weight: Int, lineHeight: Float = KursbulType.LINE_HEIGHT, tracking: TextUnit = TextUnit.Unspecified) =
    TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight(weight),
        fontSize = size,
        lineHeight = size * lineHeight,
        letterSpacing = tracking,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

/** Material roles filled from the web scale. Every role is set, so no Material default font is left. */
internal val KursbulTypography = Typography(
    displayLarge = style(KursbulType.display, KursbulType.TITLE_WEIGHT, KursbulType.HEADING_LINE_HEIGHT, KursbulType.titleTracking),
    displayMedium = style(KursbulType.display, KursbulType.TITLE_WEIGHT, KursbulType.HEADING_LINE_HEIGHT, KursbulType.titleTracking),
    displaySmall = style(KursbulType.display, KursbulType.TITLE_WEIGHT, KursbulType.HEADING_LINE_HEIGHT, KursbulType.titleTracking),
    headlineLarge = style(KursbulType.title, KursbulType.TITLE_WEIGHT, KursbulType.HEADING_LINE_HEIGHT, KursbulType.titleTracking),
    headlineMedium = style(KursbulType.title, KursbulType.TITLE_WEIGHT, KursbulType.HEADING_LINE_HEIGHT, KursbulType.titleTracking),
    headlineSmall = style(KursbulType.section, KursbulType.STRONG_WEIGHT, KursbulType.HEADING_LINE_HEIGHT),
    titleLarge = style(KursbulType.section, KursbulType.STRONG_WEIGHT, KursbulType.HEADING_LINE_HEIGHT),
    titleMedium = style(KursbulType.item, KursbulType.LABEL_WEIGHT),
    titleSmall = style(KursbulType.body, KursbulType.LABEL_WEIGHT),
    bodyLarge = style(KursbulType.body, 400),
    bodyMedium = style(KursbulType.body, 400),
    bodySmall = style(KursbulType.small, 400),
    labelLarge = style(KursbulType.body, KursbulType.LABEL_WEIGHT),
    labelMedium = style(KursbulType.small, KursbulType.LABEL_WEIGHT),
    labelSmall = style(KursbulType.tag, KursbulType.LABEL_WEIGHT, KursbulType.HEADING_LINE_HEIGHT),
)
