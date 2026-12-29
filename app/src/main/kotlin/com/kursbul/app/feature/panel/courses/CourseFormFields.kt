package com.kursbul.app.feature.panel.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import com.kursbul.app.R
import com.kursbul.app.feature.panel.PANEL_ERROR_TEXTS
import com.kursbul.app.ui.components.ConsentRow
import com.kursbul.app.ui.components.DropdownField
import com.kursbul.app.ui.components.SegmentedSwitch
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.panel.FormProblem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/* The small form parts of the course form: a label over a list, a tick row, a yes/no switch, date and time boxes, a red line. */

@Composable
fun FieldLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.ink)
}

/** The red line under a field (web field error). */
@Composable
fun ProblemLine(problem: FormProblem?) {
    if (problem == null) return
    Text(text = problem.text(), style = MaterialTheme.typography.bodyMedium, color = KursbulTheme.colors.error)
}

@Composable
fun FormProblem.text(): String = when (code) {
    FormProblem.Code.REQUIRED -> stringResource(R.string.pcf_v_required)
    FormProblem.Code.MAX_LENGTH -> stringResource(R.string.pcf_v_max_length, n)
    FormProblem.Code.WHOLE_NUMBER -> stringResource(R.string.pcf_v_whole_number, n, m)
    FormProblem.Code.AGE_RANGE -> stringResource(R.string.pcf_v_age_range)
    FormProblem.Code.APPROACH_REQUIRED -> stringResource(R.string.pcf_v_approach)
    FormProblem.Code.DISABILITY_TYPES_REQUIRED -> stringResource(R.string.pcf_v_disability_types)
    FormProblem.Code.DISABILITY_OTHER_REQUIRED -> stringResource(R.string.pcf_v_disability_other)
    FormProblem.Code.TYPE_REQUIRED -> stringResource(R.string.pcf_v_type)
    FormProblem.Code.FORMAT_REQUIRED -> stringResource(R.string.pcf_v_format)
    FormProblem.Code.BRANCH_REQUIRED -> stringResource(R.string.pcf_v_branch)
    FormProblem.Code.SUB_BRANCHES_MAX -> stringResource(R.string.pcf_v_sub_branches_max, n)
    FormProblem.Code.PLACE_REQUIRED -> stringResource(R.string.pcf_v_place)
    FormProblem.Code.VENUE_REQUIRED -> stringResource(R.string.pcf_v_venue)
    FormProblem.Code.GRADES_REQUIRED -> stringResource(R.string.pcf_v_grades)
    FormProblem.Code.GRADE_ORDER -> stringResource(R.string.pcf_v_grade_order)
    FormProblem.Code.AGE_MIN_REQUIRED -> stringResource(R.string.pcf_v_age_min)
    FormProblem.Code.SLOTS_MIN -> stringResource(R.string.pcf_v_slots_min)
    FormProblem.Code.SLOTS_MAX -> stringResource(R.string.pcf_v_slots_max, n)
    FormProblem.Code.SLOT_TIMES -> stringResource(R.string.pcf_v_slot_times)
    FormProblem.Code.SLOT_ORDER -> stringResource(R.string.pcf_v_slot_order)
    FormProblem.Code.SLOT_OVERLAP -> stringResource(R.string.pcf_v_slot_overlap)
    FormProblem.Code.PERIOD_REQUIRED -> stringResource(R.string.pcf_v_period)
    FormProblem.Code.DATES_REQUIRED -> stringResource(R.string.pcf_v_dates)
    FormProblem.Code.DATE_ORDER -> stringResource(R.string.pcf_v_date_order)
    FormProblem.Code.FREE_REQUIRED -> stringResource(R.string.pcf_v_free)
    FormProblem.Code.PRICE_REQUIRED -> stringResource(R.string.pcf_v_price)
    FormProblem.Code.AMOUNT_TOO_LARGE -> stringResource(R.string.pcf_v_amount_large)
    FormProblem.Code.AMOUNT_DECIMALS -> stringResource(R.string.pcf_v_amount_decimals)
    FormProblem.Code.BILLING_REQUIRED -> stringResource(R.string.pcf_v_billing)
    FormProblem.Code.PERCENT_RANGE -> stringResource(R.string.pcf_v_percent)
    FormProblem.Code.AMOUNT_REQUIRED -> stringResource(R.string.pcf_v_amount)
    FormProblem.Code.AMOUNT_BELOW_PRICE -> stringResource(R.string.pcf_v_amount_below)
    FormProblem.Code.EQUIPMENT_REQUIRED -> stringResource(R.string.pcf_v_equipment)
    FormProblem.Code.EQUIPMENT_METHOD -> stringResource(R.string.pcf_v_equipment_method)
    FormProblem.Code.FEES_REQUIRED -> stringResource(R.string.pcf_v_fees)
    FormProblem.Code.FEES_NAMES -> stringResource(R.string.pcf_v_fees_names)
    FormProblem.Code.FEES_MAX -> stringResource(R.string.pcf_v_fees_max, n)
    FormProblem.Code.CONTACT_REQUIRED -> stringResource(R.string.pinfo_v_contact)
    FormProblem.Code.EMAIL_INVALID -> stringResource(R.string.pinfo_v_email)
    FormProblem.Code.URL_INVALID -> stringResource(R.string.pinfo_v_url)
    FormProblem.Code.KEY_PEOPLE_MAX -> stringResource(R.string.pinfo_v_people_max, n)
    FormProblem.Code.HOURS_TIMES -> stringResource(R.string.pinfo_v_hours_times)
    FormProblem.Code.HOURS_ORDER -> stringResource(R.string.pinfo_v_hours_order)
    FormProblem.Code.DISTRICT_REQUIRED -> stringResource(R.string.ploc_v_district)
    FormProblem.Code.NEIGHBORHOOD_REQUIRED -> stringResource(R.string.ploc_v_neighborhood)
    FormProblem.Code.ADDRESS_FOR_EXACT -> stringResource(R.string.ploc_v_address_exact)
    FormProblem.Code.PIN_FOR_EXACT -> stringResource(R.string.ploc_v_pin_exact)
    FormProblem.Code.ACCESSIBILITY_INCOMPLETE -> stringResource(R.string.ploc_v_access)
    FormProblem.Code.SERVER -> stringResource(PANEL_ERROR_TEXTS[apiCode] ?: R.string.pcf_v_server)
}

