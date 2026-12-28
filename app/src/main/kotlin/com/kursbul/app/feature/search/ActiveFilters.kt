package com.kursbul.app.feature.search

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.search.DeliveryMode
import com.kursbul.core.search.EquipmentFilter
import com.kursbul.core.search.Gender
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.SearchSort

/** One removable chip under the search field: its words and what removing it does to the filters. */
data class ActiveChip(val key: String, val label: String, val remove: (SearchFilters) -> SearchFilters)

/** The names the chips need that are not in the filters themselves (branches, the city and the district). */
data class ChipNames(val branches: Map<Int, String> = emptyMap(), val city: String? = null, val district: String? = null, val neighborhood: String? = null)

private fun Resources.text(res: Int?): String = res?.let { getString(it) }.orEmpty()

/** The chips of the filters that are set, in a fixed order: the web `ActiveFilters`, one chip per picked value. */
fun activeChips(f: SearchFilters, res: Resources, names: ChipNames = ChipNames()): List<ActiveChip> = buildList {
    fun add(key: String, label: String, remove: (SearchFilters) -> SearchFilters) {
        if (label.isNotEmpty()) add(ActiveChip(key, label, remove))
    }
    f.sort?.let { s ->
        val id = when (s) {
            SearchSort.PRICE -> R.string.sort_price
            SearchSort.PRICE_DESC -> R.string.sort_price_desc
            SearchSort.NEWEST -> R.string.sort_newest
            SearchSort.OLDEST -> R.string.sort_oldest
            SearchSort.NAME_ASC -> R.string.sort_name_asc
            SearchSort.NAME_DESC -> R.string.sort_name_desc
            SearchSort.RELEVANCE -> R.string.sort_relevance
            SearchSort.DISTANCE -> R.string.sort_distance
        }
        add("sort", res.text(id)) { it.copy(sort = null) }
    }
    f.cityId?.let { add("city", names.city.orEmpty()) { x -> x.copy(cityId = null, districtId = null) } }
    f.districtId?.let { add("district", names.district.orEmpty()) { x -> x.copy(districtId = null) } }
    f.lat?.let { add("point", res.getString(R.string.tag_near_me, numberText(f.radiusKm ?: 10.0, res.configuration.locales[0]))) { x -> x.copy(lat = null, lng = null, radiusKm = null, sort = if (x.sort == SearchSort.DISTANCE) null else x.sort) } }
    f.neighborhoodId?.let { add("neighborhood", names.neighborhood.orEmpty()) { x -> x.copy(neighborhoodId = null) } }
    for (t in f.types) add("type-$t", res.text(EnumTexts.type(t))) { it.copy(types = it.types - t, branchIds = emptySet()) }
    if (f.branchIds.isNotEmpty()) {
        val one = f.branchIds.singleOrNull()?.let { names.branches[it] }
        add("branches", one ?: res.getQuantityString(R.plurals.tag_branches, f.branchIds.size, f.branchIds.size)) { it.copy(branchIds = emptySet()) }
    }
    f.age?.let { add("age", res.getString(R.string.tag_age, it)) { x -> x.copy(age = null) } }
    f.grade?.let { add("grade", res.getString(R.string.tag_grade, it)) { x -> x.copy(grade = null) } }
    for (v in f.lessonFormat) add("format-$v", res.text(EnumTexts.format(v))) { it.copy(lessonFormat = it.lessonFormat - v) }
    for (m in f.deliveryModes) {
        val id = if (m == DeliveryMode.ONLINE) R.string.delivery_online else R.string.delivery_in_person
        add("delivery-$m", res.text(id)) { it.copy(deliveryModes = it.deliveryModes - m) }
    }
    val days = res.getStringArray(R.array.days_short)
    for (d in f.days.sorted()) add("day-$d", days.getOrNull(d - 1).orEmpty()) { it.copy(days = it.days - d) }
    f.startAfter?.let { add("startAfter", res.getString(R.string.tag_start_after, it)) { x -> x.copy(startAfter = null) } }
    f.endBefore?.let { add("endBefore", res.getString(R.string.tag_end_before, it)) { x -> x.copy(endBefore = null) } }
    when (f.free) {
        true -> add("free", res.getString(R.string.price_free)) { it.copy(free = null) }
        false -> add("paid", res.getString(R.string.price_paid)) { it.copy(free = null) }
        null -> Unit
    }
    f.minPrice?.let { add("minPrice", res.getString(R.string.tag_from, "₺$it")) { x -> x.copy(minPrice = null) } }
    f.maxPrice?.let { add("maxPrice", res.getString(R.string.tag_up_to, "₺$it")) { x -> x.copy(maxPrice = null) } }
    if (f.discounted) add("discounted", res.getString(R.string.filter_discounted)) { it.copy(discounted = false) }
    if (f.noExtraFees) add("noExtraFees", res.getString(R.string.filter_no_extra_fees)) { it.copy(noExtraFees = false) }
    f.minSessionsPerWeek?.let { add("minSessions", res.getString(R.string.tag_sessions_min, it.toString())) { x -> x.copy(minSessionsPerWeek = null) } }
    f.maxSessionsPerWeek?.let { add("maxSessions", res.getString(R.string.tag_sessions_max, it.toString())) { x -> x.copy(maxSessionsPerWeek = null) } }
    f.minHoursPerWeek?.let { add("minHours", res.getString(R.string.tag_hours_min, numberText(it, res.configuration.locales[0]))) { x -> x.copy(minHoursPerWeek = null) } }
    f.maxHoursPerWeek?.let { add("maxHours", res.getString(R.string.tag_hours_max, numberText(it, res.configuration.locales[0]))) { x -> x.copy(maxHoursPerWeek = null) } }
    f.dateFrom?.let { add("dateFrom", res.getString(R.string.tag_date_from, it)) { x -> x.copy(dateFrom = null) } }
    f.dateTo?.let { add("dateTo", res.getString(R.string.tag_date_to, it)) { x -> x.copy(dateTo = null) } }
    for (p in f.periodTypes) add("period-$p", res.text(EnumTexts.period(p))) { it.copy(periodTypes = it.periodTypes - p) }
    f.gender?.let { g ->
        val id = if (g == Gender.MALE) R.string.filter_gender_male else R.string.filter_gender_female
        add("gender", res.getString(id)) { it.copy(gender = null) }
    }
    if (f.para) add("para", res.getString(R.string.filter_para)) { it.copy(para = false) }
    f.tryoutRequired?.let { yes ->
        add("tryout", res.getString(if (yes) R.string.filter_tryout_yes else R.string.filter_tryout_no)) { it.copy(tryoutRequired = null) }
    }
    for (p in f.providerTypes) add("provider-$p", res.text(EnumTexts.providerType(p))) { it.copy(providerTypes = it.providerTypes - p) }
    for (e in f.equipment) {
        val id = when (e) {
            EquipmentFilter.NONE_NEEDED -> R.string.equipment_none_needed
            EquipmentFilter.PROVIDED -> R.string.equipment_provided
            EquipmentFilter.RENTAL -> R.string.equipment_filter_rental
        }
        add("equipment-$e", res.getString(id)) { it.copy(equipment = it.equipment - e) }
    }
    if (f.freeTrial) add("freeTrial", res.getString(R.string.filter_free_trial)) { it.copy(freeTrial = false) }
    if (f.acceptingApplications) add("accepting", res.getString(R.string.filter_accepting)) { it.copy(acceptingApplications = false) }
    if (f.openToDisabilities) {
        add("openToDisabilities", res.getString(R.string.filter_open_to_disabilities)) {
            it.copy(openToDisabilities = false, disabilityTypes = emptySet(), disabilityApproach = null)
        }
    }
    for (d in f.disabilityTypes) add("disability-$d", res.text(EnumTexts.disability(d))) { it.copy(disabilityTypes = it.disabilityTypes - d) }
    f.disabilityApproach?.let { a -> add("approach", res.text(EnumTexts.courseApproach(a))) { it.copy(disabilityApproach = null) } }
    if (f.wheelchairAccessible) add("wheelchair", res.getString(R.string.filter_wheelchair)) { it.copy(wheelchairAccessible = false) }
    for (a in f.accessibilityFeatures) add("feature-$a", res.text(EnumTexts.feature(a))) { it.copy(accessibilityFeatures = it.accessibilityFeatures - a) }
}

/** The chips in one scrolling row on the band, under the type pills (glass pills, white text). Each one removes its filter when tapped. */
@Composable
fun ActiveFilterRow(filters: SearchFilters, names: ChipNames, onChange: (SearchFilters) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val chips = remember(filters, names, resources.configuration) { activeChips(filters, resources, names) }
    if (chips.isEmpty()) return
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (chip in chips) RemoveChip(chip.label, fill = colors.glassStrong, ink = colors.onBand) { onChange(chip.remove(filters)) }
    }
}

/** A word with a cross: a tap removes that filter (the active filters of Ara, the answers of the course finder). */
@Composable
fun RemoveChip(label: String, fill: Color, ink: Color, onRemove: () -> Unit) {
    val description = stringResource(R.string.filter_remove_cd, label)
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(KursbulShapes.pill)
            .background(fill)
            .toggleable(value = true, role = Role.Button, onValueChange = { onRemove() })
            .padding(start = KursbulSpacing.s3, end = KursbulSpacing.s2, top = KursbulSpacing.s1, bottom = KursbulSpacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = ink)
        Icon(painterResource(R.drawable.ic_close), contentDescription = description, tint = ink, modifier = Modifier.size(16.dp))
    }
}
