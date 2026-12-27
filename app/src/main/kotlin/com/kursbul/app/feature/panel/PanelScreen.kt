package com.kursbul.app.feature.panel

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.kursbul.app.ui.theme.KursbulShapes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.create.CreateProviderForm
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.EmptyState
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.components.SurfaceBox
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Membership
import com.kursbul.core.model.ProviderSummary
import com.kursbul.core.panel.OverviewLine
import com.kursbul.core.panel.OverviewTarget
import com.kursbul.core.panel.PanelFeature
import com.kursbul.core.panel.PlanAccess
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The panel pages, in the order of the web panel menu; [feature] hides the page when the plan does not have it. */
enum class PanelPage(
    @StringRes val label: Int,
    @StringRes val text: Int,
    val feature: PanelFeature? = null,
    /** The web menu icon and tone (PanelLayout); the Kurum pages have none there either. */
    @androidx.annotation.DrawableRes val icon: Int? = null,
    val tone: PanelTone? = null,
) {
    COURSES(R.string.panel_courses, R.string.panel_row_courses, icon = R.drawable.ic_list, tone = PanelTone.MUSIC),
    STUDENTS(R.string.panel_students, R.string.panel_row_students, PanelFeature.STUDENT_MANAGEMENT, R.drawable.ic_user, PanelTone.SPORTS),
    DUES(R.string.panel_dues, R.string.panel_row_dues, PanelFeature.DUES, R.drawable.ic_tag, PanelTone.ART),
    EQUIPMENT(R.string.panel_equipment, R.string.panel_row_equipment, PanelFeature.EQUIPMENT, R.drawable.ic_bookmark, PanelTone.CRAFTS),
    APPLICATIONS(R.string.panel_applications, R.string.panel_row_applications, icon = R.drawable.ic_apply, tone = PanelTone.EDUCATION),
    MESSAGES(R.string.panel_messages, R.string.panel_row_messages, icon = R.drawable.ic_send, tone = PanelTone.SPORTS),
    STATS(R.string.panel_stats, R.string.panel_row_stats, icon = R.drawable.ic_info, tone = PanelTone.MUSIC),
    MEMBERSHIP(R.string.panel_membership, R.string.panel_row_membership, icon = R.drawable.ic_check, tone = PanelTone.CRAFTS),

    // Kurum section (web "Kurum" sub-menu)
    INFO(R.string.panel_provider_info, R.string.panel_row_info),
    LOCATIONS(R.string.panel_locations, R.string.panel_row_locations),
    TEAM(R.string.panel_team, R.string.panel_row_team),
    SETTINGS(R.string.panel_settings, R.string.panel_row_settings),

    /** Last in the menu, on its own (web HelpView). */
    HELP(R.string.panel_help, R.string.phelp_lead, icon = R.drawable.ic_info, tone = PanelTone.EDUCATION),
    ;

    /** Shown for this membership and role (Başlangıç: no Öğrenciler, Aidat, Malzeme, Ekip; unknown: everything; Ayarlar not for staff, as on the web). */
    fun shownFor(m: Membership?, role: String? = null): Boolean = when {
        this == SETTINGS && role == "STAFF" -> false
        this == TEAM -> !PlanAccess.hidesTeam(m)
        feature != null -> !PlanAccess.hides(m, feature)
        else -> true
    }

    companion object {
        val MAIN: List<PanelPage> = listOf(COURSES, STUDENTS, DUES, EQUIPMENT, APPLICATIONS, MESSAGES, STATS, MEMBERSHIP)
        val PROVIDER: List<PanelPage> = listOf(INFO, LOCATIONS, TEAM, SETTINGS)
    }
}

/**
 * Kurum paneli (tab root, Android 5a): the kurum with its plan, Genel bakış (what is waiting) and the panel pages, Başlangıç
 * without the Pro pages (web PanelLayout menu and planAccess). Quiet Design 3.0, as the web panel.
 */
@Composable
fun PanelScreen(onOpen: (PanelPage) -> Unit, onOpenCourse: (String) -> Unit, onOpenTryouts: () -> Unit) {
    val panel = LocalAppContainer.current.panel
    val state by panel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state is PanelState.Ready) {
        if (state is PanelState.Ready && panel.pendingWelcome != null) onOpen(PanelPage.INFO)
    }
    when (val s = state) {
        PanelState.Idle, PanelState.Loading -> PageFrame(header = { BandTitle(stringResource(R.string.tab_panel)) }, quiet = true) { LoadingBlock() }
        PanelState.NoProvider -> PageFrame(header = { BandTitle(stringResource(R.string.tab_panel)) }, quiet = true) {
            CreateProviderForm()
        }
        is PanelState.Failed -> PageFrame(header = { BandTitle(stringResource(R.string.tab_panel)) }, quiet = true) {
            SurfaceBox {
                ErrorState(
                    title = stringResource(R.string.panel_load_error),
                    detail = s.error.message.orEmpty(),
                    onRetry = panel::reload,
                )
            }
        }
        is PanelState.Ready -> PanelHome(s.provider, s.membership, onOpen, onLine = { line ->
            when (line) {
                is OverviewLine.DraftOne -> onOpenCourse(line.courseId)
                is OverviewLine.NotAcceptingOne -> onOpenCourse(line.courseId)
                is OverviewLine.Tryouts -> onOpenTryouts()
                else -> onOpen(line.target.page)
            }
        }, onReload = panel::reload)
    }
}

