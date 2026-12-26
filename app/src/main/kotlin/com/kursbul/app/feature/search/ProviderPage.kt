package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.kursbul.app.ui.components.FieldBlock
import com.kursbul.app.ui.components.GlassPill
import com.kursbul.app.ui.components.IconCircle
import com.kursbul.app.ui.components.PagerNav
import com.kursbul.app.feature.auth.appViewModel
import com.kursbul.app.platform.mailtoUri
import com.kursbul.app.platform.openContact
import com.kursbul.app.platform.telUri
import com.kursbul.app.platform.webAddress
import com.kursbul.app.ui.components.SectionCard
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
import com.kursbul.core.search.SocialHandle


/**
 * The public kurum page (`GET /providers/{id}/public`): the band with the logo, name, type, place and course count; Mesaj gönder and İletişim
 * (with the social media accounts); then Hakkında, Kurslar (the same rows as the search), Kısaca, Konumlar and Çalışma saatleri, each with its own colour. [guest] is null for a signed-in person (no save or message buttons yet); no Şikayet et for guests.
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

@OptIn(ExperimentalLayoutApi::class)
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
            ProviderLogo(url = provider.logo?.urls?.medium, name = provider.name, size = LogoSizeLarge, typeColor = colors.primary, ink = colors.onPrimary)
            BandTitle(provider.name, modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
            EnumTexts.providerType(provider.providerType)?.let { GlassPill(stringResource(it)) }
            val place = (provider.venues.firstOrNull { it.primary } ?: provider.venues.firstOrNull())?.place
            listOfNotNull(place?.districtName, place?.cityName).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotEmpty() }?.let { GlassPill(it, icon = R.drawable.ic_pin) }
            val count = provider.publishedCourseCount.toInt()
            GlassPill(pluralStringResource(R.plurals.provider_course_count, count, count))
        }
    }) {
        val phone = provider.contact?.phone?.takeIf { it.isNotBlank() }
        val email = provider.contact?.email?.takeIf { it.isNotBlank() }
        val website = webAddress(provider.website)
        val social = SOCIAL.mapNotNull { (key, look) -> webAddress(provider.socialLinks?.get(key))?.let { Triple(key, look, it) } }
        val canWrite = guestActions || userId != null
        val hasContact = phone != null || email != null || website != null || social.isNotEmpty()
        if (canWrite || hasContact) {
            D3Card {
                if (canWrite) {
                    ContactButton(
                        text = stringResource(R.string.course_message),
                        onClick = if (guestActions) ({ onAsk(GuestAction.MESSAGE) }) else onMessage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (hasContact) {
                    Column(modifier = Modifier.padding(top = if (canWrite) KursbulSpacing.s5 else 0.dp), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                        Text(text = stringResource(R.string.provider_contact), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.muted, modifier = Modifier.semantics { heading() })
                        phone?.let {
                            val shown = formatPhone(it)
                            TapRow(R.drawable.ic_phone, shown, stringResource(R.string.social_link_cd, stringResource(R.string.contact_phone), shown)) { openContact(context, telUri(it)) }
                        }
                        email?.let { TapRow(R.drawable.ic_send, it, stringResource(R.string.social_link_cd, stringResource(R.string.contact_email), it)) { openContact(context, mailtoUri(it)) } }
                        website?.let {
                            val shown = it.removePrefix("https://").removePrefix("www.").trimEnd('/')
                            TapRow(R.drawable.ic_external, shown, stringResource(R.string.social_link_cd, stringResource(R.string.provider_website), shown)) { openContact(context, it) }
                        }
                        for ((key, look, href) in social) {
                            val handle = SocialHandle.of(key, href)
                            TapRow(look.icon, handle, stringResource(R.string.social_link_cd, look.name ?: stringResource(R.string.social_other), handle)) { openContact(context, href) }
                        }
                    }
                }
            }
        }

        provider.description?.takeIf { it.isNotBlank() }?.let { Section(stringResource(R.string.provider_about), colors.typeSports) { BodyText(it) } }

        // The kurum's published courses: the same rows as the search, 10 a page with the Kurs ara pager (web ProviderView; the API sends up to 50).
        var coursePage by rememberSaveable(provider.id) { mutableIntStateOf(1) }
        val coursePages = pageCount(provider.courses.size)
        val courseTitle = remember { BringIntoViewRequester() }
        var turned by remember { mutableStateOf(false) }
        // Room above the heading for the status-bar strip that covers the top of the page
        val above = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + KursbulSpacing.s4.roundToPx()).toFloat() }
        LaunchedEffect(coursePage) { if (turned) courseTitle.bringIntoView(Rect(0f, -above, 1f, 1f)) }
        SectionCard(title = stringResource(R.string.provider_courses), accent = colors.typeArt, modifier = Modifier.bringIntoViewRequester(courseTitle)) {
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
                        inCard = true,
                    )
                }
                if (coursePages > 1) PagerNav(current = coursePage, total = coursePages, onPage = { turned = true; coursePage = it })
                if (provider.publishedCourseCount > provider.courses.size) {
                    MutedText(pluralStringResource(R.plurals.provider_first_only, provider.courses.size, provider.courses.size))
                }
            }
        }

        val ages = ageRangeText(provider.ageMin, provider.ageMax, resources)
        if (ages.isNotEmpty() || !provider.activitiesText.isNullOrBlank() || provider.activeAthleteCount != null || !provider.staffExperienceText.isNullOrBlank()) {
            Section(stringResource(R.string.provider_profile), colors.typeMusic) {
                FactTile(stringResource(R.string.provider_age_range), ages)
                FactTile(stringResource(R.string.provider_activities), provider.activitiesText)
                FactTile(stringResource(R.string.provider_athletes), provider.activeAthleteCount?.toString())
                FactTile(stringResource(R.string.provider_staff), provider.staffExperienceText)
            }
        }

        if (provider.venues.isNotEmpty() || provider.serviceAreas.isNotEmpty()) {
            Section(stringResource(R.string.provider_locations), colors.typeCrafts) {
                for (venue in provider.venues) {
                    FieldBlock {
                        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                            IconCircle(R.drawable.ic_pin, fill = colors.primary, ink = colors.onPrimary, size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                venue.exact?.label?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.ink) }
                                venue.exact?.addressOrNull()?.let { BodyText(it) }
                                placeText(venue.place).takeIf { it.isNotEmpty() }?.let { MutedText(it) }
                                if (venue.primary) MutedText(stringResource(R.string.provider_primary))
                                TransitStops(venue.transitStops.orEmpty())
                            }
                        }
                    }
                }
                val points = provider.venues.mapNotNull { it.exact?.point }
                VenueMap(points = points, description = stringResource(R.string.map_locations_cd))
                if (provider.serviceAreas.isNotEmpty()) {
                    SubHeading(stringResource(R.string.provider_service_areas))
                    for (area in provider.serviceAreas) placeText(area).takeIf { it.isNotEmpty() }?.let { BodyText(it) }
                }
            }
        }

        val hours = provider.workingHours?.days.orEmpty()
        if (hours.isNotEmpty() || !provider.workingHoursText.isNullOrBlank()) {
            Section(stringResource(R.string.provider_hours), colors.typeEducation) {
                val names = resources.getStringArray(R.array.days_long)
                hours.forEachIndexed { i, day ->
                    val time = if (day.open) "${(day.opensAt ?: "").take(5)}–${(day.closesAt ?: "").take(5)}" else stringResource(R.string.provider_closed)
                    DayRow(names.getOrElse(i) { "" }, time, muted = !day.open)
                }
                if (provider.workingHours?.publicHolidaysClosed == true) MutedText(stringResource(R.string.provider_holidays_closed))
                provider.workingHoursText?.takeIf { it.isNotBlank() }?.let { BodyText(it) }
            }
        }

        if (provider.worksWithDisabilities == true) {
            Section(stringResource(R.string.provider_disability), colors.typeSports) {
                BodyText(stringResource(R.string.provider_disability_yes))
                provider.disabilityApproach?.let { approach -> EnumTexts.providerApproach(approach)?.let { BodyText(stringResource(it)) } }
                disabilityTypes(provider, resources).takeIf { it.isNotEmpty() }?.let { BodyText(it) }
                FactRow(stringResource(R.string.provider_disability_notes), provider.disabilityNotes)
            }
        }
    }
}

/** A platform's icon and its written name (null: "Diğer bağlantı"). */
private data class SocialLook(@DrawableRes val icon: Int, val name: String?)

/** The platforms in the order the kurum form lists them. */
private val SOCIAL: List<Pair<String, SocialLook>> = listOf(
    "instagram" to SocialLook(R.drawable.ic_social_instagram, "Instagram"),
    "facebook" to SocialLook(R.drawable.ic_social_facebook, "Facebook"),
    "x" to SocialLook(R.drawable.ic_social_x, "X"),
    "youtube" to SocialLook(R.drawable.ic_social_youtube, "YouTube"),
    "tiktok" to SocialLook(R.drawable.ic_social_tiktok, "TikTok"),
    "linkedin" to SocialLook(R.drawable.ic_social_linkedin, "LinkedIn"),
    "other" to SocialLook(R.drawable.ic_social_link, null),
)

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
