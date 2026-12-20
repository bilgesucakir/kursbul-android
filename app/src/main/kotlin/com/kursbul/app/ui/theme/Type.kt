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
    listOf(400, 500, 600, 700, 750, 800, 900).map { weight ->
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
    val small: TextUnit = (BASE * 0.9667f).sp // 14.5: notes, captions, facts, pills, field errors (tokens.css --fs-small)
    val tag: TextUnit = (BASE * 0.85f).sp // 12.75: tab-bar labels, unread badge (tokens.css --fs-tag)

    /** The wordmark: 1.5 times the base size, the same as the web `.brand` (1.5rem). */
    val wordmark: TextUnit = (BASE * 1.5f).sp
    /** The wordmark above the sign-in card: `calc(var(--fs-display) * 1.6)` of the web `AuthLayout`, 45sp. */
    val authWordmark: TextUnit = (BASE * 1.875f * 1.6f).sp
    // ---- Design 3.0 (sizes in rem of the base) ----
    /** The wordmark on the band, 1.9rem on phones (`--d3-brand-phone`). */
    val bandBrand: TextUnit = (BASE * 1.9f).sp
    /** The big wordmark above the sign-in card, 3.25rem on phones (`--d3-brand-auth-phone`). */
    val bandAuthBrand: TextUnit = (BASE * 3.25f).sp
    /** The page title on the band (`--d3-fs-h1-phone`, 2.1rem), letter-spacing -0.04em (`--d3-ls-h1`). */
    val bandTitle: TextUnit = (BASE * 2.1f).sp
    val bandTitleTracking: TextUnit = (-0.04f).em
    /** The sentence under a band title (`--d3-fs-lead`, 1.15rem). */
    val lead: TextUnit = (BASE * 1.15f).sp
    /** A section heading in a card (`--d3-fs-h2`, 1.5rem). */
    val cardTitle: TextUnit = (BASE * 1.2f).sp
    /** The course name on a result row (`--d3-fs-row`, 1.2rem) and its price (`--d3-fs-price`, 1.25rem). */
    val row: TextUnit = (BASE * 1.2f).sp
    val price: TextUnit = (BASE * 1.15f).sp
    const val WORDMARK_WEIGHT: Int = 800

    /** The heaviest weight: band titles and the wordmark on the band (web 900). */
    const val BLACK_WEIGHT: Int = 900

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
