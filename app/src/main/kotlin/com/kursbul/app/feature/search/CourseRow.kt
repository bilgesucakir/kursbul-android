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
import com.kursbul.app.ui.components.StatusPill
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.CourseCard

/**
 * One course as a card on its own surface (the web `CourseRow`): the branch, the name, the kurum, then small facts with icons (place,
 * ages and format, days and times), a status pill at the bottom left, the price at the bottom right and the heart at the top right.
 * [onHeart] is null when the heart is not shown (a signed-in person, until saving is built). No photo: courses have none.
 */
@Composable
fun CourseRow(card: CourseCard, onOpen: () -> Unit, onHeart: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val locale = currentLocale()
    val branch = branchText(card, locale)
    val place = placeText(card, resources)
    val people = peopleLine(card, resources)
    val time = scheduleLine(card, resources)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(KursbulShapes.card)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(KursbulSpacing.s4),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                if (branch.isNotEmpty()) {
                    Text(
                        text = branch,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primaryText,
                    )
                }
                Text(text = card.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                Text(text = card.provider.name, style = MaterialTheme.typography.bodyLarge, color = colors.muted)
                Column(modifier = Modifier.padding(top = KursbulSpacing.s1), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                    Fact(R.drawable.ic_pin, place)
                    Fact(R.drawable.ic_user, people)
                    Fact(R.drawable.ic_clock, time)
                }
            }
            if (onHeart != null) HeartButton(onClick = onHeart)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(modifier = Modifier.weight(1f)) {
                when {
                    !card.acceptingApplications -> StatusPill(stringResource(R.string.course_not_accepting), PillKind.NEUTRAL)
                    card.badges.freeTrial -> StatusPill(stringResource(R.string.course_free_trial), PillKind.SUCCESS)
                }
            }
            PriceBlock(card = card, textAlign = TextAlign.End)
        }
    }
}

/** The heart (Kaydet): outline only for now; a signed-out person's tap asks to sign in. */
@Composable
fun HeartButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(KursbulSpacing.target + 4.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_heart),
            contentDescription = stringResource(R.string.course_save),
            tint = KursbulTheme.colors.faint,
        )
    }
}

@Composable
private fun Fact(icon: Int, text: String) {
    if (text.isEmpty()) return
    val colors = KursbulTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Icon(painter = painterResource(icon), contentDescription = null, tint = colors.faint, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The price of a card: "Ücretsiz", "₺1.800/ay" (the real price struck through when a discount is on), or the "ask the kurum" sentence. */
@Composable
fun PriceBlock(card: CourseCard, textAlign: TextAlign, nowStyle: TextStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) {
    val colors = KursbulTheme.colors
    val line = PriceFormat.line(card, currentLocale(), priceUnits())
    Column(horizontalAlignment = if (textAlign == TextAlign.End) Alignment.End else Alignment.Start) {
        when (line) {
            PriceLine.Free -> Text(stringResource(R.string.price_free), style = nowStyle, color = colors.ink, textAlign = textAlign)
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
