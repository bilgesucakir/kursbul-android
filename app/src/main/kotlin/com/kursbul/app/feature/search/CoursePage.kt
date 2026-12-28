package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kursbul.app.platform.WebPages
import com.kursbul.app.platform.sharePage
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.GlassPill
import com.kursbul.app.ui.components.IconCircle
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.TypeAndBranch
import com.kursbul.app.ui.components.typeColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.platform.mailtoUri
import com.kursbul.app.platform.openContact
import com.kursbul.app.platform.telUri
import androidx.compose.runtime.rememberCoroutineScope
import com.kursbul.app.feature.auth.LocalAppContainer
import com.kursbul.app.ui.components.ContactButton
import com.kursbul.app.ui.components.CoursePhoto
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.core.api.ReportTarget
import kotlinx.coroutines.launch
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.BillingPeriod
import com.kursbul.core.model.CourseCard
import com.kursbul.core.model.CourseGender
import com.kursbul.core.model.CourseLevel
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.LocationMode
import com.kursbul.core.model.PublicCourse
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The public course page (`GET /courses/{id}/public`): the band with the type, the branch, the title with the heart and
 * the kurum link, the first card (price, Başvur, Mesaj gönder, the kurum's contact, when, where, for whom), then about, plan, Bilgiler, place and
 * what to know before coming. Each section keeps its own colour. The place has a small map and the nearby stops; no Şikayet et for guests.
 * [guest] is null for a signed-in person: the save, apply and message buttons are not shown yet.
 */
@Composable
fun CourseScreen(
    courseId: String,
    guest: GuestMode?,
    onBack: () -> Unit,
    onOpenProvider: (String) -> Unit,
    userId: String? = null,
    onApply: (String) -> Unit = {},
    onMessage: (String) -> Unit = {},
) {
    val saves = rememberSaves(userId)
    var reporting by rememberSaveable { mutableStateOf(false) }
    val vm = appViewModel(key = "course-$courseId") { c, _ -> LoadViewModel { c.catalog.course(courseId) } }
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf<GuestAction?>(null) }
    LoadedPage(
        state = state,
        onBack = onBack,
        onRetry = vm::retry,
        fullScreen = guest != null,
        refreshing = refreshing,
        onRefresh = vm::refresh,
        notFoundTitle = R.string.course_not_found_title,
        notFoundText = R.string.course_not_found_text,
        failedTitle = R.string.course_load_error,
    ) { course ->
        CourseContent(
            course = course,
            guestActions = guest != null,
            onAsk = { asking = it },
            onOpenProvider = onOpenProvider,
            userId = userId,
            saves = saves,
            onApply = { onApply(course.card.id) },
            onMessage = { onMessage(course.card.id) },
            onReport = { reporting = true },
            onBack = onBack,
        )
    }
    saves.ErrorDialog()
    if (reporting && userId != null) ReportDialog(userId, ReportTarget.COURSE, courseId, onClose = { reporting = false })
    val action = asking
    if (guest != null && action != null) {
        GuestSignInDialog(action = action, onSignIn = { asking = null; guest.onSignIn() }, onDismiss = { asking = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseContent(
    course: PublicCourse,
    guestActions: Boolean,
    onAsk: (GuestAction) -> Unit,
    onOpenProvider: (String) -> Unit,
    userId: String?,
    saves: Saves,
    onApply: () -> Unit,
    onMessage: () -> Unit,
    onReport: () -> Unit,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val tapScope = rememberCoroutineScope()
    /** The kurum phone or email was tapped: one public beacon, never shown, never blocking. */
    fun contactTapped() {
        tapScope.launch { container.userActions.beaconContactTap(course.card.id) }
    }
    val colors = KursbulTheme.colors
    val card = course.card
    val details = course.details
    val resources = LocalResources.current
    val locale = currentLocale()
    val context = LocalContext.current

    val typeName = EnumTexts.type(card.type)?.let { stringResource(it) }
    val canAct = guestActions || userId != null
    val apply = if (guestActions) ({ onAsk(GuestAction.APPLY) }) else onApply
    val scroll = rememberScrollState()
    // The bar at the bottom shows only once the first card's own Başvur has scrolled away, so price and Başvur are never there twice (as on the web)
    var applyGone by remember { mutableStateOf(false) }
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    val withBar = canAct && card.acceptingApplications

    Box(modifier = Modifier.fillMaxSize()) {
        PageColumn(
            scrollState = scroll,
            band = {
                BackRow(onBack, onShare = { sharePage(context, card.name, WebPages.course(card.id)) }, onReport = if (userId != null) onReport else null)
                TypeAndBranch(card.type, typeName, branchText(card, locale))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    BandTitle(card.name, modifier = Modifier.weight(1f, fill = false))
                    if (guestActions) BandHeart(onClick = { onAsk(GuestAction.SAVE) })
                    if (userId != null) BandHeart(onClick = { saves.toggle(card.id) }, saved = saves.isSaved(card.id))
                }
                Row(
                    modifier = Modifier.defaultMinSize(minHeight = KursbulSpacing.target).clickable(role = Role.Button) { onOpenProvider(card.provider.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
                ) {
                    ProviderLogo(url = null, name = card.provider.name, size = KursbulSpacing.target, typeColor = colors.typeColor(card.type))
                    Text(text = card.provider.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.onBand)
                }
                val badges = badgeTexts(card, resources)
                if (badges.isNotEmpty() || !card.acceptingApplications) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                        for (badge in badges) GlassPill(badge, icon = R.drawable.ic_check)
                        if (!card.acceptingApplications) GlassPill(stringResource(R.string.course_not_accepting_text), solid = true)
                    }
                }
            },
        ) {
            // What a parent needs first (the web's price card): the price, Başvur and Mesaj gönder, the kurum's contact, when, where, for whom, from when
            D3Card {
                PriceBlock(card = card, textAlign = TextAlign.Start, nowStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black))
                monthlyEquivalent(card, locale)?.let { MutedText(stringResource(R.string.course_monthly_equivalent, it)) }
                if (canAct) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = KursbulSpacing.s4), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                        if (card.acceptingApplications) {
                            PrimaryButton(
                                text = stringResource(R.string.course_apply),
                                onClick = apply,
                                icon = R.drawable.ic_apply,
                                modifier = Modifier.fillMaxWidth().onGloballyPositioned { applyGone = it.positionInRoot().y + it.size.height < statusBar },
                            )
                        }
                        ContactButton(
                            text = stringResource(R.string.course_message),
                            onClick = if (guestActions) ({ onAsk(GuestAction.MESSAGE) }) else onMessage,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                val phone = details.providerContact?.phone?.takeIf { it.isNotBlank() }
                val email = details.providerContact?.email?.takeIf { it.isNotBlank() }
                if (phone != null || email != null) {
                    Column(modifier = Modifier.padding(top = KursbulSpacing.s5), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                        Text(text = stringResource(R.string.course_contact), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.muted, modifier = Modifier.semantics { heading() })
                        phone?.let {
                            val shown = formatPhone(it)
                            TapRow(R.drawable.ic_phone, shown, stringResource(R.string.social_link_cd, stringResource(R.string.contact_phone), shown)) { contactTapped(); openContact(context, telUri(it)) }
                        }
                        email?.let {
                            TapRow(R.drawable.ic_send, it, stringResource(R.string.social_link_cd, stringResource(R.string.contact_email), it)) { contactTapped(); openContact(context, mailtoUri(it)) }
                        }
                    }
                }
                Column(modifier = Modifier.padding(top = KursbulSpacing.s5), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                    val sessions = pluralStringResource(R.plurals.course_sessions, card.sessionsPerWeek, card.sessionsPerWeek, hoursText(card.hoursPerWeek, locale))
                    val times = CourseText.scheduleSummary(card.schedule, resources.getStringArray(R.array.days_long).toList(), resources.getStringArray(R.array.days_short).toList(), maxGroups = Int.MAX_VALUE).groups
                    if (times.isNotEmpty()) KeyFact(R.drawable.ic_clock, colors.typeMusic, times.joinToString("\n"), sessions)
                    val area = areaLines(card, resources)
                    val venueName = card.exactVenue?.label?.takeIf { it.isNotBlank() }
                    (venueName ?: area.firstOrNull())?.let { main ->
                        KeyFact(R.drawable.ic_pin, colors.typeEducation, main, (if (venueName != null) area else area.drop(1)).joinToString(", "))
                    }
                    val level = card.level?.takeIf { it != CourseLevel.UNKNOWN }?.let { l -> EnumTexts.level(l)?.let { stringResource(it) } }
                    val audience = listOfNotNull(peopleLine(card, resources).ifEmpty { null }, level).joinToString(", ")
                    if (audience.isNotEmpty()) KeyFact(R.drawable.ic_user, colors.typeSports, audience, card.capacity?.let { pluralStringResource(R.plurals.capacity_value, it, it) })
                    datesText(card, resources, locale)?.let { KeyFact(R.drawable.ic_calendar, colors.typeCrafts, it, null) }
                }
            }

            for ((i, photo) in details.photos.withIndex()) {
                val url = if (i == 0) photo.urls.large else photo.urls.medium
                if (url.isNotBlank()) CoursePhoto(url, stringResource(R.string.course_photo_cd, card.name), photo.width, photo.height)
            }

            details.description?.takeIf { it.isNotBlank() }?.let { Section(stringResource(R.string.course_about), colors.typeSports) { BodyText(it) } }

            // Program, price and equipment are one question ("what will it ask of me?"): one card with quiet sub-headings
            Section(stringResource(R.string.course_plan), colors.typeArt) {
                SubHeading(stringResource(R.string.course_schedule))
                val lessons = CourseText.lessons(card.schedule)
                if (lessons.isEmpty()) {
                    MutedText(stringResource(R.string.course_schedule_none))
                } else {
                    MutedText(pluralStringResource(R.plurals.course_sessions, card.sessionsPerWeek, card.sessionsPerWeek, hoursText(card.hoursPerWeek, locale)))
                    val days = resources.getStringArray(R.array.days_long)
                    for ((day, time) in lessons) DayRow(days.getOrElse(day - 1) { "" }, time)
                }

                val monthly = monthlyEquivalent(card, locale)
                val fees = details.otherFees.takeIf { details.hasOtherFees }.orEmpty()
                if (monthly != null || !details.priceNotes.isNullOrBlank() || fees.isNotEmpty()) {
                    SubHeading(stringResource(R.string.course_price), Modifier.padding(top = KursbulSpacing.s3))
                    monthly?.let { MutedText(stringResource(R.string.course_monthly_equivalent, it)) }
                    FactRow(stringResource(R.string.course_price_notes), details.priceNotes)
                    if (fees.isNotEmpty()) {
                        Text(stringResource(R.string.course_fees), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                        for (fee in fees) BodyText(fee)
                        MutedText(stringResource(R.string.course_fees_note))
                    }
                }

                SubHeading(stringResource(R.string.course_equipment), Modifier.padding(top = KursbulSpacing.s3))
                if (!details.equipmentNeeded) {
                    BodyText(stringResource(R.string.course_equipment_none))
                } else {
                    val how = listOfNotNull(
                        stringResource(R.string.equipment_provided).takeIf { details.equipmentProvided == true },
                        stringResource(R.string.equipment_buy).takeIf { details.equipmentBuy == true },
                        stringResource(R.string.equipment_rent).takeIf { details.equipmentRent == true },
                    )
                    BodyText(stringResource(R.string.course_equipment_needed) + if (how.isEmpty()) "" else " " + how.joinToString(", ") + ".")
                    FactRow(stringResource(R.string.equipment_what), details.equipmentDescription)
                    FactRow(stringResource(R.string.equipment_cost), details.equipmentCostNote)
                }
            }

            Section(stringResource(R.string.course_facts), colors.typeMusic) {
                for ((label, value) in facts(course, resources, locale)) FactTile(label, value)
            }

            Section(stringResource(R.string.course_place), colors.typeCrafts) {
                val venue = card.exactVenue
                Column {
                    venue?.label?.takeIf { it.isNotBlank() }?.let { SubHeading(it) }
                    venue?.addressOrNull()?.let { MutedText(it) }
                    val area = areaLines(card, resources)
                    if (area.isNotEmpty()) MutedText(area.joinToString(", "))
                }
                if (card.locationMode == LocationMode.VENUE && venue == null) {
                    MutedText(stringResource(R.string.course_place_only_district))
                }
                venue?.point?.takeIf { card.locationMode == LocationMode.VENUE }?.let { point ->
                    val place = VenuePlace(point, venue.label?.takeIf { it.isNotBlank() } ?: card.provider.name)
                    DirectionsButton(place)
                    VenueMap(places = listOf(place), description = stringResource(R.string.map_venue_cd))
                }
                if (card.locationMode == LocationMode.VENUE) TransitStops(details.transitStops)
            }

            // Access and health sit together as "know before you come"
            val access = hasAccess(course)
            val health = !details.healthWarnings.isNullOrBlank() || details.healthReportRequired
            if (access || health) {
                Section(stringResource(R.string.course_know), colors.typeEducation) {
                    if (access) AccessPanel(course)
                    if (health) {
                        FieldBlock {
                            Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                                SubHeading(stringResource(R.string.course_health))
                                details.healthWarnings?.takeIf { it.isNotBlank() }?.let { MessageBox(MessageKind.WARNING, stringResource(R.string.health_warnings) + "\n" + it) }
                                if (details.healthReportRequired) BodyText(stringResource(R.string.health_report))
                            }
                        }
                    }
                }
            }
            if (withBar) Spacer(Modifier.height(KursbulSpacing.s7))
        }
        AnimatedVisibility(
            visible = withBar && applyGone,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { ApplyBar(card, apply) }
    }
}

/** The bar at the foot of a course page: the price and Başvur stay in reach. */
@Composable
private fun ApplyBar(card: CourseCard, onApply: () -> Unit) {
    val colors = KursbulTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().shadow(12.dp).background(colors.raised).padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
    ) {
        val price = when (val line = PriceFormat.line(card, currentLocale(), priceUnits())) {
            PriceLine.Free -> stringResource(R.string.price_free)
            PriceLine.Unknown -> ""
            is PriceLine.Amount -> line.now
        }
        Text(text = price, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), color = colors.ink, modifier = Modifier.weight(1f))
        PrimaryButton(text = stringResource(R.string.course_apply), onClick = onApply, icon = R.drawable.ic_apply, modifier = Modifier.width(IntrinsicSize.Max))
    }
}

/** A key fact of the first card (web `.key li`): a coloured circle, the fact, and a quieter line under it. */
@Composable
private fun KeyFact(@DrawableRes icon: Int, color: Color, text: String, sub: String?) {
    val colors = KursbulTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), verticalAlignment = Alignment.CenterVertically) {
        IconCircle(icon, fill = color, ink = colors.onType)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            if (!sub.isNullOrBlank()) Text(text = sub, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

/** Erişilebilirlik as a grey panel; each feature of the venue answers Var (green) or Yok (grey). */
@Composable
private fun AccessPanel(course: PublicCourse) {
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val details = course.details
    FieldBlock {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            SubHeading(stringResource(R.string.course_access))
            EnumTexts.courseApproach(course.card.badges.disabilityApproach)?.let { FactRow(stringResource(R.string.access_approach), stringResource(it)) }
            FactRow(stringResource(R.string.access_types), disabilityTypes(course, resources))
            FactRow(stringResource(R.string.access_adaptations), details.adaptationsText)
            details.companionAllowed?.let { BodyText(stringResource(if (it) R.string.access_companion_yes else R.string.access_companion_no)) }
            val answers = details.venueAccessibility.mapNotNull { (feature, yes) -> EnumTexts.feature(feature)?.let { it to yes } }
            if (answers.isNotEmpty()) {
                Text(stringResource(R.string.access_venue), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                for ((label, yes) in answers) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                        Text(text = stringResource(label), style = MaterialTheme.typography.bodyLarge, color = colors.ink, modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(if (yes) R.string.access_yes else R.string.access_no),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (yes) colors.success else colors.ink,
                            modifier = Modifier.background(if (yes) colors.successSoft else colors.neutralSoft, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s3, vertical = 2.dp),
                        )
                    }
                }
            }
            FactRow(stringResource(R.string.access_other), details.otherAccessibilityText)
        }
    }
}

