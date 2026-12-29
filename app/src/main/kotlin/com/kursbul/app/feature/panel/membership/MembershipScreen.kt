package com.kursbul.app.feature.panel.membership

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.feature.panel.toPanelErrorText
import com.kursbul.app.feature.profile.BackTitleRow
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.components.ErrorState
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.PageFrame
import com.kursbul.app.ui.components.text
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.Providers
import com.kursbul.core.model.Entitlement
import com.kursbul.core.model.Membership
import com.kursbul.core.panel.PlanAccess
import com.kursbul.core.panel.PlanFeatures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class MembershipPageState(val loading: Boolean = true, val failed: Boolean = false, val loadError: ErrorText? = null, val membership: Membership? = null)

/** Kurum › Üyelik (web MembershipView). It loads the plan fresh; [onLoaded] lets the panel follow a plan changed elsewhere. */
class MembershipViewModel(private val providerId: String, private val providers: Providers, private val onLoaded: (Membership) -> Unit) : ViewModel() {
    private val _state = MutableStateFlow(MembershipPageState())
    val state: StateFlow<MembershipPageState> = _state.asStateFlow()

    private var quiet: Job? = null

    init { load() }

    /** Back from Google Play, another app or another device: the plan is read again, and the page stays as it is meanwhile. */
    fun onResumed() {
        if (_state.value.loading) return
        if (_state.value.membership == null) return load()
        quiet?.cancel()
        quiet = viewModelScope.launch {
            try {
                show(providers.membership(providerId))
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                // The plan on the page stays; buying asks the API again anyway.
            }
        }
    }

    /** What a purchase or the check before it answered; an older answer on its way never replaces it. */
    fun answered(m: Membership) {
        quiet?.cancel()
        show(m)
    }

    private fun show(m: Membership) {
        _state.update { it.copy(loading = false, failed = false, membership = m) }
        onLoaded(m)
    }

    fun load() {
        _state.update { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            try {
                val m = providers.membership(providerId)
                _state.update { it.copy(loading = false, membership = m) }
                onLoaded(m)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true, loadError = e.toPanelErrorText()) }
            }
        }
    }
}

/** The plan, its limits, the plan comparison (as the web) and buying it with Google Play, which only an owner can ([isOwner]). */
@Composable
fun MembershipScreen(providerId: String, isOwner: Boolean, onLoaded: (Membership) -> Unit, onBack: () -> Unit) {
    val vm = appViewModel(key = "membership-$providerId") { c, _ -> MembershipViewModel(providerId, c.providers, onLoaded) }
    val state by vm.state.collectAsStateWithLifecycle()
    val buyVm = appViewModel(key = "buy-$providerId-$isOwner") { c, _ -> BuyViewModel(providerId, isOwner, c.billing, c.providers, vm::answered) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResumed() }
    val buy by buyVm.state.collectAsStateWithLifecycle()
    val colors = KursbulTheme.colors
    PageFrame(header = { BackTitleRow(stringResource(R.string.panel_membership), onBack) }, quiet = true) {
        val m = state.membership
        when {
            state.loading && m == null -> LoadingBlock()
            state.failed || m == null -> ErrorState(title = stringResource(R.string.pmem_load_error), detail = state.loadError?.text().orEmpty(), onRetry = vm::load)
            else -> {
                PlanCard(m)
                val limits = limits(m)
                if (limits.isNotEmpty()) {
                    PanelGroupCard(title = stringResource(R.string.pmem_limits), tone = PanelTone.EDUCATION) {
                        for ((key, e) in limits) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3),
                            ) {
                                Text(featureName(key), style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
                                Text(usage(e, m.enforce), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                            }
                        }
                    }
                }
                CompareCard(m)
                BuyCard(m, isOwner, buy, buyVm)
            }
        }
    }
}

/** Başlangıç (or no membership) uses the comparison numbers for the limits, so the two never disagree (web `limits`). */
private fun limits(m: Membership): List<Pair<String, Entitlement>> {
    val starter = m.planCode == "STARTER" || m.state == "NONE"
    return PlanFeatures.LIMIT_KEYS.mapNotNull { key ->
        val e = m.entitlements.firstOrNull { it.key == key } ?: return@mapNotNull null
        val own = if (starter) PlanAccess.limit(m, key) else null
        key to (if (own == null) e else e.copy(limit = own))
    }
}

