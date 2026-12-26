package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.SubcomposeAsyncImage
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import java.util.Locale

/**
 * Up to two capital letters of a name ("Moda Spor Kulübü" -> "MS"), for the square shown where a kurum has no logo. As the web ProviderLogo:
 * only words that start with a letter count ("Demo · Çankaya ..." -> "DÇ", not "D·"), in Turkish capitals ("i" -> "İ").
 */
fun initialsOf(name: String, locale: Locale = Locale.forLanguageTag("tr-TR")): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it.first().isLetter() }.take(2).joinToString("") { it.first().toString() }.uppercase(locale)

/**
 * The kurum logo (the web `logo`): the picture when there is one, otherwise the initials in a 14 dp square tinted with the primary colour, or filled with the course type's [typeColor].
 * A file that does not load falls back to the initials too. The logo is decoration next to the kurum name, so it has no description of its own.
 */
@Composable
fun ProviderLogo(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, typeColor: Color? = null, ink: Color = KursbulTheme.colors.onType) {
    val colors = KursbulTheme.colors
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier.size(size).background(typeColor ?: colors.primarySoft.compositeOver(colors.surface)),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = initialsOf(name), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (typeColor != null) ink else colors.primaryText)
        }
    }
    Box(modifier = modifier.size(size).clip(KursbulShapes.logo).background(colors.sunk)) {
        if (url.isNullOrBlank()) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop, // fills the square; a wide or tall logo loses its edges, never shows empty sides (owner 2026-12-23)
                loading = { Box(Modifier.size(size).background(colors.sunk)) },
                error = { fallback() },
            )
        }
    }
}

/** The signed-in person's initials in a yellow circle (web Profil `.avatar`; there are no profile photos). */
@Composable
fun PersonAvatar(name: String, modifier: Modifier = Modifier, size: Dp = KursbulSpacing.logo) {
    val colors = KursbulTheme.colors
    Box(modifier = modifier.size(size).background(colors.typeMusic, KursbulShapes.pill), contentAlignment = Alignment.Center) {
        Text(text = initialsOf(name), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = colors.onType)
    }
}

/** A course photo at the picture's own proportions (width over height), with a description for screen readers. */
@Composable
fun CoursePhoto(url: String, description: String, width: Int, height: Int, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val ratio = if (width > 0 && height > 0) width.toFloat() / height else DEFAULT_RATIO
    SubcomposeAsyncImage(
        model = url,
        contentDescription = description,
        modifier = modifier.fillMaxWidth().aspectRatio(ratio).clip(KursbulShapes.card).background(colors.sunk),
        contentScale = ContentScale.Crop,
        loading = { Box(Modifier.background(colors.sunk)) },
        error = { Box(Modifier.background(colors.sunk)) },
    )
}

private const val DEFAULT_RATIO = 4f / 3f

/** The size of the logo on the kurum page header and in lists. */
val LogoSizeLarge: Dp = KursbulSpacing.s7 + KursbulSpacing.s6