internal fun hasAccess(course: PublicCourse): Boolean {
    val d = course.details
    return EnumTexts.courseApproach(course.card.badges.disabilityApproach) != null ||
        d.disabilityTypes.isNotEmpty() ||
        !d.adaptationsText.isNullOrBlank() ||
        d.companionAllowed != null ||
        d.venueAccessibility.keys.any { EnumTexts.feature(it) != null } ||
        !d.otherAccessibilityText.isNullOrBlank()
}

private fun disabilityTypes(course: PublicCourse, resources: Resources): String {
    val d = course.details
    val labels = d.disabilityTypes.filter { it != DisabilityType.OTHER }
        .mapNotNull { type -> EnumTexts.disability(type)?.let { resources.getString(it) } }
        .toMutableList()
    if (DisabilityType.OTHER in d.disabilityTypes) {
        labels += d.disabilityOtherText?.takeIf { it.isNotBlank() } ?: resources.getString(R.string.disability_other)
    }
    return labels.joinToString(", ")
}

private fun badgeTexts(card: CourseCard, resources: Resources): List<String> = listOfNotNull(
    resources.getString(R.string.badge_free_trial).takeIf { card.badges.freeTrial },
    resources.getString(R.string.badge_tryout).takeIf { card.badges.tryoutRequired },
    resources.getString(R.string.badge_para).takeIf { card.badges.para },
)