@Composable
private fun usage(e: Entitlement, enforce: Boolean): String {
    val used = e.used ?: 0
    val limit = e.limit
    return when {
        limit == null -> stringResource(R.string.pmem_usage_unlimited, used)
        enforce -> stringResource(R.string.pmem_usage, used, limit)
        else -> stringResource(R.string.pmem_usage_pre_launch, used, limit)
    }
}

@Composable
internal fun planName(code: String?): String = when (code) {
    "STARTER" -> stringResource(R.string.pmem_plan_starter)
    "PRO" -> stringResource(R.string.pmem_plan_pro)
    null -> ""
    else -> code
}

@Composable
private fun PlanCard(m: Membership) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    fun date(at: Instant): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(at.atZone(ZoneId.of("Europe/Istanbul")))
    val stateName = stringResource(
        when (m.state) {
            "ACTIVE" -> R.string.pmem_state_active
            "GRACE" -> R.string.pmem_state_grace
            else -> R.string.pmem_state_none
        },
    )
    // With a plan the badge names it, so the line under it does not repeat it ("Başlangıç" twice).
    val badge = m.state != "NONE" && m.planCode != null
    val name = when {
        m.state == "NONE" -> stateName
        badge && m.freeTrial -> stringResource(R.string.pmem_free_month)
        badge -> stateName
        m.freeTrial -> stringResource(R.string.pmem_in_free_month, planName(m.planCode))
        else -> planName(m.planCode)
    }
    // Profesyonel stands out (owner 2026-12-24): a blue card with a yellow plan badge; Başlangıç a white card with a quiet badge.
    val pro = m.state != "NONE" && m.planCode == "PRO"
    val ink = if (pro) colors.onPrimary else colors.ink
    val soft = if (pro) colors.onPrimary.copy(alpha = 0.85f) else colors.muted
    androidx.compose.foundation.layout.Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        modifier = Modifier.fillMaxWidth().background(if (pro) colors.primary else colors.surface, KursbulShapes.card).padding(KursbulSpacing.s4),
    ) {
        run {
            if (badge) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
                    modifier = Modifier.background(if (pro) colors.typeMusic else colors.neutralSoft, androidx.compose.foundation.shape.CircleShape)
                        .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
                ) {
                    if (pro) androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = colors.onType, modifier = Modifier.size(16.dp))
                    Text(planName(m.planCode), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (pro) colors.onType else colors.ink)
                }
            } else {
                Text(stringResource(R.string.pmem_plan), style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
            }
            Text(name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = ink)
            // The state line is left out when it only repeats the plan line ("Üyelik yok" twice).
            if (stateName != name) Text(stateName, style = MaterialTheme.typography.bodyLarge, color = ink)
            m.expiresAt?.let {
                Text(
                    stringResource(if (m.freeTrial) R.string.pmem_free_until else R.string.pmem_until, date(it)),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = ink,
                )
            }
            if (m.autoRenew != null && (m.state == "ACTIVE" || m.state == "GRACE")) {
                Text(stringResource(if (m.autoRenew == true) R.string.pmem_renew_on else R.string.pmem_renew_off), style = MaterialTheme.typography.bodyMedium, color = soft)
            }
            when (m.source) {
                "APP_STORE" -> R.string.pmem_source_app_store
                "GOOGLE_PLAY" -> R.string.pmem_source_google_play
                else -> null
            }?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = soft) }
            if (m.purchasedByYou) Text(stringResource(R.string.pmem_purchased_by_you), style = MaterialTheme.typography.bodyMedium, color = soft)
        }
    }
}