@Composable
private fun PanelHome(provider: ProviderSummary, membership: Membership?, onOpen: (PanelPage) -> Unit, onLine: (OverviewLine) -> Unit, onReload: () -> Unit) {
    val vm = appViewModel(key = "panel-home-${provider.id}") { c, _ -> PanelHomeViewModel(provider.id, c.providers) }
    val sources by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    PageFrame(
        header = { BandTitle(stringResource(R.string.tab_panel)) },
        quiet = true,
        refreshing = refreshing,
        onRefresh = {
            vm.refresh()
            onReload()
        },
    ) {
        val canSeeMembership = PanelPage.MEMBERSHIP.shownFor(membership, provider.myRole)
        ProviderCard(provider, membership, onMembership = if (canSeeMembership) ({ onOpen(PanelPage.MEMBERSHIP) }) else null)
        Overview(sources, onLine)
        val fresh = sources.flatMap { it.lines.orEmpty() }.filterIsInstance<OverviewLine.NewApplications>().firstOrNull()?.count
        PanelGroupCard(title = stringResource(R.string.panel_pages), tone = PanelTone.EDUCATION) {
            PanelPage.MAIN.filter { it.shownFor(membership, provider.myRole) }.forEach { page ->
                PanelMenuRow(stringResource(page.label), stringResource(page.text), page.icon, page.tone, count = fresh?.takeIf { page == PanelPage.APPLICATIONS }?.toString(), onClick = { onOpen(page) })
            }
        }
        // web: the Kurum section has the flag icon in the crafts tone, its pages no icon of their own
        PanelGroupCard(title = stringResource(R.string.panel_provider), tone = PanelTone.CRAFTS) {
            PanelPage.PROVIDER.filter { it.shownFor(membership, provider.myRole) }.forEach { page ->
                PanelMenuRow(stringResource(page.label), stringResource(page.text), null, null, onClick = { onOpen(page) })
            }
        }
        PanelPage.HELP.let { page ->
            PanelGroupCard(title = stringResource(page.label), tone = PanelTone.EDUCATION) { PanelMenuRow(stringResource(R.string.phelp_guides), stringResource(page.text), null, null, onClick = { onOpen(page) }) }
        }
    }
}

/** The kurum: logo, name, the person's role and the plan. */
@Composable
private fun ProviderCard(provider: ProviderSummary, membership: Membership?, onMembership: (() -> Unit)?) {
    val colors = KursbulTheme.colors
    SurfaceBox {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            ProviderLogo(url = provider.logo?.urls?.small, name = provider.name, size = KursbulSpacing.logo)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                Text(text = provider.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
                val role = when (provider.myRole) {
                    "OWNER" -> stringResource(R.string.panel_role_owner)
                    "STAFF" -> stringResource(R.string.panel_role_staff)
                    else -> null
                }
                role?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.muted) }
                when (membership?.planCode) {
                    "STARTER" -> PlanBadge(stringResource(R.string.panel_plan_badge_starter), pro = false, onClick = onMembership)
                    "PRO" -> PlanBadge(stringResource(R.string.panel_plan_badge_pro), pro = true, onClick = onMembership)
                    else -> Unit
                }
            }
        }
    }
}

/**
 * The Üyelik plan, set apart from the status pills: squarer corners, no dot, the membership tick and
 * the word "plan"; it opens Üyelik for those who may see it. Pro is blue, Başlangıç quiet.
 */
@Composable
private fun PlanBadge(text: String, pro: Boolean, onClick: (() -> Unit)?) {
    val colors = KursbulTheme.colors
    val ink = if (pro) colors.primaryText else colors.muted
    val soft = if (pro) colors.primarySoft else colors.neutralSoft
    Row(
        modifier = Modifier
            .clip(KursbulShapes.quiet)
            .background(soft.compositeOver(colors.surface))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = stringResource(R.string.panel_membership), onClick = onClick) else Modifier)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Icon(painter = painterResource(R.drawable.ic_check), contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ink)
    }
}