/** A label, a list that opens, and the problem under it. */
@Composable
fun <T> LabeledDropdown(label: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit, problem: FormProblem? = null, error: String? = null, hint: String? = null, group: ((T) -> String?)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        FieldLabel(label)
        DropdownField(group = group, placeholder = stringResource(R.string.pcf_choose), options = options, selected = selected, onSelect = onSelect, invalid = problem != null || error != null)
        ProblemLine(problem)
        if (error != null) FieldErrorText(error)
        if (hint != null) Text(text = hint, style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted)
    }
}

/** A labelled choice of two or three short answers; nothing is chosen while [selected] is null (web radio Tri ''). */
@Composable
fun <T> LabeledSwitch(label: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit, problem: FormProblem? = null, error: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        FieldLabel(label)
        @Suppress("UNCHECKED_CAST")
        SegmentedSwitch(options = options as List<Pair<T?, String>>, selected = selected, onSelect = { v -> if (v != null) onSelect(v) })
        ProblemLine(problem)
        if (error != null) FieldErrorText(error)
    }
}

/** A tick box row with its sentence and an optional grey line under it. */
@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null, enabled: Boolean = true) {
    Column {
        ConsentRow(checked = checked, onCheckedChange = onChange, text = text, linkText = null, onLinkClick = {}, enabled = enabled)
        if (hint != null) {
            Text(text = hint, style = MaterialTheme.typography.bodySmall, color = KursbulTheme.colors.muted, modifier = Modifier.padding(start = KursbulSpacing.s6))
        }
    }
}

/** A box that looks like a field and opens a picker; shows [shown] or the placeholder. */
@Composable
private fun PickerBox(shown: String?, placeholder: String, invalid: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = KursbulSpacing.target)
            .background(colors.field, KursbulShapes.quiet)
            .then(if (invalid) Modifier.border(1.dp, colors.error, KursbulShapes.quiet) else Modifier)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = KursbulSpacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = shown ?: placeholder,
            style = MaterialTheme.typography.bodyLarge,
            color = if (shown != null) colors.ink else colors.faint,
            modifier = Modifier.weight(1f),
        )
        Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
    }
}

private val SHOWN_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** A date ("yyyy-MM-dd" or "") chosen in the calendar; [clearable] adds Temizle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    invalid: Boolean = false,
    clearable: Boolean = false,
    /** Days before [min] and after [max] are grey, as on the web. */
    min: LocalDate? = null,
    max: LocalDate? = null,
    error: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val date = runCatching { LocalDate.parse(value) }.getOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        FieldLabel(label)
        PickerBox(shown = date?.format(SHOWN_DATE), placeholder = stringResource(R.string.pcf_pick_date), invalid = invalid || error != null, onOpen = { open = true })
        if (error != null) FieldErrorText(error)
    }
    if (open) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return (min == null || d >= min) && (max == null || d <= max)
                }
                override fun isSelectableYear(year: Int): Boolean = (min == null || year >= min.year) && (max == null || year <= max.year)
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text(stringResource(R.string.pcf_ok)) }
            },
            dismissButton = {
                Row {
                    if (clearable) {
                        TextButton(onClick = { onChange(""); open = false }) { Text(stringResource(R.string.pcf_clear)) }
                    }
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        ) { DatePicker(state = picker) }
    }
}

/** The line under a field that says what is wrong. */
@Composable
internal fun FieldErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = KursbulTheme.colors.error,
        modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
    )
}

/** A time ("HH:mm" or "") chosen on the 24-hour clock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(label: String, value: String, onChange: (String) -> Unit, invalid: Boolean, modifier: Modifier = Modifier, clearable: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        FieldLabel(label)
        PickerBox(shown = value.ifEmpty { null }, placeholder = stringResource(R.string.pcf_pick_time), invalid = invalid, onOpen = { open = true })
    }
    if (open) {
        val parts = value.split(":")
        val picker = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 17,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = KursbulTheme.colors.raised,
            confirmButton = {
                TextButton(onClick = {
                    onChange(String.format(java.util.Locale.ROOT, "%02d:%02d", picker.hour, picker.minute))
                    open = false
                }) { Text(stringResource(R.string.pcf_ok)) }
            },
            dismissButton = {
                Row {
                    if (clearable && value.isNotEmpty()) TextButton(onClick = { onChange(""); open = false }) { Text(stringResource(R.string.pcf_clear)) }
                    TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
            text = { TimePicker(state = picker) },
        )
    }
}