/** Plan detayları: one row per feature with the Başlangıç and Profesyonel values; the plan you are on is tinted. */
@Composable
private fun CompareCard(m: Membership) {
    val colors = KursbulTheme.colors
    val own = if (m.state == "ACTIVE" || m.state == "GRACE") m.planCode else null
    PanelGroupCard(title = stringResource(R.string.pmem_compare), tone = PanelTone.EDUCATION) {
        // One block with no gaps between rows, every cell as tall as its row: the plan you are on reads as one unbroken column.
        Column {
            Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                Text(stringResource(R.string.pmem_feature), style = MaterialTheme.typography.labelLarge, color = colors.muted, modifier = Modifier.weight(1.1f).align(Alignment.Top).padding(top = KursbulSpacing.s2 + KursbulSpacing.s1))
                Header(stringResource(R.string.pmem_plan_starter), false, own == "STARTER", Modifier.weight(0.97f).fillMaxHeight())
                Header(stringResource(R.string.pmem_plan_pro), true, own == "PRO", Modifier.weight(1.2f).fillMaxHeight())
            }
            for ((i, r) in PlanFeatures.ALL.withIndex()) {
                val last = i == PlanFeatures.ALL.lastIndex
                Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                    Text(featureName(r.key), style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1.1f).align(Alignment.CenterVertically).padding(end = KursbulSpacing.s2, top = KursbulSpacing.s2, bottom = KursbulSpacing.s2))
                    Cell(r.starter, own == "STARTER", last, Modifier.weight(0.97f).fillMaxHeight())
                    Cell(r.pro, own == "PRO", last, Modifier.weight(1.2f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Header(name: String, pro: Boolean, own: Boolean, modifier: Modifier) {
    val colors = KursbulTheme.colors
    Column(
        verticalArrangement = Arrangement.Top, // both names on one line, "Planınız" under the own one
        modifier = modifier.background(if (own) colors.primarySoft else colors.surface, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).padding(KursbulSpacing.s2),
    ) {
        // The plan names as labels (web `.compare .plan-name`): Başlangıç sky, Profesyonel blue
        CellLabel(name, if (pro) colors.primary else colors.typeEducation, if (pro) colors.onPrimary else colors.onType)
        if (own) Text(stringResource(R.string.pmem_your_plan), style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
    }
}

@Composable
private fun CellLabel(text: String, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) = Text(
    text = text,
    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
    color = ink,
    maxLines = 1,
    modifier = Modifier.background(fill, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s2, vertical = KursbulSpacing.s1),
)

/** The tinted column is one block: square cells, the last one rounded at the bottom (web `.compare .own`). */
@Composable
private fun Cell(v: PlanFeatures.Value, own: Boolean, last: Boolean, modifier: Modifier) {
    val colors = KursbulTheme.colors
    val text = when (v) {
        is PlanFeatures.Value.Has -> stringResource(if (v.yes) R.string.pmem_yes else R.string.pmem_no)
        is PlanFeatures.Value.Limit -> v.limit?.let { stringResource(R.string.pmem_up_to, it) } ?: stringResource(R.string.pmem_unlimited)
        PlanFeatures.Value.OnlyOwner -> stringResource(R.string.pmem_only_owner)
    }
    val off = v is PlanFeatures.Value.Has && !v.yes
    androidx.compose.foundation.layout.Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier.background(if (own) colors.primarySoft else colors.surface, if (last) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp) else RectangleShape).padding(KursbulSpacing.s2),
    ) {
        when {
            off -> CellLabel(text, colors.field, colors.muted)
            v is PlanFeatures.Value.Has -> CellLabel(text, colors.typeSports, colors.onType)
            else -> Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        }
    }
}

@Composable
private fun featureName(key: String): String = stringResource(
    when (key) {
        "MAX_MANAGERS" -> R.string.pmem_f_managers
        "MAX_COURSES" -> R.string.pmem_f_courses
        "MAX_LOCATIONS" -> R.string.pmem_f_locations
        "STATS_FUNNEL" -> R.string.pmem_f_funnel
        "STATS_DEMAND_INSIGHTS" -> R.string.pmem_f_demand
        "REPORT_PDF" -> R.string.pmem_f_pdf
        "EXPORT_EXCEL" -> R.string.pmem_f_excel
        "COURSE_SPACE_EVENTS" -> R.string.pmem_f_events
        "STUDENT_MANAGEMENT" -> R.string.pmem_f_students
        "ATTENDANCE" -> R.string.pmem_f_attendance
        "DUES" -> R.string.pmem_f_dues
        else -> R.string.pmem_f_equipment
    },
)
