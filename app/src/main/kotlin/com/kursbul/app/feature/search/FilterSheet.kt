package com.kursbul.app.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.kursbul.app.feature.panel.courses.DateField
import com.kursbul.app.platform.PlaceResult
import com.kursbul.app.platform.rememberLocationRequest
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kursbul.app.R
import androidx.compose.foundation.background
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.TypeStripe
import com.kursbul.app.ui.components.courtLines
import com.kursbul.app.ui.components.KursbulTextField
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.api.Branch
import com.kursbul.core.model.AccessibilityFeature
import com.kursbul.core.model.CourseDisabilityApproach
import com.kursbul.core.model.CourseType
import com.kursbul.core.model.DisabilityType
import com.kursbul.core.model.LessonFormat
import com.kursbul.core.model.PeriodType
import com.kursbul.core.model.ProviderType
import com.kursbul.core.search.DeliveryMode
import com.kursbul.core.search.EquipmentFilter
import com.kursbul.core.search.Gender
import com.kursbul.core.search.SearchFilters
import com.kursbul.core.search.SearchSort
import java.text.DecimalFormatSymbols
import java.util.Locale

private val COURSE_TYPES = listOf(CourseType.SPORTS, CourseType.ART, CourseType.MUSIC, CourseType.CRAFTS_HOBBIES, CourseType.EDUCATION)
private val PROVIDER_TYPES = listOf(ProviderType.CLUB, ProviderType.SCHOOL, ProviderType.MUNICIPALITY, ProviderType.INDIVIDUAL)
private val PERIODS = listOf(PeriodType.ALL_YEAR, PeriodType.SEASONAL, PeriodType.FIXED_DURATION)
private val DISABILITIES = listOf(
    DisabilityType.PHYSICAL, DisabilityType.VISUAL, DisabilityType.HEARING, DisabilityType.INTELLECTUAL, DisabilityType.AUTISM_SPECTRUM, DisabilityType.OTHER,
)
private val FEATURES = listOf(
    AccessibilityFeature.STEP_FREE_ACCESS, AccessibilityFeature.LIFT_OR_SINGLE_FLOOR, AccessibilityFeature.ACCESSIBLE_TOILET,
    AccessibilityFeature.ACCESSIBLE_CHANGING_ROOM, AccessibilityFeature.ACCESSIBLE_PARKING,
)
private val START_TIMES = (7..21).map { "%02d:00".format(it) }
private val END_TIMES = (9..23).map { "%02d:00".format(it) }
private const val BRANCHES_SHOWN = 12

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

@Composable
private fun label(res: Int?): String = res?.let { stringResource(it) }.orEmpty()

