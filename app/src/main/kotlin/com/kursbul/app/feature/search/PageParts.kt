package com.kursbul.app.feature.search

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.kursbul.app.ui.components.Refreshable
import com.kursbul.app.ui.components.CourseTypesInOrder
import com.kursbul.app.ui.components.typeColor
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.kursbul.app.R
import com.kursbul.app.ui.components.Band
import com.kursbul.app.ui.components.BandChip
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.SectionCard
import com.kursbul.app.ui.components.pullUp
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** Pull to refresh of a loaded page, handed from [LoadedPage] to the page's [PageColumn]. */
data class PageRefresh(val refreshing: Boolean, val onRefresh: () -> Unit)

val LocalPageRefresh = androidx.compose.runtime.compositionLocalOf<PageRefresh?> { null }

/**
 * The frame of the public course and kurum pages: what the page loaded (a spinner, an error with a retry, a calm "not found", or the content).
 * The content draws its own band with the back chip; for the other states the frame draws a band with just the back chip. A guest page fills
 * the screen, so it keeps clear of the system bars itself (the band pads for the status bar).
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
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KursbulTheme.colors.bg)
            .then(if (fullScreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) else Modifier),
    ) {
        if (state is LoadState.Ready) {
            // The page's PageColumn picks the pull-to-refresh up from here
            CompositionLocalProvider(LocalPageRefresh provides onRefresh?.let { PageRefresh(refreshing, it) }) { content(state.value) }
        } else {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Band { BackChip(onBack) }
                D3Card(modifier = Modifier.pullUp(KursbulSpacing.overlap).padding(horizontal = KursbulSpacing.s4)) {
                    when (state) {
                        LoadState.Loading -> LoadingBlock()
                        LoadState.NotFound -> EmptyState(
                            title = stringResource(notFoundTitle),
                            text = stringResource(notFoundText),
                            actionText = stringResource(R.string.action_back),
                            onAction = onBack,
                        )
                        is LoadState.Failed -> ErrorState(title = stringResource(failedTitle), detail = state.error.text(), onRetry = onRetry)
                        is LoadState.Ready -> Unit
                    }
                }
            }
        }
    }
}

/** The back chip on a band: a glass pill with the arrow and "Geri". */
@Composable
fun BackChip(onBack: () -> Unit) {
    BandChip(text = stringResource(R.string.action_back), onClick = onBack, icon = R.drawable.ic_arrow_back)
}

/**
 * The band's top row of a course or kurum page: "Geri" at the left and, when [onReport] is given (a signed-in account), "Şikayet et" at
 * the right: the red flag with its word (owner 2026-12-20: a flag button, up top; the web `.btn.flag`, soft coral with coral text).
 */
@Composable
fun BackRow(onBack: () -> Unit, onReport: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BackChip(onBack)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        if (onReport != null) {
            val colors = KursbulTheme.colors
            BandChip(
                text = stringResource(R.string.report_action),
                onClick = onReport,
                icon = R.drawable.ic_flag,
                fill = colors.danger.copy(alpha = 0.22f),
                ink = colors.danger,
            )
        }
    }
}

/** Counts a page's sections so each one takes the next of the five type colours (owner 2026-12-20: one colour per section, like the web). */
class SectionCounter {
    private var n = 0
    fun next(): Int = n++
}

val LocalSectionCounter = compositionLocalOf<SectionCounter?> { null }

/** The scrolling column of a loaded page: its [band] first, then the page's cards rising over the band's foot. */
@Composable
fun PageColumn(
    band: @Composable ColumnScope.() -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    refreshing: Boolean = LocalPageRefresh.current?.refreshing ?: false,
    onRefresh: (() -> Unit)? = LocalPageRefresh.current?.onRefresh,
    content: @Composable () -> Unit,
) {
    val counter = remember { SectionCounter() }
    Refreshable(refreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
        Band(content = band)
        Column(
            modifier = Modifier
                .pullUp(KursbulSpacing.overlap)
                .padding(horizontal = KursbulSpacing.s4)
                .padding(bottom = KursbulSpacing.s6),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
        ) {
            CompositionLocalProvider(LocalSectionCounter provides counter) { content() }
        }
    }
    }
}

/** A titled block: a white card whose heading has a coloured bar in front of it (the web `.block`). */
@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    // The index is kept for the section's life, so a section that recomposes alone keeps its colour
    val counter = LocalSectionCounter.current
    val index = remember(counter) { counter?.next() }
    val colors = KursbulTheme.colors
    val accent = index?.let { colors.typeColor(CourseTypesInOrder[it % CourseTypesInOrder.size]) } ?: colors.primary
    SectionCard(title = title, accent = accent) { content() }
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
        // The label wraps when long; the value keeps its place at the right on the same row (owner 2026-12-23)
        Text(text = start, style = MaterialTheme.typography.titleSmall, color = colors.ink, modifier = Modifier.weight(1f).padding(end = KursbulSpacing.s3))
        Text(text = end, style = MaterialTheme.typography.bodyLarge, color = colors.ink, softWrap = false)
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
