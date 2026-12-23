package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.kursbul.app.ui.components.BandTitle
import com.kursbul.app.ui.components.D3Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.platform.mailtoUri
import com.kursbul.app.platform.openContact
import com.kursbul.app.platform.telUri
import com.kursbul.app.platform.webAddress
import com.kursbul.core.api.ReportTarget
import com.kursbul.app.ui.components.ProviderLogo
import com.kursbul.app.ui.components.LogoSizeLarge
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import com.kursbul.app.ui.components.ContactButton
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.PublicPlace
import com.kursbul.core.model.PublicProvider


/**
 * The public kurum page (`GET /providers/{id}/public`): name and type, Mesaj gönder, İletişim, Hakkında, Çalışma saatleri, Konumlar as text and the
 * kurum's Kurslar as the same rows as the search. [guest] is null for a signed-in person (no save or message buttons yet); no Şikayet et for guests.
 */
@Composable
fun ProviderScreen(
    providerId: String,
    guest: GuestMode?,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    userId: String? = null,
    onMessage: (String) -> Unit = {},
) {
    val saves = rememberSaves(userId)
    var reporting by rememberSaveable { mutableStateOf(false) }
    val vm = appViewModel(key = "provider-$providerId") { c, _ -> LoadViewModel { c.catalog.provider(providerId) } }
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
        notFoundTitle = R.string.provider_not_found_title,
        notFoundText = R.string.provider_not_found_text,
        failedTitle = R.string.provider_load_error,
    ) { provider ->
        ProviderContent(
            provider = provider,
            guestActions = guest != null,
            onAsk = { asking = it },
            onOpenCourse = onOpenCourse,
            userId = userId,
            saves = saves,
            onMessage = { onMessage(provider.id) },
            onReport = { reporting = true },
            onBack = onBack,
        )
    }
    saves.ErrorDialog()
    if (reporting && userId != null) ReportDialog(userId, ReportTarget.PROVIDER, providerId, onClose = { reporting = false })
    val action = asking
    if (guest != null && action != null) {
        GuestSignInDialog(action = action, onSignIn = { asking = null; guest.onSignIn() }, onDismiss = { asking = null })
    }
}

