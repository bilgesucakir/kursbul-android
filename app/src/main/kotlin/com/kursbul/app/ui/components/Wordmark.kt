package com.kursbul.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.kursbul.app.R
import com.kursbul.app.ui.theme.FigtreeFamily
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType

/**
 * The logo for now: "kurs" in the ink colour and "bul" in the primary blue (both themes), Figtree 800,
 * letter-spacing -0.03em (the web `.brand`). 1.5 times the base size by default; the sign-in screens pass a bigger [size].
 */
@Composable
fun KursbulWordmark(modifier: Modifier = Modifier, size: TextUnit = KursbulType.wordmark) {
    val colors = KursbulTheme.colors
    val description = stringResource(R.string.wordmark)
    val style = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight(KursbulType.WORDMARK_WEIGHT),
        fontSize = size,
        letterSpacing = (-0.03f).em,
    )
    // One spoken word, "kursbul": the two coloured halves are not read separately.
    // One Text with two colours, so the letters keep their normal spacing and kerning across "kurs|bul".
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.ink)) { append("kurs") }
            withStyle(SpanStyle(color = colors.primary)) { append("bul") }
        },
        style = style,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    )
}
