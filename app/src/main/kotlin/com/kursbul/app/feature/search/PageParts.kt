package com.kursbul.app.feature.search

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.IconCircle
import com.kursbul.app.ui.components.Refreshable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.kursbul.app.ui.theme.KursbulShapes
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
                            primary = true,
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
 * The band's top row of a course or kurum page: "Geri" at the left, the share button at the right and, when [onReport] is given (a signed-in account), "Şikayet et" at
 * the right: the red flag with its word (owner 2026-12-20: a flag button, up top; the web `.btn.flag`, soft coral with coral text).
 */
@Composable
fun BackRow(onBack: () -> Unit, onShare: () -> Unit, onReport: (() -> Unit)? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        BackChip(onBack)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        val colors = KursbulTheme.colors
        IconButton(onClick = onShare, modifier = Modifier.size(KursbulSpacing.target).background(colors.glass, KursbulShapes.pill)) {
            Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.share_action), tint = colors.onBand, modifier = Modifier.size(20.dp))
        }
        if (onReport != null) {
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

/** The scrolling column of a loaded page: its [band] first, then the page's cards rising over the band's foot. */
@Composable
fun PageColumn(
    band: @Composable ColumnScope.() -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    refreshing: Boolean = LocalPageRefresh.current?.refreshing ?: false,
    onRefresh: (() -> Unit)? = LocalPageRefresh.current?.onRefresh,
    content: @Composable () -> Unit,
) {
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
            content()
        }
    }
    }
}

/** A titled block: a white card whose heading has a bar in [accent] in front of it. Each section keeps one colour on every course and kurum, as on the web. */
@Composable
fun Section(title: String, accent: Color, content: @Composable () -> Unit) {
    SectionCard(title = title, accent = accent) { content() }
}

/** A small heading inside a section (web `.sub`): Program, Ücret, Ekipman in one card. */
@Composable
fun SubHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = KursbulTheme.colors.ink,
        modifier = modifier.semantics { heading() },
    )
}

/** A fact as its own quiet tile (web `.info`): the label small, the value under it. A blank value draws nothing. */
@Composable
fun FactTile(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    FieldBlock { FactRow(label, value) }
}

/** A day pill and its hours (web `.day` + `.time`). */
@Composable
fun DayRow(day: String, time: String, muted: Boolean = false) {
    val colors = KursbulTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        Text(
            text = day,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.primaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 116.dp).background(colors.primarySoft, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
        )
        Text(text = time, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = if (muted) colors.muted else colors.ink)
    }
}

/** A tappable contact (web `.tap`): a grey pill with a blue icon circle and the phone, the address or the account name. [description] is read out. */
@Composable
fun TapRow(@DrawableRes icon: Int, text: String, description: String, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = KursbulSpacing.target)
            .clip(KursbulShapes.pill)
            .background(colors.field)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(start = 6.dp, top = KursbulSpacing.s1, bottom = KursbulSpacing.s1, end = KursbulSpacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        IconCircle(icon, fill = colors.primary, ink = colors.onPrimary, size = 34.dp)
        Text(text = text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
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

/** A Turkish phone as the API stores it ("+905321234567") in the usual groups "+90 532 123 45 67" (web formatPhone); anything else as it is. */
fun formatPhone(phone: String): String {
    val m = Regex("^\\+90(\\d{3})(\\d{3})(\\d{2})(\\d{2})$").matchEntire(phone.trim()) ?: return phone
    val (a, b, c, d) = m.destructured
    return "+90 $a $b $c $d"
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