@Composable
private fun ProviderContent(
    provider: PublicProvider,
    guestActions: Boolean,
    onAsk: (GuestAction) -> Unit,
    onOpenCourse: (String) -> Unit,
    userId: String?,
    saves: Saves,
    onMessage: () -> Unit,
    onReport: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = KursbulTheme.colors
    val resources = LocalResources.current
    val context = LocalContext.current

    PageColumn(band = {
        BackRow(onBack, onReport = if (userId != null) onReport else null)
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), verticalAlignment = Alignment.CenterVertically) {
            ProviderLogo(url = provider.logo?.urls?.medium, name = provider.name, size = LogoSizeLarge, typeColor = colors.typeEducation)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
                BandTitle(provider.name)
                EnumTexts.providerType(provider.providerType)?.let {
                    Text(text = stringResource(it), style = MaterialTheme.typography.bodyLarge, color = colors.onBandSoft)
                }
            }
        }
    }) {
        if (guestActions || userId != null) {
            D3Card {
                ContactButton(
                    text = stringResource(R.string.course_message),
                    onClick = if (guestActions) ({ onAsk(GuestAction.MESSAGE) }) else onMessage,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        val phone = provider.contact?.phone?.takeIf { it.isNotBlank() }
        val email = provider.contact?.email?.takeIf { it.isNotBlank() }
        val website = webAddress(provider.website)
        if (phone != null || email != null || website != null) {
            Section(stringResource(R.string.provider_contact)) {
                phone?.let { LinkFactRow(stringResource(R.string.contact_phone), formatPhone(it)) { openContact(context, telUri(it)) } }
                email?.let { LinkFactRow(stringResource(R.string.contact_email), it) { openContact(context, mailtoUri(it)) } }
                website?.let { LinkFactRow(stringResource(R.string.provider_website), it) { openContact(context, it) } }
            }
        }

        provider.description?.takeIf { it.isNotBlank() }?.let { Section(stringResource(R.string.provider_about)) { BodyText(it) } }

        val hours = provider.workingHours?.days.orEmpty()
        if (hours.isNotEmpty() || !provider.workingHoursText.isNullOrBlank()) {
            Section(stringResource(R.string.provider_hours)) {
                val names = resources.getStringArray(R.array.days_long)
                hours.forEachIndexed { i, day ->
                    val time = if (day.open) "${(day.opensAt ?: "").take(5)}–${(day.closesAt ?: "").take(5)}" else stringResource(R.string.provider_closed)
                    PairRow(names.getOrElse(i) { "" }, time)
                }
                if (provider.workingHours?.publicHolidaysClosed == true) MutedText(stringResource(R.string.provider_holidays_closed))
                provider.workingHoursText?.takeIf { it.isNotBlank() }?.let { BodyText(it) }
            }
        }

        val ages = ageRangeText(provider.ageMin, provider.ageMax, resources)
        if (ages.isNotEmpty() || !provider.activitiesText.isNullOrBlank() || provider.activeAthleteCount != null || !provider.staffExperienceText.isNullOrBlank()) {
            Section(stringResource(R.string.provider_profile)) {
                FactRow(stringResource(R.string.provider_age_range), ages)
                FactRow(stringResource(R.string.provider_activities), provider.activitiesText)
                FactRow(stringResource(R.string.provider_athletes), provider.activeAthleteCount?.toString())
                FactRow(stringResource(R.string.provider_staff), provider.staffExperienceText)
            }
        }

        if (provider.worksWithDisabilities == true) {
            Section(stringResource(R.string.provider_disability)) {
                BodyText(stringResource(R.string.provider_disability_yes))
                provider.disabilityApproach?.let { approach -> EnumTexts.providerApproach(approach)?.let { BodyText(stringResource(it)) } }
                disabilityTypes(provider, resources).takeIf { it.isNotEmpty() }?.let { BodyText(it) }
                FactRow(stringResource(R.string.provider_disability_notes), provider.disabilityNotes)
            }
        }

        if (provider.venues.isNotEmpty() || provider.serviceAreas.isNotEmpty()) {
            Section(stringResource(R.string.provider_locations)) {
                val points = provider.venues.mapNotNull { it.exact?.point }
                VenueMap(points = points, description = stringResource(R.string.map_locations_cd))
                for (venue in provider.venues) {
                    Column {
                        venue.exact?.label?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.ink) }
                        venue.exact?.addressOrNull()?.let { BodyText(it) }
                        placeText(venue.place).takeIf { it.isNotEmpty() }?.let { BodyText(it) }
                        if (venue.primary) MutedText(stringResource(R.string.provider_primary))
                    }
                }
                if (provider.serviceAreas.isNotEmpty()) {
                    Text(stringResource(R.string.provider_service_areas), style = MaterialTheme.typography.titleSmall, color = colors.ink)
                    for (area in provider.serviceAreas) placeText(area).takeIf { it.isNotEmpty() }?.let { BodyText(it) }
                }
            }
        }

        // The kurum's published courses: the same rows as the search, 10 a page with the Kurs ara pager (web ProviderView; the API sends up to 50).
        var coursePage by rememberSaveable(provider.id) { mutableIntStateOf(1) }
        val coursePages = pageCount(provider.courses.size)
        val courseTitle = remember { BringIntoViewRequester() }
        var turned by remember { mutableStateOf(false) }
        // Room above the heading for the status-bar strip that covers the top of the page
        val above = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + KursbulSpacing.s4.roundToPx()).toFloat() }
        LaunchedEffect(coursePage) { if (turned) courseTitle.bringIntoView(Rect(0f, -above, 1f, 1f)) }
        Text(
            text = stringResource(R.string.provider_courses),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            modifier = Modifier.bringIntoViewRequester(courseTitle).semantics { heading() },
        )
        if (provider.courses.isEmpty()) {
            MutedText(stringResource(R.string.provider_no_courses))
        } else {
            for (card in pageOf(provider.courses, coursePage)) {
                CourseRow(
                    card = card,
                    onOpen = { onOpenCourse(card.id) },
                    onHeart = when {
                        guestActions -> ({ onAsk(GuestAction.SAVE) })
                        userId != null -> ({ saves.toggle(card.id) })
                        else -> null
                    },
                    saved = saves.isSaved(card.id),
                )
            }
            if (coursePages > 1) PagerNav(current = coursePage, total = coursePages, onPage = { turned = true; coursePage = it })
            if (provider.publishedCourseCount > provider.courses.size) {
                MutedText(pluralStringResource(R.plurals.provider_first_only, provider.courses.size, provider.courses.size))
            }
        }
    }
}

private fun placeText(place: PublicPlace?): String =
    listOfNotNull(place?.neighborhoodName, place?.districtName, place?.cityName).filter { it.isNotBlank() }.joinToString(", ")

private fun disabilityTypes(provider: PublicProvider, resources: Resources): String {
    val labels = provider.disabilityTypes.filter { it != DisabilityType.OTHER }
        .mapNotNull { type -> EnumTexts.disability(type)?.let { resources.getString(it) } }
        .toMutableList()
    if (DisabilityType.OTHER in provider.disabilityTypes) {
        labels += provider.disabilityOtherText?.takeIf { it.isNotBlank() } ?: resources.getString(R.string.disability_other)
    }
    return labels.joinToString(", ")
}

/** Courses a page on the kurum page (web `COURSES_PER_PAGE`). */
internal const val PROVIDER_COURSES_PER_PAGE = 10

/** How many pages [count] courses fill (at least 1). */
internal fun pageCount(count: Int, size: Int = PROVIDER_COURSES_PER_PAGE): Int = maxOf(1, (count + size - 1) / size)

/** The courses of page [page] (from 1); a page past the end gives the last one, so a shorter list never shows an empty page. */
internal fun <T> pageOf(list: List<T>, page: Int, size: Int = PROVIDER_COURSES_PER_PAGE): List<T> {
    val p = page.coerceIn(1, pageCount(list.size, size))
    return list.drop((p - 1) * size).take(size)
}