/** Genel bakış: a card per group that has a line (web OverviewView); "Bekleyen bir şey yok." when nothing is waiting. */
@Composable
private fun Overview(sources: List<OverviewSource>, onLine: (OverviewLine) -> Unit) {
    val loading = sources.isEmpty() || sources.any { it.lines == null }
    val shown = OverviewGroup.entries.mapNotNull { group ->
        val mine = sources.filter { it.group == group }
        val lines = mine.flatMap { it.lines.orEmpty() }
        val failed = mine.any { it.failed }
        if (lines.isEmpty() && !failed) null else Triple(group, lines, failed)
    }
    if (shown.isEmpty()) {
        PanelGroupCard(title = stringResource(R.string.panel_overview), tone = PanelTone.EDUCATION) {
            if (loading) {
                LoadingBlock()
            } else {
                Text(text = stringResource(R.string.panel_home_nothing), style = MaterialTheme.typography.titleMedium, color = KursbulTheme.colors.ink)
                Text(text = stringResource(R.string.panel_home_nothing_hint), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            }
        }
        return
    }
    for ((group, lines, failed) in shown) {
        PanelGroupCard(title = stringResource(group.title), tone = group.tone, count = lines.size) {
            lines.forEach { line -> OverviewRow(line, onLine) }
            if (failed) Text(text = stringResource(R.string.panel_home_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
        }
    }
}

/** The web group colours (OverviewView .g-waiting / .g-courses / .g-provider). */
private val OverviewGroup.tone: PanelTone
    get() = when (this) {
        OverviewGroup.WAITING -> PanelTone.MUSIC
        OverviewGroup.COURSES -> PanelTone.EDUCATION
        OverviewGroup.PROVIDER -> PanelTone.CRAFTS
    }

private val OverviewGroup.title: Int
    @StringRes get() = when (this) {
        OverviewGroup.WAITING -> R.string.panel_home_waiting
        OverviewGroup.COURSES -> R.string.panel_home_courses
        OverviewGroup.PROVIDER -> R.string.panel_home_provider
    }

@Composable
private fun OverviewRow(line: OverviewLine, onLine: (OverviewLine) -> Unit) {
    val (text, action) = overviewTexts(line)
    // web: the text at the left, the soft button at the right of the same row; a long text wraps, the button stays
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = KursbulSpacing.s1), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.ink, modifier = Modifier.weight(1f))
        SecondaryButton(text = action, onClick = { onLine(line) }, fill = false)
    }
}

/** The page of a line's button; a single course and the seçme line go further (see [PanelScreen]). */
private val OverviewTarget.page: PanelPage
    get() = when (this) {
        OverviewTarget.APPLICATIONS, OverviewTarget.TRYOUTS -> PanelPage.APPLICATIONS
        OverviewTarget.MESSAGES -> PanelPage.MESSAGES
        OverviewTarget.COURSES, OverviewTarget.COURSE -> PanelPage.COURSES
        OverviewTarget.LOCATIONS -> PanelPage.LOCATIONS
        OverviewTarget.MEMBERSHIP -> PanelPage.MEMBERSHIP
    }

@Composable
private fun overviewTexts(line: OverviewLine): Pair<String, String> {
    val locale = LocalConfiguration.current.locales[0]
    fun date(at: Instant): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(at.atZone(ZoneId.of("Europe/Istanbul")))
    return when (line) {
        is OverviewLine.NewApplications -> stringResource(R.string.panel_home_new, line.count.toString()) to stringResource(R.string.panel_home_to_applications)
        is OverviewLine.Tryouts -> stringResource(R.string.panel_home_tryouts, line.count.toString()) to stringResource(R.string.panel_home_to_applications)
        is OverviewLine.UnreadThreads -> stringResource(R.string.panel_home_unread, if (line.more) "${line.count}+" else line.count.toString()) to stringResource(R.string.panel_home_to_messages)
        is OverviewLine.DraftOne -> stringResource(R.string.panel_home_draft_one, line.name) to stringResource(R.string.panel_home_finish)
        is OverviewLine.DraftMany -> pluralStringResource(R.plurals.panel_home_draft_many, line.count, line.count) to stringResource(R.string.panel_home_to_courses)
        is OverviewLine.NotAcceptingOne -> stringResource(R.string.panel_home_closed_one, line.name) to stringResource(R.string.panel_home_open)
        is OverviewLine.NotAcceptingMany -> pluralStringResource(R.plurals.panel_home_closed_many, line.count, line.count) to stringResource(R.string.panel_home_to_courses)
        is OverviewLine.NoPinOne -> stringResource(R.string.panel_home_pin_one, line.name) to stringResource(R.string.panel_home_fix)
        is OverviewLine.NoPinMany -> pluralStringResource(R.plurals.panel_home_pin_many, line.count, line.count) to stringResource(R.string.panel_home_to_locations)
        is OverviewLine.FreeEnds -> stringResource(R.string.panel_home_free_ends, date(line.at)) to stringResource(R.string.panel_home_to_membership)
        is OverviewLine.EndsSoon -> stringResource(R.string.panel_home_ends_soon, date(line.at)) to stringResource(R.string.panel_home_to_membership)
        OverviewLine.Grace -> stringResource(R.string.panel_home_grace) to stringResource(R.string.panel_home_to_membership)
        OverviewLine.NoMembership -> stringResource(R.string.panel_home_no_membership) to stringResource(R.string.panel_home_to_membership)
    }
}

/** A panel page that is not on Android yet: its name, back, and where to use it meanwhile. */
@Composable
fun PanelSoonPage(page: PanelPage, onBack: () -> Unit) {
    PageFrame(header = { BackTitleRow(stringResource(page.label), onBack) }, quiet = true) {
        SurfaceBox {
            Text(text = stringResource(R.string.panel_soon), style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
        }
    }
}
