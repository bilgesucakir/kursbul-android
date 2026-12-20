package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** A calm centred message: a title, one sentence and, optionally, one soft button (empty list, page not found). */
@Composable
fun EmptyState(title: String, text: String?, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null, @androidx.annotation.DrawableRes actionIcon: Int? = null) {
    val colors = KursbulTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s6),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = colors.ink, textAlign = TextAlign.Center)
        if (text != null) Text(text = text, style = MaterialTheme.typography.bodyLarge, color = colors.muted, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) SecondaryButton(text = actionText, onClick = onAction, modifier = Modifier.padding(top = KursbulSpacing.s2), icon = actionIcon)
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

/** The colour follows the meaning (web `StatusText`): grey = waiting, green = good, amber = needs the person's attention, red = a negative end. */
enum class PillKind { NEUTRAL, SUCCESS, WARNING, DANGER }

/** A small status pill with a dot (the web `.pill`): grey "Başvuru almıyor", green "Ücretsiz deneme". */
@Composable
fun StatusPill(text: String, kind: PillKind, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    val (soft, ink) = when (kind) {
        PillKind.NEUTRAL -> colors.neutralSoft to colors.muted
        PillKind.SUCCESS -> colors.successSoft to colors.success
        PillKind.WARNING -> colors.warningSoft to colors.warning
        PillKind.DANGER -> colors.errorSoft to colors.error
    }
    Row(
        modifier = modifier
            .background(soft.compositeOver(colors.surface), KursbulShapes.pill)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        Box(Modifier.size(6.dp).background(ink, KursbulShapes.pill))
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = ink)
    }
}

/** "Mesaj gönder": the web's soft green contact button (a named exception of the design, DESIGN.md 5). */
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
            containerColor = colors.successSoft.compositeOver(colors.surface),
            contentColor = colors.success,
        ),
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, modifier = Modifier.size(KursbulSpacing.icon))
            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = KursbulSpacing.s2))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}