/**
 * "Filtreler": a bottom sheet with every filter group of the web search (type and branch, age or grade, lesson format and place, city and district,
 * days and times, price, period, sports, kurum type, equipment, accessibility) and the sort. A change reloads the results behind it at once;
 * "Temizle" resets the filters, "Sonuçları göster" closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(filters: SearchFilters, onChange: (SearchFilters) -> Unit, onClear: () -> Unit, onClose: () -> Unit, reference: ReferenceViewModel) {
    val colors = KursbulTheme.colors
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Expanded, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = colors.raised,
        contentColor = colors.ink,
        dragHandle = null,
        shape = com.kursbul.app.ui.theme.KursbulShapes.card,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(colors.band).courtLines(colors.onBand).padding(start = KursbulSpacing.s4, end = KursbulSpacing.s2, top = KursbulSpacing.s2, bottom = KursbulSpacing.s2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.filters_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBand,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close), tint = colors.onBand)
                }
            }
            TypeStripe()
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s5),
            ) {
                FilterGroups(filters, onChange, reference)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s3),
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuietButton(text = stringResource(R.string.filters_clear), onClick = onClear, enabled = filters.hasAny())
                PrimaryButton(text = stringResource(R.string.filters_show_results), onClick = onClose, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FilterGroups(f: SearchFilters, onChange: (SearchFilters) -> Unit, reference: ReferenceViewModel) {
    val refState by reference.state.collectAsStateWithLifecycle()
    val locale = currentLocale()
    val isTr = locale.language == "tr"

    // Sort
    FilterGroup(stringResource(R.string.sort_label)) {
        val sorts = buildList {
            if (f.lat != null) add(SearchSort.DISTANCE to R.string.sort_distance)
            add(SearchSort.PRICE to R.string.sort_price)
            add(SearchSort.PRICE_DESC to R.string.sort_price_desc)
            add(SearchSort.NEWEST to R.string.sort_newest)
            add(SearchSort.OLDEST to R.string.sort_oldest)
            add(SearchSort.NAME_ASC to R.string.sort_name_asc)
            add(SearchSort.NAME_DESC to R.string.sort_name_desc)
            if (f.q != null) add(0, SearchSort.RELEVANCE to R.string.sort_relevance)
        }.map { it.first to stringResource(it.second) }
        SingleChips(sorts, f.sort, { onChange(f.copy(sort = it)) })
    }

    // Type and branch
    FilterGroup(stringResource(R.string.group_type)) {
        ChipGroup(
            COURSE_TYPES.map { it to label(EnumTexts.type(it)) },
            f.types,
            { onChange(f.copy(types = f.types.toggle(it), branchIds = emptySet())) },
        )
    }
    val single = f.types.singleOrNull()
    if (single != null) {
        LaunchedEffect(single) { reference.loadBranches(single) }
        FilterGroup(stringResource(R.string.group_branch)) {
            BranchPicker(
                state = refState.branches[single],
                selected = f.branchIds,
                isTr = isTr,
                onToggle = { onChange(f.copy(branchIds = f.branchIds.toggle(it))) },
                onRetry = { reference.loadBranches(single) },
            )
        }
    }

    // Age or grade, like the web: one "Yaş / Sınıf" group, Sınıf always offered ("3. sınıf matematik");
    // a grade only applies to Eğitim courses, so picking one also picks Eğitim (owner 2026-12-20)
    FilterGroup(stringResource(R.string.group_age_grade)) {
        var ageText by rememberSaveable(f.age) { mutableStateOf(f.age?.toString().orEmpty()) }
        KursbulTextField(
            label = stringResource(R.string.group_age),
            value = ageText,
            onValueChange = { text ->
                val digits = text.filter { it.isDigit() }.take(3)
                ageText = digits
                val n = digits.toIntOrNull()
                if (n != f.age && (n == null || n in 0..120)) onChange(f.copy(age = n, grade = if (n != null) null else f.grade))
            },
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
            hint = if (f.age != null || f.grade != null) stringResource(R.string.age_or_grade) else null,
        )
        Text(text = stringResource(R.string.group_grade), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.ink)
        SingleChips(
            (1..13).map { it to if (it == 13) stringResource(R.string.grade_university) else stringResource(R.string.tag_grade, it) },
            f.grade,
            { g ->
                val types = if (g != null) f.types + CourseType.EDUCATION else f.types
                onChange(f.copy(grade = g, age = if (g != null) null else f.age, types = types))
            },
        )
    }

    // Format, delivery
    FilterGroup(stringResource(R.string.group_format)) {
        ChipGroup(
            listOf(LessonFormat.GROUP, LessonFormat.ONE_TO_ONE).map { it to label(EnumTexts.format(it)) },
            f.lessonFormat,
            { onChange(f.copy(lessonFormat = f.lessonFormat.toggle(it))) },
        )
    }
    FilterGroup(stringResource(R.string.group_delivery)) {
        ChipGroup(
            listOf(DeliveryMode.IN_PERSON to stringResource(R.string.delivery_in_person), DeliveryMode.ONLINE to stringResource(R.string.delivery_online)),
            f.deliveryModes,
            { onChange(f.copy(deliveryModes = f.deliveryModes.toggle(it))) },
        )
    }

    // Place
    if (!f.onlineOnly) PlaceGroup(f, onChange, reference)

    // Days and times
    FilterGroup(stringResource(R.string.group_days)) {
        val names = stringArrayResource(R.array.days_short)
        ChipGroup((1..7).map { it to names[it - 1] }, f.days, { onChange(f.copy(days = f.days.toggle(it))) })
    }
    FilterGroup(stringResource(R.string.group_time)) {
        Text(text = stringResource(R.string.time_start_after), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            for (t in START_TIMES) FilterChip(t, f.startAfter == t, radio = true, onClick = { onChange(f.copy(startAfter = if (f.startAfter == t) null else t)) })
        }
        Text(text = stringResource(R.string.time_end_before), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
            for (t in END_TIMES) FilterChip(t, f.endBefore == t, radio = true, onClick = { onChange(f.copy(endBefore = if (f.endBefore == t) null else t)) })
        }
    }

    WeeklyAndDates(f, onChange)

    // Price
    FilterGroup(stringResource(R.string.group_price)) {
        SingleChips(
            listOf(true to stringResource(R.string.price_free), false to stringResource(R.string.price_paid)),
            f.free,
            { onChange(f.copy(free = it)) },
        )
        if (f.free != true) {
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
                PriceBox(stringResource(R.string.price_min), f.minPrice, { onChange(f.copy(minPrice = it)) }, Modifier.weight(1f))
                PriceBox(stringResource(R.string.price_max), f.maxPrice, { onChange(f.copy(maxPrice = it)) }, Modifier.weight(1f))
            }
            FilterSwitch(stringResource(R.string.filter_discounted), f.discounted, { onChange(f.copy(discounted = it)) })
        }
        FilterSwitch(stringResource(R.string.filter_no_extra_fees), f.noExtraFees, { onChange(f.copy(noExtraFees = it)) })
    }

    FilterGroup(stringResource(R.string.group_period)) {
        ChipGroup(PERIODS.map { it to label(EnumTexts.period(it)) }, f.periodTypes, { onChange(f.copy(periodTypes = f.periodTypes.toggle(it))) })
    }

    if (CourseType.SPORTS in f.types) {
        FilterGroup(stringResource(R.string.group_sports)) {
            Text(text = stringResource(R.string.filter_gender), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
            SingleChips(
                listOf(Gender.MALE to stringResource(R.string.filter_gender_male), Gender.FEMALE to stringResource(R.string.filter_gender_female)),
                f.gender,
                { onChange(f.copy(gender = it)) },
            )
            FilterSwitch(stringResource(R.string.filter_para), f.para, { onChange(f.copy(para = it)) })
            Text(text = stringResource(R.string.filter_tryout), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
            SingleChips(
                listOf(true to stringResource(R.string.filter_tryout_yes), false to stringResource(R.string.filter_tryout_no)),
                f.tryoutRequired,
                { onChange(f.copy(tryoutRequired = it)) },
            )
        }
    }

    FilterGroup(stringResource(R.string.group_provider_type)) {
        ChipGroup(PROVIDER_TYPES.map { it to label(EnumTexts.providerType(it)) }, f.providerTypes, { onChange(f.copy(providerTypes = f.providerTypes.toggle(it))) })
    }

    FilterGroup(stringResource(R.string.group_equipment)) {
        ChipGroup(
            listOf(
                EquipmentFilter.NONE_NEEDED to stringResource(R.string.equipment_none_needed),
                EquipmentFilter.PROVIDED to stringResource(R.string.equipment_provided),
                EquipmentFilter.RENTAL to stringResource(R.string.equipment_filter_rental),
            ),
            f.equipment,
            { onChange(f.copy(equipment = f.equipment.toggle(it))) },
        )
    }

    FilterSwitch(stringResource(R.string.filter_free_trial), f.freeTrial, { onChange(f.copy(freeTrial = it)) })
    FilterSwitch(stringResource(R.string.filter_accepting), f.acceptingApplications, { onChange(f.copy(acceptingApplications = it)) })

    FilterGroup(stringResource(R.string.group_accessibility)) {
        FilterSwitch(
            stringResource(R.string.filter_open_to_disabilities),
            f.openToDisabilities,
            { onChange(f.copy(openToDisabilities = it, disabilityTypes = if (it) f.disabilityTypes else emptySet(), disabilityApproach = if (it) f.disabilityApproach else null)) },
        )
        if (f.openToDisabilities) {
            Text(text = stringResource(R.string.filter_disability_types), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
            ChipGroup(DISABILITIES.map { it to label(EnumTexts.disability(it)) }, f.disabilityTypes, { onChange(f.copy(disabilityTypes = f.disabilityTypes.toggle(it))) })
            Text(text = stringResource(R.string.filter_approach), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
            SingleChips(
                listOf(CourseDisabilityApproach.INCLUSIVE, CourseDisabilityApproach.DISABILITY_SPECIFIC).map { it to label(EnumTexts.courseApproach(it)) },
                f.disabilityApproach,
                { onChange(f.copy(disabilityApproach = it)) },
            )
        }
        FilterSwitch(stringResource(R.string.filter_wheelchair), f.wheelchairAccessible, { onChange(f.copy(wheelchairAccessible = it)) })
        Text(text = stringResource(R.string.filter_features), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
        ChipGroup(FEATURES.map { it to label(EnumTexts.feature(it)) }, f.accessibilityFeatures, { onChange(f.copy(accessibilityFeatures = f.accessibilityFeatures.toggle(it))) })
    }
}

@Composable
private fun PriceBox(label: String, value: Int?, onValue: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable(value) { mutableStateOf(value?.toString().orEmpty()) }
    KursbulTextField(
        label = label,
        value = text,
        onValueChange = {
            text = wholeInput(it, text, SearchFilters.MAX_PRICE)
            val n = text.toIntOrNull()
            if (n != value) onValue(n)
        },
        modifier = modifier,
        keyboardType = KeyboardType.Number,
        imeAction = ImeAction.Done,
    )
}

private val RADII = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0)

@Composable
private fun PlaceGroup(f: SearchFilters, onChange: (SearchFilters) -> Unit, reference: ReferenceViewModel) {
    val refState by reference.state.collectAsStateWithLifecycle()
    var locationNote by rememberSaveable { mutableStateOf<Int?>(null) }
    val request = rememberLocationRequest { result ->
        when (result) {
            is PlaceResult.Found -> {
                locationNote = null
                // One place at a time: the point replaces the city and district.
                onChange(f.copy(lat = result.lat, lng = result.lng, radiusKm = f.radiusKm ?: 10.0, cityId = null, districtId = null, neighborhoodId = null))
            }
            PlaceResult.Denied -> locationNote = R.string.location_denied
            PlaceResult.Off -> locationNote = R.string.location_off
            PlaceResult.Failed -> locationNote = R.string.location_failed
        }
    }
    LaunchedEffect(Unit) { reference.loadCities() }
    f.cityId?.let { id -> LaunchedEffect(id) { reference.loadDistricts(id) } }
    f.districtId?.let { id -> LaunchedEffect(id) { reference.loadNeighborhoods(id) } }
    FilterGroup(stringResource(R.string.place_title)) {
        if (f.lat != null) {
            Text(text = stringResource(R.string.location_using), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            Text(text = stringResource(R.string.distance_label), style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.muted)
            val km = stringResource(R.string.unit_km)
            SingleChips(RADII.map { it to "${it.toInt()} $km" }, f.radiusKm ?: 10.0, { onChange(f.copy(radiusKm = it ?: 10.0)) })
            QuietButton(
                text = stringResource(R.string.location_remove),
                onClick = { onChange(f.copy(lat = null, lng = null, radiusKm = null, sort = if (f.sort == SearchSort.DISTANCE) null else f.sort)) },
            )
        } else {
            QuietButton(
                text = stringResource(if (request.locating) R.string.location_finding else R.string.location_use),
                onClick = request.ask,
                enabled = !request.locating,
            )
            locationNote?.takeIf { !request.locating }?.let { Text(text = stringResource(it), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted) }
            CityPickers(f, refState, onChange, reference)
        }
    }
}

@Composable
private fun CityPickers(f: SearchFilters, refState: ReferenceState, onChange: (SearchFilters) -> Unit, reference: ReferenceViewModel) {
    when (val cities = refState.cities) {
        is Listed.Ready -> {
            DropdownField(
                placeholder = stringResource(R.string.place_any_city),
                options = listOf<Pair<Int?, String>>(null to stringResource(R.string.place_any_city)) + cities.items.map { it.id to it.name },
                selected = f.cityId,
                onSelect = { onChange(f.copy(cityId = it, districtId = null, neighborhoodId = null)) },
            )
            val city = f.cityId
            if (city != null) {
                val districts = refState.districts[city]
                if (districts is Listed.Ready) {
                    DropdownField(
                        placeholder = stringResource(R.string.place_any_district),
                        options = listOf<Pair<Int?, String>>(null to stringResource(R.string.place_any_district)) + districts.items.map { it.id to it.name },
                        selected = f.districtId,
                        onSelect = { onChange(f.copy(districtId = it, neighborhoodId = null)) },
                    )
                } else if (districts is Listed.Failed) {
                    QuietButton(text = stringResource(R.string.action_retry), onClick = { reference.loadDistricts(city) })
                }
                val district = f.districtId
                val hoods = district?.let { refState.neighborhoods[it] }
                if (hoods is Listed.Ready) {
                    DropdownField(
                        placeholder = stringResource(R.string.place_any_neighborhood),
                        options = listOf<Pair<Int?, String>>(null to stringResource(R.string.place_any_neighborhood)) + hoods.items.map { it.id to it.name },
                        selected = f.neighborhoodId,
                        onSelect = { onChange(f.copy(neighborhoodId = it)) },
                    )
                }
            }
        }
        is Listed.Failed -> {
            Text(text = stringResource(R.string.place_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            QuietButton(text = stringResource(R.string.action_retry), onClick = { reference.loadCities() })
        }
        else -> Text(text = stringResource(R.string.action_loading), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.faint)
    }
}

/** A min and a max number box side by side (lessons or hours per week). */
@Composable
private fun RangeFields(title: String, min: String, max: String, onMin: (String) -> Unit, onMax: (String) -> Unit, decimal: Boolean) {
    FilterGroup(title) {
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            KursbulTextField(
                label = stringResource(R.string.range_min), value = min, onValueChange = onMin, modifier = Modifier.weight(1f),
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Done,
            )
            KursbulTextField(
                label = stringResource(R.string.range_max), value = max, onValueChange = onMax, modifier = Modifier.weight(1f),
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Done,
            )
        }
    }
}

