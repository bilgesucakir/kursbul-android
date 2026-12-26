package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.typeColor
import androidx.compose.ui.graphics.compositeOver
import com.kursbul.app.ui.theme.KursbulType
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseCard

/**
 * One course as a card (the web `CourseRowD3`): a square in the course type's colour with the kurum's initials (the search answer carries no
 * logo), the branch as a small pill, the name, the kurum, small facts (place, ages and format, days and times), a status pill, then
 * the price and the heart on the right. Colour is never the only signal: the branch and the kurum are written out.
 * [onHeart] is null when the heart is not shown. [inCard]: the row sits inside a white card (the kurum page), so it has no sides of its own.
 */
@Composable
fun CourseRow(card: CourseCard, onOpen: () -> Unit, onHeart: (() -> Unit)?, modifier: Modifier = Modifier, saved: Boolean = false, inCard: Boolean = false) {
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val locale = currentLocale()
    val branch = branchText(card, locale)
    val place = placeText(card, resources)
    val people = peopleLine(card, resources)
    val time = scheduleLine(card, resources)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(KursbulShapes.card)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = if (inCard) 0.dp else KursbulSpacing.s4, vertical = if (inCard) KursbulSpacing.s2 else KursbulSpacing.s4),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        verticalAlignment = Alignment.Top,
    ) {
        ProviderLogo(url = null, name = card.provider.name, size = KursbulSpacing.logo, typeColor = colors.typeColor(card.type))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            if (branch.isNotEmpty()) {
                Text(
                    text = branch,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryText,
                    modifier = Modifier.background(colors.primarySoft.compositeOver(colors.surface), KursbulShapes.pill)
                        .padding(horizontal = KursbulSpacing.s3, vertical = 2.dp),
                )
            }
            Text(
                text = card.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = KursbulType.row, fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            Text(text = card.provider.name, style = MaterialTheme.typography.bodyLarge, color = colors.muted)
            Column(modifier = Modifier.padding(top = KursbulSpacing.s1), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Fact(place)
                Fact(people)
                Fact(time, strong = true)
            }
            when {
                !card.acceptingApplications -> StatusPill(stringResource(R.string.course_not_accepting), PillKind.NEUTRAL, Modifier.padding(top = KursbulSpacing.s1))
                card.badges.freeTrial -> StatusPill(stringResource(R.string.course_free_trial), PillKind.SUCCESS, Modifier.padding(top = KursbulSpacing.s1))
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            if (onHeart != null) HeartButton(onClick = onHeart, saved = saved)
            PriceBlock(card = card, textAlign = TextAlign.End)
        }
    }
}

/** The heart beside a course's name on the band (web `.heart-slot`): a glass circle; white with the saved coral once saved. */
@Composable
fun BandHeart(onClick: () -> Unit, saved: Boolean = false) {
    val colors = KursbulTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(KursbulSpacing.fieldBox).background(if (saved) colors.onBand else colors.glassStrong, KursbulShapes.pill),
    ) {
        Icon(
            painter = painterResource(if (saved) R.drawable.ic_heart_filled else R.drawable.ic_heart),
            contentDescription = stringResource(if (saved) R.string.course_unsave else R.string.course_save),
            tint = if (saved) colors.saved else colors.onBand,
        )
    }
}

/** The heart (Kaydet): the saved coral when saved, a quiet outline otherwise; a signed-out person's tap asks to sign in. */
@Composable
fun HeartButton(onClick: () -> Unit, modifier: Modifier = Modifier, saved: Boolean = false) {
    IconButton(onClick = onClick, modifier = modifier.size(KursbulSpacing.target + 4.dp)) {
        Icon(
            painter = painterResource(if (saved) R.drawable.ic_heart_filled else R.drawable.ic_heart),
            contentDescription = stringResource(if (saved) R.string.course_unsave else R.string.course_save),
            tint = if (saved) KursbulTheme.colors.saved else KursbulTheme.colors.faint,
        )
    }
}


@Composable
private fun Fact(text: String, strong: Boolean = false) {
    if (text.isEmpty()) return
    val colors = KursbulTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (strong) colors.ink else colors.muted,
        maxLines = if (strong) 2 else 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The price of a card: "Ücretsiz", "₺1.800/ay" (the real price struck through when a discount is on), or the "ask the kurum" sentence. */
@Composable
fun PriceBlock(card: CourseCard, textAlign: TextAlign, nowStyle: TextStyle = MaterialTheme.typography.titleMedium.copy(fontSize = KursbulType.price, fontWeight = FontWeight.ExtraBold)) {
    val colors = KursbulTheme.colors
    val line = PriceFormat.line(card, currentLocale(), priceUnits())
    Column(horizontalAlignment = if (textAlign == TextAlign.End) Alignment.End else Alignment.Start) {
        when (line) {
            PriceLine.Free -> StatusPill(stringResource(R.string.price_free), PillKind.SUCCESS)
            PriceLine.Unknown -> Text(stringResource(R.string.price_unknown), style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = textAlign)
            is PriceLine.Amount -> {
                line.old?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                        color = colors.faint,
                        textAlign = textAlign,
                    )
                }
                Text(text = line.now, style = nowStyle, color = colors.ink, textAlign = textAlign)
            }
        }
    }
}