private fun areaLines(card: CourseCard, resources: Resources): List<String> {
    val mode = EnumTexts.placeMode(card.locationMode)?.let { resources.getString(it) }
    val area = listOfNotNull(card.neighborhoodName, card.districtName, card.cityName).filter { it.isNotBlank() }.joinToString(", ")
    return listOfNotNull(mode, area.ifEmpty { null })
}

private fun monthlyEquivalent(card: CourseCard, locale: Locale): String? {
    val monthly = card.monthlyPrice ?: return null
    if (card.free || card.billingPeriod == BillingPeriod.MONTHLY) return null
    return PriceFormat.money(monthly, card.currency, locale)
}

private fun hoursText(hours: Double?, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(hours ?: 0.0)

private fun day(date: LocalDate, locale: Locale): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)

private fun datesText(card: CourseCard, resources: Resources, locale: Locale): String? {
    val start = card.startDate ?: return null
    val end = card.endDate ?: return day(start, locale)
    return resources.getString(R.string.dates_range, day(start, locale), day(end, locale))
}

/** The label / value pairs of Bilgiler, in the web order; a missing value is left out by [FactRow]. */
private fun facts(course: PublicCourse, resources: Resources, locale: Locale): List<Pair<String, String?>> {
    val card = course.card
    val d = course.details
    fun text(res: Int?): String? = res?.let { resources.getString(it) }
    val subBranches = card.subBranches
        .mapNotNull { if (locale.language == "en") it.nameEn ?: it.nameTr else it.nameTr ?: it.nameEn }
        .joinToString(", ")
    val instructors = listOfNotNull(
        d.instructorCount?.let { resources.getQuantityString(R.plurals.instructor_count, it, it) },
        d.instructorNames?.takeIf { it.isNotBlank() },
    ).joinToString(": ")
    val isEducation = card.type == CourseType.EDUCATION
    return listOf(
        resources.getString(R.string.fact_type) to text(EnumTexts.type(card.type)),
        resources.getString(R.string.fact_branch) to branchText(card, locale),
        resources.getString(R.string.fact_sub_branches) to subBranches,
        resources.getString(R.string.fact_format) to text(EnumTexts.format(card.lessonFormat)),
        resources.getString(R.string.fact_level) to card.level?.takeIf { it != CourseLevel.UNKNOWN }?.let { text(EnumTexts.level(it)) },
        resources.getString(R.string.fact_gender) to card.gender?.takeIf { it != CourseGender.ALL && it != CourseGender.UNKNOWN }?.let { text(EnumTexts.gender(it)) },
        resources.getString(if (isEducation) R.string.fact_grades else R.string.fact_ages) to agesText(card, resources),
        resources.getString(R.string.fact_instructors) to instructors,
        resources.getString(R.string.fact_capacity) to card.capacity?.let { resources.getQuantityString(R.plurals.capacity_value, it, it) },
        resources.getString(R.string.fact_period) to text(EnumTexts.period(card.periodType)),
        resources.getString(R.string.fact_dates) to datesText(card, resources, locale),
    )
}