@Composable
private fun WeeklyAndDates(f: SearchFilters, onChange: (SearchFilters) -> Unit) {
    val locale = currentLocale()
    var s1 by rememberSaveable(f.minSessionsPerWeek) { mutableStateOf(f.minSessionsPerWeek?.toString().orEmpty()) }
    var s2 by rememberSaveable(f.maxSessionsPerWeek) { mutableStateOf(f.maxSessionsPerWeek?.toString().orEmpty()) }
    var h1 by rememberSaveable(f.minHoursPerWeek) { mutableStateOf(f.minHoursPerWeek?.let { numberText(it, locale) }.orEmpty()) }
    var h2 by rememberSaveable(f.maxHoursPerWeek) { mutableStateOf(f.maxHoursPerWeek?.let { numberText(it, locale) }.orEmpty()) }
    RangeFields(
        stringResource(R.string.group_sessions), s1, s2,
        { s1 = wholeInput(it, s1, SearchFilters.MAX_SESSIONS); val n = s1.toIntOrNull(); if (n != f.minSessionsPerWeek) onChange(f.copy(minSessionsPerWeek = n)) },
        { s2 = wholeInput(it, s2, SearchFilters.MAX_SESSIONS); val n = s2.toIntOrNull(); if (n != f.maxSessionsPerWeek) onChange(f.copy(maxSessionsPerWeek = n)) },
        decimal = false,
    )
    RangeFields(
        stringResource(R.string.group_hours), h1, h2,
        { h1 = decimalInput(it, h1, SearchFilters.MAX_HOURS); val n = decimalValue(h1); if (n != f.minHoursPerWeek) onChange(f.copy(minHoursPerWeek = n)) },
        { h2 = decimalInput(it, h2, SearchFilters.MAX_HOURS); val n = decimalValue(h2); if (n != f.maxHoursPerWeek) onChange(f.copy(maxHoursPerWeek = n)) },
        decimal = true,
    )
    val from = f.dateFrom
    val to = f.dateTo
    FilterGroup(stringResource(R.string.group_dates)) {
        DateField(stringResource(R.string.date_from), from.orEmpty(), { onChange(f.copy(dateFrom = it.ifEmpty { null })) }, clearable = true)
        DateField(stringResource(R.string.date_to), to.orEmpty(), { onChange(f.copy(dateTo = it.ifEmpty { null })) }, invalid = from != null && to != null && to < from, clearable = true)
    }
}

