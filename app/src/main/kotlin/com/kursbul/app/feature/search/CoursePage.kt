package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import com.kursbul.app.ui.components.TypeDot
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
import com.kursbul.core.api.ReportTarget
import kotlinx.coroutines.launch
import com.kursbul.app.ui.components.PillKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.StatusPill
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
 * The public course page (`GET /courses/{id}/public`): title with the heart, Başvur and Mesaj gönder, the kurum link, then the
 * kurum's contact, about, Bilgiler, schedule, price, equipment, place, accessibility and health. The place has a small map and the nearby stops; no Şikayet et for guests.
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
    var asking by rememberSaveable { mutableStateOf<GuestAction?>(null) }
    LoadedPage(
        state = state,
        onBack = onBack,
        onRetry = vm::retry,
        fullScreen = guest != null,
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

    val typeColor = colors.typeColor(card.type)
    val typeName = EnumTexts.type(card.type)?.let { stringResource(it) }
    val canAct = guestActions || userId != null
    run {
    PageColumn(band = {
        BackChip(onBack)
        if (typeName != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                TypeDot(card.type)
                Text(text = typeName, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.onBand)
            }
        }
        BandTitle(card.name)
        Text(
            text = card.provider.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.onBand,
            modifier = Modifier
                .defaultMinSize(minHeight = KursbulSpacing.target)
                .clickable(role = Role.Button) { onOpenProvider(card.provider.id) }
                .wrapContentHeight(Alignment.CenterVertically),
        )
        if (!card.acceptingApplications) StatusPill(stringResource(R.string.course_not_accepting_text), PillKind.NEUTRAL)
    }) {
        if (canAct) {
            D3Card {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalAlignment = Alignment.CenterVertically) {
                    if (card.acceptingApplications) {
                        PrimaryButton(
                            text = stringResource(R.string.course_apply),
                            onClick = if (guestActions) ({ onAsk(GuestAction.APPLY) }) else onApply,
                            icon = R.drawable.ic_apply,
                            modifier = Modifier.weight(1f),
                            padding = PaddingValues(horizontal = KursbulSpacing.s3),
                        )
                    }
                    ContactButton(
                        text = stringResource(R.string.course_message),
                        onClick = if (guestActions) ({ onAsk(GuestAction.MESSAGE) }) else onMessage,
                        modifier = Modifier.weight(1.25f),
                    )
                    if (guestActions) HeartButton(onClick = { onAsk(GuestAction.SAVE) })
                    if (userId != null) HeartButton(onClick = { saves.toggle(card.id) }, saved = saves.isSaved(card.id))
                }
            }
        }

        for ((i, photo) in details.photos.withIndex()) {
            val url = if (i == 0) photo.urls.large else photo.urls.medium
            if (url.isNotBlank()) CoursePhoto(url, stringResource(R.string.course_photo_cd, card.name), photo.width, photo.height)
        }

        val contact = details.providerContact
        if (contact != null && (!contact.phone.isNullOrBlank() || !contact.email.isNullOrBlank())) {
            Section(stringResource(R.string.course_contact)) {
                contact.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                    LinkFactRow(stringResource(R.string.contact_phone), formatPhone(phone)) { contactTapped(); openContact(context, telUri(phone)) }
                }
                contact.email?.takeIf { it.isNotBlank() }?.let { email ->
                    LinkFactRow(stringResource(R.string.contact_email), email) { contactTapped(); openContact(context, mailtoUri(email)) }
                }
            }
        }

        details.description?.takeIf { it.isNotBlank() }?.let { Section(stringResource(R.string.course_about)) { BodyText(it) } }

        Section(stringResource(R.string.course_facts)) {
            for ((label, value) in facts(course, resources, locale)) FactRow(label, value)
            val badges = badgeTexts(card, resources)
            for (badge in badges) StatusPill(badge, PillKind.SUCCESS)
        }

        Section(stringResource(R.string.course_schedule)) {
            val lessons = CourseText.lessons(card.schedule)
            if (lessons.isEmpty()) {
                MutedText(stringResource(R.string.course_schedule_none))
            } else {
                MutedText(pluralStringResource(R.plurals.course_sessions, card.sessionsPerWeek, card.sessionsPerWeek, hoursText(card.hoursPerWeek, locale)))
                val days = resources.getStringArray(R.array.days_long)
                for ((day, time) in lessons) PairRow(days.getOrElse(day - 1) { "" }, time)
            }
        }

        Section(stringResource(R.string.course_price)) {
            PriceBlock(card = card, textAlign = TextAlign.Start, nowStyle = MaterialTheme.typography.headlineSmall)
            monthlyEquivalent(card, locale)?.let { MutedText(stringResource(R.string.course_monthly_equivalent, it)) }
            details.priceNotes?.takeIf { it.isNotBlank() }?.let { FactRow(stringResource(R.string.course_price_notes), it) }
            if (details.hasOtherFees && details.otherFees.isNotEmpty()) {
                Text(stringResource(R.string.course_fees), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                for (fee in details.otherFees) BodyText(fee)
                MutedText(stringResource(R.string.course_fees_note))
            }
        }

        Section(stringResource(R.string.course_equipment)) {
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

        Section(stringResource(R.string.course_place)) {
            val venue = card.exactVenue
            venue?.point?.takeIf { card.locationMode == LocationMode.VENUE }?.let { point ->
                VenueMap(points = listOf(point), description = stringResource(R.string.map_venue_cd), type = card.type)
            }
            venue?.label?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.ink) }
            venue?.addressOrNull()?.let { BodyText(it) }
            val area = areaLines(card, resources)
            if (area.isNotEmpty()) BodyText(area.joinToString(", "))
            if (card.locationMode == LocationMode.VENUE && venue == null) {
                MutedText(stringResource(R.string.course_place_only_district))
            }
            if (card.locationMode == LocationMode.VENUE) {
                TransitStops(details.transitStops)
            }
        }

        if (hasAccess(course)) {
            Section(stringResource(R.string.course_access)) {
                EnumTexts.courseApproach(card.badges.disabilityApproach)?.let { FactRow(stringResource(R.string.access_approach), stringResource(it)) }
                val types = disabilityTypes(course, resources)
                FactRow(stringResource(R.string.access_types), types)
                FactRow(stringResource(R.string.access_adaptations), details.adaptationsText)
                details.companionAllowed?.let {
                    BodyText(stringResource(if (it) R.string.access_companion_yes else R.string.access_companion_no))
                }
                val answers = details.venueAccessibility.mapNotNull { (feature, yes) -> EnumTexts.feature(feature)?.let { it to yes } }
                if (answers.isNotEmpty()) {
                    Text(stringResource(R.string.access_venue), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                    for ((label, yes) in answers) {
                        PairRow(stringResource(label), stringResource(if (yes) R.string.access_yes else R.string.access_no))
                    }
                }
                FactRow(stringResource(R.string.access_other), details.otherAccessibilityText)
            }
        }

        if (!details.healthWarnings.isNullOrBlank() || details.healthReportRequired) {
            Section(stringResource(R.string.course_health)) {
                FactRow(stringResource(R.string.health_warnings), details.healthWarnings)
                if (details.healthReportRequired) BodyText(stringResource(R.string.health_report))
            }
        }

        if (userId != null) QuietButtonStart(text = stringResource(R.string.report_action), onClick = onReport)
    }
    }
}

/** The kurum name as a link-looking button at the start of the line. */
@Composable
private fun QuietButtonStart(text: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        InlineLink(text = text, onClick = onClick)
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
    val start = card.startDate
    val end = card.endDate
    val dates = when {
        start != null && end != null -> resources.getString(R.string.dates_range, day(start, locale), day(end, locale))
        start != null -> day(start, locale)
        else -> null
    }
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
        resources.getString(R.string.fact_dates) to dates,
    )
}
