package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * An empty list or a page that is not there (web `EmptyState`): a title, one sentence and, optionally, one button, from the left edge.
 * [primary]: the main step of the page is a filled button. [centered]: Bildirimler and Kaydettiklerim, whose web pages centre it under an icon.
 */
@Composable
fun EmptyState(title: String, text: String?, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null, @androidx.annotation.DrawableRes actionIcon: Int? = null, primary: Boolean = false, centered: Boolean = false) {
    val colors = KursbulTheme.colors
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = if (centered) KursbulSpacing.s6 else KursbulSpacing.s2),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink, textAlign = align)
        if (!text.isNullOrBlank()) Text(text = text, style = MaterialTheme.typography.bodyLarge, color = colors.muted, textAlign = align)
        if (actionText != null && onAction != null) {
            val space = Modifier.padding(top = KursbulSpacing.s2)
            if (primary) PrimaryButton(text = actionText, onClick = onAction, modifier = space, icon = actionIcon) else SecondaryButton(text = actionText, onClick = onAction, modifier = space, icon = actionIcon)
        }
    }
}

/** A failed load: the error text and a "Tekrar dene" button. */
@Composable
fun ErrorState(title: String, detail: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(title = title, text = detail, modifier = modifier, actionText = stringResource(R.string.action_retry), onAction = onRetry)
}

/** A spinner in the middle, spoken as "Yükleniyor…". */
@Composable
fun LoadingBlock(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.action_loading)
    Box(modifier = modifier.fillMaxWidth().padding(KursbulSpacing.s6), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = KursbulTheme.colors.primary,
            trackColor = KursbulTheme.colors.field,
            strokeWidth = 3.dp,
            modifier = Modifier.size(28.dp).semantics { contentDescription = description },
        )
    }
}

/** The colour follows the meaning (web `.d3-theme .pill`): green good, yellow attention, coral a no, blue being read, sky sent, orange left, grey quiet. */
enum class PillKind { NEUTRAL, SUCCESS, WARNING, DANGER, INFO, SENT, LEFT }

/** A small filled status pill (the web `.d3-theme .pill`): dark text on the bright colours, no dot. */
@Composable
fun StatusPill(text: String, kind: PillKind, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.ExtraBold) {
    val colors = KursbulTheme.colors
    val (fill, ink) = when (kind) {
        PillKind.NEUTRAL -> colors.field to colors.muted
        PillKind.SUCCESS -> colors.typeSports to colors.onType
        PillKind.WARNING -> colors.typeMusic to colors.onType
        PillKind.DANGER -> colors.typeArt to colors.onType
        PillKind.INFO -> colors.primary to colors.onPrimary
        PillKind.SENT -> colors.typeEducation to colors.onType
        PillKind.LEFT -> colors.typeCrafts to colors.onType
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = weight),
        color = ink,
        modifier = modifier.background(fill, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
    )
}

/** The same pill in the Kurum paneli, with the lighter text of the quiet panel (web `.d3-quiet .pill`). */
@Composable
fun QuietPill(text: String, kind: PillKind, modifier: Modifier = Modifier) = StatusPill(text, kind, modifier, FontWeight.SemiBold)

/** A soft blue label (a course name, a branch, a day): the web's `--primary-soft` pill. */
@Composable
fun SoftPill(text: String, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = colors.primaryText,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier.background(colors.primarySoft, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
    )
}

/** "Mesaj gönder": the web's green contact button: the sports green with the dark text. */
@Composable
fun ContactButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @androidx.annotation.DrawableRes icon: Int? = R.drawable.ic_send) {
    val colors = KursbulTheme.colors
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = KursbulSpacing.target),
        shape = KursbulShapes.control,
        // Tighter sides than Material's 24dp so "Mesaj gönder" and its icon stay on one line beside Başvur (owner 2026-12-20)
        contentPadding = PaddingValues(horizontal = KursbulSpacing.s3),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.typeSports,
            contentColor = colors.onType,
        ),
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, modifier = Modifier.size(KursbulSpacing.icon))
            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = KursbulSpacing.s2))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}
