package com.kursbul.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.kursbul.app.R
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SurfaceBox
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * The frame of the public course and kurum pages: a back arrow on top, then what the page loaded (a spinner, an error with a retry, a calm
 * "not found", or the content). A guest page fills the screen, so it keeps clear of the system bars itself.
 */
@Composable
fun <T> LoadedPage(
    state: LoadState<T>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    fullScreen: Boolean,
    notFoundTitle: Int,
    notFoundText: Int,
    failedTitle: Int,
    content: @Composable (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KursbulTheme.colors.bg)
            .then(if (fullScreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = KursbulSpacing.s2, top = KursbulSpacing.s1)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.action_back),
                tint = KursbulTheme.colors.ink,
            )
        }
        when (state) {
            LoadState.Loading -> LoadingBlock()
            LoadState.NotFound -> EmptyState(
                title = stringResource(notFoundTitle),
                text = stringResource(notFoundText),
                actionText = stringResource(R.string.action_back),
                onAction = onBack,
            )
            is LoadState.Failed -> ErrorState(title = stringResource(failedTitle), detail = state.error.text(), onRetry = onRetry)
            is LoadState.Ready -> content(state.value)
        }
    }
}

/** The scrolling column of a loaded page. */
@Composable
fun PageColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KursbulSpacing.s4)
            .padding(bottom = KursbulSpacing.s6),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
    ) {
        content()
    }
}

/** A titled block: the title sits above the white box, never inside it (the web `.block`). */
@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = KursbulTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        SurfaceBox {
            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) { content() }
        }
    }
}

/** A label with its value under it (the web `.fact`). A blank value draws nothing. */
@Composable
fun FactRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    val colors = KursbulTheme.colors
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.muted)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
    }
}

/** A label and a tappable blue value (phone, email, website). */
@Composable
fun LinkFactRow(label: String, value: String, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.muted)
        InlineLink(text = value, onClick = onClick)
    }
}

/**
 * A blue link-looking text that starts exactly where the text above it starts (no button padding, unlike QuietButton),
 * with the full touch height. Used for phone, email, website and the kurum name on a course page.
 */
@Composable
fun InlineLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = KursbulTheme.colors.primaryText,
        modifier = modifier
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .clickable(role = Role.Button, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** A Turkish phone as the API stores it ("+905321234567") in the usual groups "+90 532 123 45 67" (web formatPhone); anything else as it is. */
fun formatPhone(phone: String): String {
    val m = Regex("^\\+90(\\d{3})(\\d{3})(\\d{2})(\\d{2})$").matchEntire(phone.trim()) ?: return phone
    val (a, b, c, d) = m.destructured
    return "+90 $a $b $c $d"
}

/** Two texts on one line, the left one strong: "Pazartesi" and "17:30–19:00". */
@Composable
fun PairRow(start: String, end: String) {
    val colors = KursbulTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = start, style = MaterialTheme.typography.titleSmall, color = colors.ink)
        Text(text = end, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
    }
}

/** Body text the kurum wrote, shown as plain text (line breaks kept, never markup). */
@Composable
fun BodyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink)
}

@Composable
fun MutedText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
}