/** What a whole-number box holds after typing: digits only, and a number over [max] is not taken (the box keeps [old]). */
internal fun wholeInput(typed: String, old: String, max: Int): String {
    val digits = typed.filter(Char::isDigit)
    return if (digits.isEmpty() || (digits.toIntOrNull() ?: Int.MAX_VALUE) <= max) digits else old
}

/** The same for a number that may have a comma or a dot ("1,5"). */
internal fun decimalInput(typed: String, old: String, max: Int): String {
    val text = typed.filter { it.isDigit() || it == ',' || it == '.' }
    if (text.isEmpty()) return text
    val n = decimalValue(text) ?: return old
    return if (n <= max && text.length <= MAX_DECIMAL_CHARS) text else old
}

/** "1,5" and "1.5" are both one and a half. */
internal fun decimalValue(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

private const val MAX_DECIMAL_CHARS = 6

/** 2.0 -> "2", 1.5 -> "1,5" (English "1.5"). */
internal fun numberText(n: Double, locale: Locale): String =
    if (n == Math.floor(n)) n.toLong().toString() else n.toString().replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

@Composable
private fun BranchPicker(state: Listed<Branch>?, selected: Set<Int>, isTr: Boolean, onToggle: (Int) -> Unit, onRetry: () -> Unit) {
    when (state) {
        null, Listed.Loading -> Text(text = stringResource(R.string.branch_loading), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.faint)
        Listed.Failed -> {
            Text(text = stringResource(R.string.branch_failed), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            QuietButton(text = stringResource(R.string.action_retry), onClick = onRetry)
        }
        is Listed.Ready -> {
            var query by rememberSaveable { mutableStateOf("") }
            var expanded by rememberSaveable { mutableStateOf(false) }
            fun Branch.name() = if (isTr) nameTr else nameEn.ifEmpty { nameTr }
            KursbulTextField(
                label = stringResource(R.string.branch_search),
                value = query,
                onValueChange = { query = it.take(60) },
                imeAction = ImeAction.Done,
            )
            val matches = state.items
                .filter { query.isBlank() || it.name().lowercase(currentLocale()).contains(query.trim().lowercase(currentLocale())) }
                .sortedWith(compareByDescending<Branch> { it.id in selected }.thenByDescending { it.featured })
            if (matches.isEmpty()) {
                Text(text = stringResource(R.string.branch_none), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.muted)
            } else {
                val shown = if (expanded || query.isNotBlank()) matches else matches.take(BRANCHES_SHOWN)
                ChipGroup(shown.map { it.id to it.name() }, selected, onToggle)
                if (query.isBlank() && matches.size > BRANCHES_SHOWN) {
                    QuietButton(
                        text = if (expanded) stringResource(R.string.branch_less) else pluralStringResource(R.plurals.branch_more, matches.size - BRANCHES_SHOWN, matches.size - BRANCHES_SHOWN),
                        onClick = { expanded = !expanded },
                    )
                }
            }
        }
    }
}
